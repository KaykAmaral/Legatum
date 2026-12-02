package com.legatum.beneficiary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.legatum.auth.AuthenticatedUser;
import com.legatum.auth.UserRole;
import com.legatum.portfolio.PortfolioCommandService;
import com.legatum.portfolio.PortfolioNotEditableException;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SuccessionPlanServiceIntegrationTest {

    private static final UUID SESSION_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID INVESTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000101");
    private static final UUID FIRST_BENEFICIARY_ID = UUID.fromString("00000000-0000-0000-0000-000000000102");
    private static final UUID SECOND_BENEFICIARY_ID = UUID.fromString("50000000-0000-0000-0000-000000000002");
    private static final UUID PORTFOLIO_ID = UUID.fromString("50000000-0000-0000-0000-000000000001");

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private SuccessionPlanService plans;

    @Autowired
    private PortfolioCommandService portfolioCommands;

    @Autowired
    private MockMvc mvc;

    private AuthenticatedUser investor;

    @BeforeEach
    void setUp() {
        investor = new AuthenticatedUser(
                INVESTOR_ID,
                SESSION_ID,
                "Titular de teste",
                "titular@legatum.demo",
                "hash",
                UserRole.INVESTOR,
                true);

        jdbc.update("""
                INSERT INTO users
                    (id, session_id, full_name, email, country_code, role, active, password_hash)
                VALUES (?, ?, 'Segundo beneficiário', 'segundo@legatum.demo', 'BR',
                        'BENEFICIARY', TRUE, 'hash')
                """, SECOND_BENEFICIARY_ID, SESSION_ID);
        jdbc.update("""
                INSERT INTO portfolios
                    (id, session_id, investor_id, name, currency, jurisdiction_code, status)
                VALUES (?, ?, ?, 'Carteira de beneficiários', 'BRL', 'A', 'ACTIVE')
                """, PORTFOLIO_ID, SESSION_ID, INVESTOR_ID);
    }

    @Test
    void createsUpdatesAndRevokesByAddingVersionsWithoutLosingHistory() {
        var first = plans.save(investor, PORTFOLIO_ID, distribution(null, "60.0000", "40.0000"));
        var second = plans.save(
                investor,
                PORTFOLIO_ID,
                new SaveSuccessionPlanRequest(
                        "Alteração aprovada pelo titular",
                        List.of(allocation(FIRST_BENEFICIARY_ID, "100.0000"))));
        var revoked = plans.revoke(
                investor,
                PORTFOLIO_ID,
                second.id(),
                new RevokeSuccessionPlanRequest("Revogação solicitada pelo titular"));

        var history = plans.findHistory(investor, PORTFOLIO_ID);

        assertThat(first.version()).isEqualTo(1);
        assertThat(second.version()).isEqualTo(2);
        assertThat(revoked.version()).isEqualTo(3);
        assertThat(revoked.status()).isEqualTo("REVOKED");
        assertThat(revoked.beneficiaries()).singleElement()
                .satisfies(allocation -> assertThat(allocation.percentage())
                        .isEqualByComparingTo("100.0000"));
        assertThat(history).extracting(SuccessionPlanView::status)
                .containsExactly("REVOKED", "SUPERSEDED", "SUPERSEDED");
        assertThat(history.get(2).beneficiaries()).hasSize(2);
    }

    @Test
    void createsADistributionThroughTheProtectedApi() throws Exception {
        var authentication = UsernamePasswordAuthenticationToken.authenticated(
                investor,
                null,
                investor.getAuthorities());

        mvc.perform(post("/api/portfolios/{portfolioId}/succession-plans", PORTFOLIO_ID)
                        .with(authentication(authentication))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "beneficiaries": [
                                    {
                                      "beneficiaryId": "%s",
                                      "relationship": "FILHO",
                                      "percentage": 100.0000
                                    }
                                  ]
                                }
                                """.formatted(FIRST_BENEFICIARY_ID)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.beneficiaries[0].percentage").value(100.0000));
    }

    @Test
    void rejectsATotalDifferentFromOneHundredPercent() {
        var request = new SaveSuccessionPlanRequest(
                null,
                List.of(allocation(FIRST_BENEFICIARY_ID, "99.9999")));

        assertThatThrownBy(() -> plans.save(investor, PORTFOLIO_ID, request))
                .isInstanceOf(InvalidDistributionException.class)
                .hasMessageContaining("100%");
    }

    @Test
    void rejectsPercentagesOutsideTheAllowedRangeThroughTheApi() throws Exception {
        var authentication = UsernamePasswordAuthenticationToken.authenticated(
                investor, null, investor.getAuthorities());

        for (var invalid : List.of("-0.0001", "100.0001")) {
            mvc.perform(post("/api/portfolios/{portfolioId}/succession-plans", PORTFOLIO_ID)
                            .with(authentication(authentication))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "beneficiaries": [{
                                        "beneficiaryId": "%s",
                                        "relationship": "FILHO",
                                        "percentage": %s
                                      }]
                                    }
                                    """.formatted(FIRST_BENEFICIARY_ID, invalid)))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void rejectsADuplicatedBeneficiary() {
        var request = new SaveSuccessionPlanRequest(
                null,
                List.of(
                        allocation(FIRST_BENEFICIARY_ID, "50.0000"),
                        allocation(FIRST_BENEFICIARY_ID, "50.0000")));

        assertThatThrownBy(() -> plans.save(investor, PORTFOLIO_ID, request))
                .isInstanceOf(InvalidDistributionException.class)
                .hasMessageContaining("mais de uma vez");
    }

    @Test
    void rejectsAUserThatIsNotAnActiveBeneficiaryFromTheSession() {
        var request = new SaveSuccessionPlanRequest(
                null,
                List.of(allocation(INVESTOR_ID, "100.0000")));

        assertThatThrownBy(() -> plans.save(investor, PORTFOLIO_ID, request))
                .isInstanceOf(InvalidDistributionException.class)
                .hasMessageContaining("Beneficiário inválido");
    }

    @Test
    void requiresAReasonForEveryVersionAfterTheFirst() {
        plans.save(investor, PORTFOLIO_ID, distribution(null, "60.0000", "40.0000"));

        assertThatThrownBy(() -> plans.save(
                investor,
                PORTFOLIO_ID,
                new SaveSuccessionPlanRequest(
                        "  ",
                        List.of(allocation(FIRST_BENEFICIARY_ID, "100.0000")))))
                .isInstanceOf(InvalidDistributionException.class)
                .hasMessageContaining("motivo");
    }

    @Test
    void losesTheRaceAgainstAnalysisAndCannotCreateANewVersion() {
        plans.save(investor, PORTFOLIO_ID, distribution(null, "60.0000", "40.0000"));
        portfolioCommands.freezeForAnalysis(investor, PORTFOLIO_ID);

        assertThatThrownBy(() -> plans.save(
                investor,
                PORTFOLIO_ID,
                new SaveSuccessionPlanRequest(
                        "Alteração tardia",
                        List.of(allocation(FIRST_BENEFICIARY_ID, "100.0000")))))
                .isInstanceOf(PortfolioNotEditableException.class);
    }

    private SaveSuccessionPlanRequest distribution(
            String reason,
            String firstPercentage,
            String secondPercentage) {
        return new SaveSuccessionPlanRequest(
                reason,
                List.of(
                        allocation(FIRST_BENEFICIARY_ID, firstPercentage),
                        allocation(SECOND_BENEFICIARY_ID, secondPercentage)));
    }

    private BeneficiaryAllocationRequest allocation(UUID beneficiaryId, String percentage) {
        return new BeneficiaryAllocationRequest(
                beneficiaryId,
                "FILHO",
                new BigDecimal(percentage));
    }
}
