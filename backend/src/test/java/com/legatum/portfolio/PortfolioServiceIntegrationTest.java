package com.legatum.portfolio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.legatum.auth.AuthenticatedUser;
import com.legatum.auth.UserRole;
import com.legatum.shared.ResourceNotFoundException;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PortfolioServiceIntegrationTest {

    private static final UUID SESSION_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID INVESTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000101");
    private static final UUID BENEFICIARY_ID = UUID.fromString("00000000-0000-0000-0000-000000000102");
    private static final UUID PORTFOLIO_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID FIRST_ASSET_ID = UUID.fromString("20000000-0000-0000-0000-000000000001");
    private static final UUID OLD_PLAN_ID = UUID.fromString("30000000-0000-0000-0000-000000000001");
    private static final UUID ACTIVE_PLAN_ID = UUID.fromString("30000000-0000-0000-0000-000000000002");

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PortfolioQueryService queries;

    @Autowired
    private PortfolioCommandService commands;

    @Autowired
    private MockMvc mvc;

    private AuthenticatedUser investor;

    @BeforeEach
    void setUp() {
        investor = principal(INVESTOR_ID, SESSION_ID, UserRole.INVESTOR);

        jdbc.update("""
                INSERT INTO portfolios
                    (id, session_id, investor_id, name, currency, jurisdiction_code, status)
                VALUES (?, ?, ?, 'Carteira de teste', 'BRL', 'A', 'ACTIVE')
                """, PORTFOLIO_ID, SESSION_ID, INVESTOR_ID);

        jdbc.update("""
                INSERT INTO assets
                    (id, session_id, portfolio_id, name, symbol, quantity, unit_price, currency)
                VALUES
                    (?, ?, ?, 'Fundo Alpha', 'ALPHA', 1.23456789, 10.12345678, 'BRL'),
                    (?, ?, ?, 'Título Beta', 'BETA', 2.00000000, 5.55500000, 'BRL')
                """,
                FIRST_ASSET_ID, SESSION_ID, PORTFOLIO_ID,
                UUID.fromString("20000000-0000-0000-0000-000000000002"), SESSION_ID, PORTFOLIO_ID);

        jdbc.update("""
                INSERT INTO succession_plans
                    (id, session_id, portfolio_id, version, status, created_by, effective_from)
                VALUES
                    (?, ?, ?, 1, 'SUPERSEDED', ?, NOW() - INTERVAL '1 day'),
                    (?, ?, ?, 2, 'ACTIVE', ?, NOW())
                """,
                OLD_PLAN_ID, SESSION_ID, PORTFOLIO_ID, INVESTOR_ID,
                ACTIVE_PLAN_ID, SESSION_ID, PORTFOLIO_ID, INVESTOR_ID);

        jdbc.update("""
                INSERT INTO plan_beneficiaries
                    (id, session_id, plan_id, beneficiary_id, relationship, percentage)
                VALUES (?, ?, ?, ?, 'FILHO', 100.0000)
                """,
                UUID.fromString("40000000-0000-0000-0000-000000000001"),
                SESSION_ID,
                ACTIVE_PLAN_ID,
                BENEFICIARY_ID);
    }

    @Test
    void returnsAssetsTotalsAndTheActiveDistributionWithDecimalPrecision() {
        var portfolio = queries.findOwnedPortfolio(investor, PORTFOLIO_ID);

        var firstExpected = new BigDecimal("1.23456789")
                .multiply(new BigDecimal("10.12345678"))
                .setScale(2, java.math.RoundingMode.HALF_EVEN);
        var secondExpected = new BigDecimal("2.00000000")
                .multiply(new BigDecimal("5.55500000"))
                .setScale(2, java.math.RoundingMode.HALF_EVEN);

        assertThat(portfolio.assets()).hasSize(2);
        assertThat(portfolio.assets().getFirst().marketValue()).isEqualByComparingTo(firstExpected);
        assertThat(portfolio.totalValue()).isEqualByComparingTo(firstExpected.add(secondExpected));
        assertThat(portfolio.activePlan().version()).isEqualTo(2);
        assertThat(portfolio.activePlan().distribution()).singleElement()
                .satisfies(allocation -> assertThat(allocation.percentage())
                        .isEqualByComparingTo("100.0000"));
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM succession_plans WHERE portfolio_id = ?",
                Integer.class,
                PORTFOLIO_ID)).isEqualTo(2);
    }

    @Test
    void exposesTheOwnedPortfolioThroughTheProtectedApi() throws Exception {
        var authentication = UsernamePasswordAuthenticationToken.authenticated(
                investor,
                null,
                investor.getAuthorities());

        mvc.perform(get("/api/portfolios/{portfolioId}", PORTFOLIO_ID)
                        .with(authentication(authentication)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(PORTFOLIO_ID.toString()))
                .andExpect(jsonPath("$.activePlan.version").value(2))
                .andExpect(jsonPath("$.assets.length()").value(2));
    }

    @Test
    void deniesAnotherRoleAndHidesAResourceFromAnotherSession() {
        var beneficiary = principal(BENEFICIARY_ID, SESSION_ID, UserRole.BENEFICIARY);
        var otherSession = principal(INVESTOR_ID, UUID.randomUUID(), UserRole.INVESTOR);

        assertThatThrownBy(() -> queries.findOwnedPortfolio(beneficiary, PORTFOLIO_ID))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> queries.findOwnedPortfolio(otherSession, PORTFOLIO_ID))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void freezesAnImmutableSnapshotAndBlocksASecondDirectTransition() {
        var snapshot = commands.freezeForAnalysis(investor, PORTFOLIO_ID);
        var originalPrice = snapshot.assets().getFirst().unitPrice();

        jdbc.update("UPDATE assets SET unit_price = 999.00 WHERE id = ?", FIRST_ASSET_ID);

        assertThat(snapshot.assets().getFirst().unitPrice()).isEqualByComparingTo(originalPrice);
        assertThat(snapshot.instructions().version()).isEqualTo(2);
        assertThat(jdbc.queryForObject(
                "SELECT status FROM portfolios WHERE id = ?",
                String.class,
                PORTFOLIO_ID)).isEqualTo("IN_SUCCESSION");
        assertThatThrownBy(() -> commands.freezeForAnalysis(investor, PORTFOLIO_ID))
                .isInstanceOf(PortfolioNotEditableException.class);
    }

    private AuthenticatedUser principal(UUID userId, UUID sessionId, UserRole role) {
        return new AuthenticatedUser(
                userId,
                sessionId,
                "Usuário de teste",
                "teste@legatum.demo",
                "hash",
                role,
                true);
    }
}
