package com.legatum.succession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.legatum.auth.AuthenticatedUser;
import com.legatum.auth.UserRole;
import com.legatum.notification.NotificationService;
import com.legatum.shared.ResourceNotFoundException;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SuccessionServiceIntegrationTest {

    private static final UUID SESSION_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID INVESTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000101");
    private static final UUID REPORTER_ID = UUID.fromString("00000000-0000-0000-0000-000000000102");
    private static final UUID ANALYST_ID = UUID.fromString("00000000-0000-0000-0000-000000000104");
    private static final UUID OPERATOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000105");
    private static final UUID SECOND_BENEFICIARY_ID = UUID.fromString("60000000-0000-0000-0000-000000000002");
    private static final UUID OUTSIDER_ID = UUID.fromString("60000000-0000-0000-0000-000000000003");
    private static final UUID PORTFOLIO_ID = UUID.fromString("60000000-0000-0000-0000-000000000010");
    private static final UUID PLAN_ID = UUID.fromString("60000000-0000-0000-0000-000000000020");
    private static final UUID FIRST_ALLOCATION_ID = UUID.fromString("60000000-0000-0000-0000-000000000030");
    private static final UUID SECOND_ALLOCATION_ID = UUID.fromString("60000000-0000-0000-0000-000000000031");
    private static final UUID RULE_ID = UUID.fromString("60000000-0000-0000-0000-000000000040");

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private SuccessionService succession;

    @Autowired
    private NotificationService notifications;

    @Autowired
    private MockMvc mvc;

    private AuthenticatedUser reporter;
    private AuthenticatedUser secondBeneficiary;
    private AuthenticatedUser outsider;
    private AuthenticatedUser analyst;
    private AuthenticatedUser operator;

    @BeforeEach
    void setUp() {
        reporter = principal(REPORTER_ID, UserRole.BENEFICIARY);
        secondBeneficiary = principal(SECOND_BENEFICIARY_ID, UserRole.BENEFICIARY);
        outsider = principal(OUTSIDER_ID, UserRole.BENEFICIARY);
        analyst = principal(ANALYST_ID, UserRole.ANALYST);
        operator = principal(OPERATOR_ID, UserRole.OPERATOR);

        insertBeneficiary(SECOND_BENEFICIARY_ID, "segundo-processo@legatum.demo");
        insertBeneficiary(OUTSIDER_ID, "fora-processo@legatum.demo");
        jdbc.update("""
                INSERT INTO portfolios
                    (id, session_id, investor_id, name, currency, jurisdiction_code, status)
                VALUES (?, ?, ?, 'Carteira sucessória', 'BRL', 'A', 'ACTIVE')
                """, PORTFOLIO_ID, SESSION_ID, INVESTOR_ID);
        jdbc.update("""
                INSERT INTO assets
                    (id, session_id, portfolio_id, name, symbol, quantity, unit_price, currency)
                VALUES (?, ?, ?, 'Ativo sucessório', 'SUC', 1.00000000, 100.01000000, 'BRL')
                """, UUID.randomUUID(), SESSION_ID, PORTFOLIO_ID);
        jdbc.update("""
                INSERT INTO succession_plans
                    (id, session_id, portfolio_id, version, status, created_by, effective_from)
                VALUES (?, ?, ?, 1, 'ACTIVE', ?, NOW() - INTERVAL '10 days')
                """, PLAN_ID, SESSION_ID, PORTFOLIO_ID, INVESTOR_ID);
        jdbc.update("""
                INSERT INTO plan_beneficiaries
                    (id, session_id, plan_id, beneficiary_id, relationship, percentage)
                VALUES
                    (?, ?, ?, ?, 'FILHO', 50.0000),
                    (?, ?, ?, ?, 'FILHA', 50.0000)
                """,
                FIRST_ALLOCATION_ID, SESSION_ID, PLAN_ID, REPORTER_ID,
                SECOND_ALLOCATION_ID, SESSION_ID, PLAN_ID, SECOND_BENEFICIARY_ID);
        jdbc.update("""
                INSERT INTO jurisdiction_rules
                    (id, code, version, name, required_confirmations,
                     requires_analyst_review, contest_period_hours,
                     redemption_penalty, effective_from)
                VALUES (?, 'A', 1, 'Regra A de teste', 2, FALSE, 48, 0.0000,
                        NOW() - INTERVAL '30 days')
                """, RULE_ID);
    }

    @Test
    void reportsAnEventCreatesOneCasePerAllocationAndNotifiesEveryBeneficiary() {
        var event = report();

        assertThat(event.jurisdictionRuleId()).isEqualTo(RULE_ID);
        assertThat(event.jurisdictionRuleVersion()).isEqualTo(1);
        assertThat(event.cases()).hasSize(2);
        assertThat(event.cases()).extracting(SuccessionCaseView::status)
                .containsOnly("AWAITING_DOCUMENTS");
        assertThat(event.cases()).extracting(SuccessionCaseView::allocatedAmount)
                .containsExactlyInAnyOrder(new BigDecimal("50.01"), new BigDecimal("50.00"));
        assertThat(event.cases().stream()
                .map(SuccessionCaseView::allocatedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo("100.01");
        assertThat(notifications.findMine(reporter)).hasSize(1);
        assertThat(notifications.findMine(secondBeneficiary)).hasSize(1);
        assertThat(jdbc.queryForObject(
                "SELECT status FROM portfolios WHERE id = ?",
                String.class,
                PORTFOLIO_ID)).isEqualTo("IN_SUCCESSION");
        assertThat(jdbc.queryForObject(
                "SELECT asset_snapshot -> 'instructions' ->> 'id' FROM succession_events WHERE id = ?",
                String.class,
                event.id())).isEqualTo(PLAN_ID.toString());
    }

    @Test
    void reportsTheEventThroughTheProtectedApi() throws Exception {
        var authentication = UsernamePasswordAuthenticationToken.authenticated(
                reporter,
                null,
                reporter.getAuthorities());
        var occurredAt = OffsetDateTime.now(ZoneOffset.UTC).minusDays(1);

        mvc.perform(post("/api/succession-events")
                        .with(authentication(authentication))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "portfolioId": "%s",
                                  "occurredAt": "%s"
                                }
                                """.formatted(PORTFOLIO_ID, occurredAt)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("REPORTED"))
                .andExpect(jsonPath("$.cases.length()").value(2));
    }

    @Test
    void restrictsCasesToTheirBeneficiaryAndAssignedProfessionals() {
        var event = report();
        var reporterCase = event.cases().stream()
                .filter(item -> item.beneficiaryId().equals(REPORTER_ID))
                .findFirst().orElseThrow();

        assertThat(succession.findAccessibleCases(reporter)).singleElement()
                .extracting(SuccessionCaseView::id).isEqualTo(reporterCase.id());
        assertThat(succession.findAccessibleCases(outsider)).isEmpty();
        assertThat(succession.findAccessibleCases(operator)).isEmpty();

        succession.assignProfessional(
                analyst,
                reporterCase.id(),
                new CaseAssignmentRequest(OPERATOR_ID));

        assertThat(succession.findAccessibleCases(operator)).singleElement()
                .extracting(SuccessionCaseView::id).isEqualTo(reporterCase.id());
        assertThatThrownBy(() -> succession.assignProfessional(
                operator,
                reporterCase.id(),
                new CaseAssignmentRequest(ANALYST_ID)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void exposesAnInitialTimelineAndProtectsNotificationOwnership() {
        var event = report();
        var reporterCase = event.cases().stream()
                .filter(item -> item.beneficiaryId().equals(REPORTER_ID))
                .findFirst().orElseThrow();
        var notification = notifications.findMine(reporter).getFirst();

        assertThat(succession.timeline(reporter, reporterCase.id()))
                .extracting(CaseTimelineEntry::type)
                .contains("EVENT_REPORTED", "CASE_CREATED", "NOTIFICATION_SENT", "CURRENT_STATUS");
        assertThat(notifications.markRead(reporter, notification.id()).readAt()).isNotNull();
        assertThatThrownBy(() -> notifications.markRead(outsider, notification.id()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void rejectsAReporterThatIsNotPartOfTheActiveDistribution() {
        assertThatThrownBy(() -> succession.report(
                outsider,
                new ReportSuccessionEventRequest(
                        PORTFOLIO_ID,
                        OffsetDateTime.now(ZoneOffset.UTC).minusDays(1))))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void rejectsTheEventWhenNoApplicableRuleExists() {
        jdbc.update("DELETE FROM jurisdiction_rules WHERE id = ?", RULE_ID);

        assertThatThrownBy(this::report)
                .isInstanceOf(SuccessionConflictException.class)
                .hasMessageContaining("regra jurisdicional");
    }

    @Test
    void definesOnlyApprovedForwardStateTransitions() {
        assertThat(SuccessionCaseStatus.AWAITING_DOCUMENTS
                .canTransitionTo(SuccessionCaseStatus.DOCUMENT_REVIEW)).isTrue();
        assertThat(SuccessionCaseStatus.AWAITING_DOCUMENTS
                .canTransitionTo(SuccessionCaseStatus.AUTHORIZED)).isFalse();
        assertThat(SuccessionCaseStatus.COMPLETED
                .canTransitionTo(SuccessionCaseStatus.AWAITING_DOCUMENTS)).isFalse();
    }

    private SuccessionEventView report() {
        return succession.report(
                reporter,
                new ReportSuccessionEventRequest(
                        PORTFOLIO_ID,
                        OffsetDateTime.now(ZoneOffset.UTC).minusDays(1)));
    }

    private void insertBeneficiary(UUID id, String email) {
        jdbc.update("""
                INSERT INTO users
                    (id, session_id, full_name, email, country_code, role, active, password_hash)
                VALUES (?, ?, 'Beneficiário de teste', ?, 'BR', 'BENEFICIARY', TRUE, 'hash')
                """, id, SESSION_ID, email);
    }

    private AuthenticatedUser principal(UUID id, UserRole role) {
        return new AuthenticatedUser(
                id,
                SESSION_ID,
                "Usuário de teste",
                id + "@legatum.demo",
                "hash",
                role,
                true);
    }
}
