package com.legatum.succession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;

import com.legatum.auth.AuthenticatedUser;
import com.legatum.auth.UserRole;
import com.legatum.shared.ResourceNotFoundException;

@SpringBootTest
@Transactional
class ContestationServiceIntegrationTest {

    private static final UUID SESSION_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID INVESTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000101");
    private static final UUID BENEFICIARY_ID = UUID.fromString("00000000-0000-0000-0000-000000000102");
    private static final UUID ANALYST_ID = UUID.fromString("00000000-0000-0000-0000-000000000104");
    private static final UUID OPERATOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000105");
    private static final UUID RULE_A_ID = UUID.fromString("70000000-0000-0000-0000-000000000001");

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ContestationService contestations;

    @Autowired
    private SuccessionService succession;

    private UUID secondBeneficiaryId;
    private UUID eventId;
    private UUID firstCaseId;
    private UUID secondCaseId;
    private AuthenticatedUser beneficiary;
    private AuthenticatedUser analyst;

    @BeforeEach
    void setUp() {
        secondBeneficiaryId = UUID.randomUUID();
        eventId = UUID.randomUUID();
        firstCaseId = UUID.randomUUID();
        secondCaseId = UUID.randomUUID();
        beneficiary = principal(BENEFICIARY_ID, UserRole.BENEFICIARY);
        analyst = principal(ANALYST_ID, UserRole.ANALYST);
        createScenario();
    }

    @Test
    void requiresExactlyOneRelatedTargetAndBlocksAuthorizedOperations() {
        assertThatThrownBy(() -> contestations.submit(
                beneficiary,
                new SubmitContestationRequest(firstCaseId, eventId, "Alvos inválidos")))
                .isInstanceOf(ContestationConflictException.class);

        var created = contestations.submit(
                beneficiary,
                new SubmitContestationRequest(firstCaseId, null, "Contestação fictícia do processo"));

        assertThat(created.caseId()).isEqualTo(firstCaseId);
        assertThat(created.eventId()).isNull();
        assertThat(caseStatus(firstCaseId)).isEqualTo("UNDER_CONTESTATION");
        assertThat(operationStatus(firstCaseId)).isEqualTo("BLOCKED");
        assertThat(jdbc.queryForObject(
                "SELECT authorization_snapshot IS NULL FROM operations WHERE case_id = ?",
                Boolean.class, firstCaseId)).isTrue();
        assertThatThrownBy(() -> contestations.submit(
                beneficiary,
                new SubmitContestationRequest(firstCaseId, null, "Duplicada")))
                .isInstanceOf(ContestationConflictException.class);
    }

    @Test
    void propagatesAnEventContestationToEveryRelatedCase() {
        var created = contestations.submit(
                beneficiary,
                new SubmitContestationRequest(null, eventId, "Contestação fictícia do evento"));

        assertThat(created.eventId()).isEqualTo(eventId);
        assertThat(caseStatus(firstCaseId)).isEqualTo("UNDER_CONTESTATION");
        assertThat(caseStatus(secondCaseId)).isEqualTo("UNDER_CONTESTATION");
    }

    @Test
    void hidesUnrelatedResourcesAndRejectsUnauthorizedResolution() {
        var outsider = principal(UUID.randomUUID(), UserRole.BENEFICIARY);
        assertThatThrownBy(() -> contestations.submit(
                outsider,
                new SubmitContestationRequest(firstCaseId, null, "Sem vínculo")))
                .isInstanceOf(ResourceNotFoundException.class);

        var created = contestations.submit(
                beneficiary,
                new SubmitContestationRequest(firstCaseId, null, "Contestação válida"));
        assertThatThrownBy(() -> contestations.resolve(
                principal(BENEFICIARY_ID, UserRole.BENEFICIARY),
                created.id(),
                new ResolveContestationRequest(ContestationDecision.DISMISSED, "Negada")))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void requiresTheDeadlineAndRestoresARejectedContestation() {
        var created = contestations.submit(
                beneficiary,
                new SubmitContestationRequest(firstCaseId, null, "Contestação a descartar"));
        assertThatThrownBy(() -> contestations.resolve(
                analyst,
                created.id(),
                new ResolveContestationRequest(ContestationDecision.DISMISSED, "Análise antecipada")))
                .isInstanceOf(ContestationConflictException.class)
                .hasMessageContaining("encerramento do prazo");

        closeDeadline();
        var resolved = contestations.resolve(
                analyst,
                created.id(),
                new ResolveContestationRequest(
                        ContestationDecision.DISMISSED,
                        "Contestação fictícia descartada após análise"));

        assertThat(resolved.status()).isEqualTo("DISMISSED");
        assertThat(caseStatus(firstCaseId)).isEqualTo("CONTESTATION_PERIOD");
        assertThat(succession.timeline(beneficiary, firstCaseId))
                .extracting(CaseTimelineEntry::type)
                .contains("CONTESTATION_SUBMITTED", "CONTESTATION_RESOLVED");
    }

    @Test
    void acceptsAnEventContestationAndRejectsAllAffectedCases() {
        var created = contestations.submit(
                beneficiary,
                new SubmitContestationRequest(null, eventId, "Contestação procedente"));
        closeDeadline();

        var resolved = contestations.resolve(
                analyst,
                created.id(),
                new ResolveContestationRequest(
                        ContestationDecision.ACCEPTED,
                        "Impedimento fictício confirmado pelo analista"));

        assertThat(resolved.status()).isEqualTo("ACCEPTED");
        assertThat(caseStatus(firstCaseId)).isEqualTo("REJECTED");
        assertThat(caseStatus(secondCaseId)).isEqualTo("REJECTED");
    }

    private void createScenario() {
        var portfolioId = UUID.randomUUID();
        var planId = UUID.randomUUID();
        var firstAllocation = UUID.randomUUID();
        var secondAllocation = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO users
                    (id, session_id, full_name, email, country_code, role, active, password_hash)
                VALUES (?, ?, 'Segundo beneficiário', ?, 'BR', 'BENEFICIARY', TRUE, 'hash')
                """, secondBeneficiaryId, SESSION_ID, secondBeneficiaryId + "@legatum.demo");
        jdbc.update("""
                INSERT INTO portfolios
                    (id, session_id, investor_id, name, currency, jurisdiction_code, status)
                VALUES (?, ?, ?, 'Carteira contestada', 'BRL', 'A', 'IN_SUCCESSION')
                """, portfolioId, SESSION_ID, INVESTOR_ID);
        jdbc.update("""
                INSERT INTO succession_plans
                    (id, session_id, portfolio_id, version, status, created_by, effective_from)
                VALUES (?, ?, ?, 1, 'ACTIVE', ?, NOW() - INTERVAL '10 days')
                """, planId, SESSION_ID, portfolioId, INVESTOR_ID);
        jdbc.update("""
                INSERT INTO plan_beneficiaries
                    (id, session_id, plan_id, beneficiary_id, relationship, percentage)
                VALUES (?, ?, ?, ?, 'FILHO', 50.0000), (?, ?, ?, ?, 'FILHA', 50.0000)
                """, firstAllocation, SESSION_ID, planId, BENEFICIARY_ID,
                secondAllocation, SESSION_ID, planId, secondBeneficiaryId);
        jdbc.update("""
                INSERT INTO succession_events
                    (id, session_id, portfolio_id, plan_id, jurisdiction_rule_id,
                     reported_by, occurred_at, reported_at, contest_deadline,
                     total_amount, asset_snapshot, currency)
                VALUES (?, ?, ?, ?, ?, ?, NOW() - INTERVAL '1 day', NOW(),
                        NOW() + INTERVAL '2 hours', 100.00, '{}'::jsonb, 'BRL')
                """, eventId, SESSION_ID, portfolioId, planId, RULE_A_ID, BENEFICIARY_ID);
        insertCase(firstCaseId, planId, firstAllocation);
        insertCase(secondCaseId, planId, secondAllocation);
        jdbc.update("""
                INSERT INTO case_assignments (id, session_id, case_id, user_id)
                VALUES (?, ?, ?, ?)
                """, UUID.randomUUID(), SESSION_ID, firstCaseId, ANALYST_ID);
        jdbc.update("""
                INSERT INTO operations
                    (id, session_id, case_id, requested_by, authorized_by, type, status,
                     gross_amount, penalty_rate, penalty_amount, net_amount,
                     authorization_snapshot, authorized_at, idempotency_key)
                VALUES (?, ?, ?, ?, ?, 'REDEMPTION', 'AUTHORIZED',
                        50.00, 0.0000, 0.00, 50.00, '{}'::jsonb, NOW(), ?)
                """, UUID.randomUUID(), SESSION_ID, firstCaseId, BENEFICIARY_ID,
                OPERATOR_ID, UUID.randomUUID());
    }

    private void insertCase(UUID caseId, UUID planId, UUID allocationId) {
        jdbc.update("""
                INSERT INTO succession_cases
                    (id, session_id, event_id, plan_id, plan_beneficiary_id,
                     jurisdiction_rule_id, allocated_amount, allocation_snapshot, status)
                VALUES (?, ?, ?, ?, ?, ?, 50.00, '{}'::jsonb, 'CONTESTATION_PERIOD')
                """, caseId, SESSION_ID, eventId, planId, allocationId, RULE_A_ID);
    }

    private void closeDeadline() {
        jdbc.update("""
                UPDATE succession_events
                SET reported_at = NOW() - INTERVAL '2 minutes',
                    contest_deadline = NOW() - INTERVAL '1 minute'
                WHERE id = ?
                """,
                eventId);
    }

    private String caseStatus(UUID caseId) {
        return jdbc.queryForObject("SELECT status FROM succession_cases WHERE id = ?", String.class, caseId);
    }

    private String operationStatus(UUID caseId) {
        return jdbc.queryForObject("SELECT status FROM operations WHERE case_id = ?", String.class, caseId);
    }

    private AuthenticatedUser principal(UUID id, UserRole role) {
        return new AuthenticatedUser(
                id, SESSION_ID, "Usuário de contestação", id + "@legatum.demo",
                "hash", role, true);
    }
}
