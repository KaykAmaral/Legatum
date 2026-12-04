package com.legatum.succession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.legatum.auth.AuthenticatedUser;
import com.legatum.auth.UserRole;
import com.legatum.shared.ResourceNotFoundException;

@SpringBootTest
@Transactional
class OperationServiceIntegrationTest {

    private static final UUID SESSION_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID INVESTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000101");
    private static final UUID BENEFICIARY_ID = UUID.fromString("00000000-0000-0000-0000-000000000102");
    private static final UUID FIRST_CONFIRMER_ID = UUID.fromString("00000000-0000-0000-0000-000000000103");
    private static final UUID ANALYST_ID = UUID.fromString("00000000-0000-0000-0000-000000000104");
    private static final UUID OPERATOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000105");
    private static final UUID SECOND_CONFIRMER_ID = UUID.fromString("00000000-0000-0000-0000-000000000106");

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private OperationService operations;

    @Autowired
    private SuccessionService succession;

    private UUID portfolioId;
    private UUID planId;
    private UUID allocationId;
    private UUID ruleId;
    private UUID eventId;
    private UUID caseId;
    private AuthenticatedUser beneficiary;
    private AuthenticatedUser operator;

    @BeforeEach
    void setUp() {
        portfolioId = UUID.randomUUID();
        planId = UUID.randomUUID();
        allocationId = UUID.randomUUID();
        ruleId = UUID.randomUUID();
        eventId = UUID.randomUUID();
        caseId = UUID.randomUUID();
        beneficiary = principal(BENEFICIARY_ID, UserRole.BENEFICIARY);
        operator = principal(OPERATOR_ID, UserRole.OPERATOR);
        createEligibleScenario();
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM audit_events WHERE case_id = ?", caseId);
        jdbc.update("DELETE FROM operations WHERE case_id = ?", caseId);
        jdbc.update("DELETE FROM contestations WHERE case_id = ? OR event_id = ?", caseId, eventId);
        jdbc.update("DELETE FROM analyst_reviews WHERE case_id = ?", caseId);
        jdbc.update("DELETE FROM confirmations WHERE case_id = ?", caseId);
        jdbc.update("DELETE FROM evidences WHERE case_id = ?", caseId);
        jdbc.update("DELETE FROM case_assignments WHERE case_id = ?", caseId);
        jdbc.update("DELETE FROM succession_cases WHERE id = ?", caseId);
        jdbc.update("DELETE FROM succession_events WHERE id = ?", eventId);
        jdbc.update("DELETE FROM plan_beneficiaries WHERE id = ?", allocationId);
        jdbc.update("DELETE FROM succession_plans WHERE id = ?", planId);
        jdbc.update("DELETE FROM portfolios WHERE id = ?", portfolioId);
        jdbc.update("DELETE FROM jurisdiction_rules WHERE id = ?", ruleId);
    }

    @Test
    void calculatesVersionedRedemptionAndMakesTheRequestIdempotent() {
        var key = UUID.randomUUID();
        var request = new RequestOperationRequest(OperationType.REDEMPTION, null, key);

        var created = operations.request(beneficiary, caseId, request);
        var repeated = operations.request(beneficiary, caseId, request);

        assertThat(repeated.id()).isEqualTo(created.id());
        assertThat(created.grossAmount()).isEqualByComparingTo("100.00");
        assertThat(created.penaltyRate()).isEqualByComparingTo("10.0000");
        assertThat(created.penaltyAmount()).isEqualByComparingTo("10.00");
        assertThat(created.netAmount()).isEqualByComparingTo("90.00");
        assertThat(created.status()).isEqualTo(OperationStatus.REQUESTED);
        assertThat(caseStatus()).isEqualTo("AWAITING_AUTHORIZATION");
        assertThatThrownBy(() -> operations.request(
                beneficiary, caseId,
                new RequestOperationRequest(OperationType.REDEMPTION, null, UUID.randomUUID())))
                .isInstanceOf(OperationConflictException.class)
                .hasMessageContaining("já possui uma operação");
    }

    @Test
    void requiresAPortabilityDestinationAndDoesNotApplyRedemptionPenalty() {
        assertThatThrownBy(() -> operations.request(
                beneficiary, caseId,
                new RequestOperationRequest(OperationType.PORTABILITY, null, UUID.randomUUID())))
                .isInstanceOf(OperationConflictException.class)
                .hasMessageContaining("destino");

        var destination = Map.of("institution", "Instituição fictícia", "reference", "DESTINO-001");
        var created = operations.request(
                beneficiary, caseId,
                new RequestOperationRequest(OperationType.PORTABILITY, destination, UUID.randomUUID()));

        assertThat(created.destination()).isEqualTo(destination);
        assertThat(created.penaltyRate()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(created.penaltyAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(created.netAmount()).isEqualByComparingTo("100.00");
    }

    @Test
    void separatesAuthorizationAndExecutionAndRecordsTheTimeline() {
        var requested = operations.request(
                beneficiary, caseId,
                new RequestOperationRequest(OperationType.REDEMPTION, null, UUID.randomUUID()));
        var authorized = operations.authorize(operator, requested.id());
        var executed = operations.execute(operator, requested.id());
        var repeated = operations.execute(operator, requested.id());

        assertThat(authorized.status()).isEqualTo(OperationStatus.AUTHORIZED);
        assertThat(authorized.authorizedBy()).isEqualTo(OPERATOR_ID);
        assertThat(executed.status()).isEqualTo(OperationStatus.EXECUTED);
        assertThat(executed.executedBy()).isEqualTo(OPERATOR_ID);
        assertThat(repeated.executedAt()).isEqualTo(executed.executedAt());
        assertThat(caseStatus()).isEqualTo("COMPLETED");
        assertThat(succession.timeline(beneficiary, caseId))
                .extracting(CaseTimelineEntry::type)
                .contains("OPERATION_REQUESTED", "OPERATION_AUTHORIZED", "OPERATION_EXECUTED");
    }

    @Test
    void revalidatesConditionsAndRejectsUnauthorizedActors() {
        var requested = operations.request(
                beneficiary, caseId,
                new RequestOperationRequest(OperationType.REDEMPTION, null, UUID.randomUUID()));

        assertThatThrownBy(() -> operations.authorize(beneficiary, requested.id()))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> operations.authorize(
                principal(UUID.randomUUID(), UserRole.OPERATOR), requested.id()))
                .isInstanceOf(ResourceNotFoundException.class);

        jdbc.update("""
                INSERT INTO contestations
                    (id, session_id, case_id, submitted_by, reason, status)
                VALUES (?, ?, ?, ?, 'CONTESTAÇÃO FICTÍCIA', 'OPEN')
                """, UUID.randomUUID(), SESSION_ID, caseId, BENEFICIARY_ID);
        assertThatThrownBy(() -> operations.authorize(operator, requested.id()))
                .isInstanceOf(OperationConflictException.class)
                .hasMessageContaining("não são mais válidas");
        assertThat(operationStatus(requested.id())).isEqualTo("REQUESTED");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void executesSuccessfullyOnlyOnceUnderConcurrentRetries() throws Exception {
        var requested = operations.request(
                beneficiary, caseId,
                new RequestOperationRequest(OperationType.REDEMPTION, null, UUID.randomUUID()));
        operations.authorize(operator, requested.id());
        var start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                await(start);
                return operations.execute(operator, requested.id());
            });
            var second = executor.submit(() -> {
                await(start);
                return operations.execute(operator, requested.id());
            });
            start.countDown();
            var firstResult = first.get(10, TimeUnit.SECONDS);
            var secondResult = second.get(10, TimeUnit.SECONDS);
            assertThat(firstResult.executedAt()).isEqualTo(secondResult.executedAt());
        }

        assertThat(operationStatus(requested.id())).isEqualTo("EXECUTED");
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM operations WHERE case_id = ? AND status = 'EXECUTED'",
                Integer.class, caseId)).isEqualTo(1);
        assertThat(caseStatus()).isEqualTo("COMPLETED");
    }

    private void createEligibleScenario() {
        jdbc.update("""
                INSERT INTO portfolios
                    (id, session_id, investor_id, name, currency, jurisdiction_code, status)
                VALUES (?, ?, ?, 'Carteira operacional', 'BRL', 'B', 'IN_SUCCESSION')
                """, portfolioId, SESSION_ID, INVESTOR_ID);
        jdbc.update("""
                INSERT INTO succession_plans
                    (id, session_id, portfolio_id, version, status, created_by, effective_from)
                VALUES (?, ?, ?, 1, 'ACTIVE', ?, NOW() - INTERVAL '10 days')
                """, planId, SESSION_ID, portfolioId, INVESTOR_ID);
        jdbc.update("""
                INSERT INTO plan_beneficiaries
                    (id, session_id, plan_id, beneficiary_id, relationship, percentage)
                VALUES (?, ?, ?, ?, 'FILHO', 100.0000)
                """, allocationId, SESSION_ID, planId, BENEFICIARY_ID);
        jdbc.update("""
                INSERT INTO jurisdiction_rules
                    (id, code, version, name, required_confirmations,
                     requires_analyst_review, contest_period_hours,
                     redemption_penalty, effective_from)
                VALUES (?, 'B', 99, 'Regra operacional fictícia', 2, TRUE, 72,
                        10.0000, NOW() - INTERVAL '30 days')
                """, ruleId);
        jdbc.update("""
                INSERT INTO succession_events
                    (id, session_id, portfolio_id, plan_id, jurisdiction_rule_id,
                     reported_by, occurred_at, reported_at, contest_deadline,
                     total_amount, asset_snapshot, currency)
                VALUES (?, ?, ?, ?, ?, ?, NOW() - INTERVAL '5 days',
                        NOW() - INTERVAL '4 days', NOW() - INTERVAL '1 day',
                        100.00, '{}'::jsonb, 'BRL')
                """, eventId, SESSION_ID, portfolioId, planId, ruleId, BENEFICIARY_ID);
        jdbc.update("""
                INSERT INTO succession_cases
                    (id, session_id, event_id, plan_id, plan_beneficiary_id,
                     jurisdiction_rule_id, allocated_amount, allocation_snapshot, status)
                VALUES (?, ?, ?, ?, ?, ?, 100.00, '{}'::jsonb, 'ELIGIBLE')
                """, caseId, SESSION_ID, eventId, planId, allocationId, ruleId);
        for (var type : EvidenceType.forCount(3)) {
            jdbc.update("""
                    INSERT INTO evidences
                        (id, session_id, case_id, submitted_by, type, content,
                         document_hash, status, reviewed_by, reviewed_at)
                    VALUES (?, ?, ?, ?, ?, 'CONTEÚDO FICTÍCIO', ?, 'APPROVED', ?, NOW())
                    """, UUID.randomUUID(), SESSION_ID, caseId, BENEFICIARY_ID,
                    type.name(), hashFor(type), ANALYST_ID);
        }
        jdbc.update("""
                INSERT INTO confirmations
                    (id, session_id, case_id, confirmer_id, evidence_set_hash, statement)
                VALUES (?, ?, ?, ?, ?, 'CONFIRMAÇÃO FICTÍCIA 1'),
                       (?, ?, ?, ?, ?, 'CONFIRMAÇÃO FICTÍCIA 2')
                """, UUID.randomUUID(), SESSION_ID, caseId, FIRST_CONFIRMER_ID, hash('d'),
                UUID.randomUUID(), SESSION_ID, caseId, SECOND_CONFIRMER_ID, hash('d'));
        jdbc.update("""
                INSERT INTO analyst_reviews
                    (id, session_id, case_id, analyst_id, rule_id,
                     decision_context_hash, decision, justification)
                VALUES (?, ?, ?, ?, ?, ?, 'APPROVED', 'CENÁRIO FICTÍCIO APROVADO')
                """, UUID.randomUUID(), SESSION_ID, caseId, ANALYST_ID, ruleId, hash('e'));
        jdbc.update("""
                INSERT INTO case_assignments (id, session_id, case_id, user_id)
                VALUES (?, ?, ?, ?)
                """, UUID.randomUUID(), SESSION_ID, caseId, OPERATOR_ID);
    }

    private String caseStatus() {
        return jdbc.queryForObject(
                "SELECT status FROM succession_cases WHERE id = ?", String.class, caseId);
    }

    private String operationStatus(UUID operationId) {
        return jdbc.queryForObject(
                "SELECT status FROM operations WHERE id = ?", String.class, operationId);
    }

    private void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private AuthenticatedUser principal(UUID id, UserRole role) {
        return new AuthenticatedUser(
                id, SESSION_ID, "Usuário operacional", id + "@legatum.demo",
                "hash", role, true);
    }

    private String hashFor(EvidenceType type) {
        return switch (type) {
            case DEATH_NOTIFICATION -> hash('a');
            case IDENTITY_PROOF -> hash('b');
            case RELATIONSHIP_PROOF -> hash('c');
            case ADDITIONAL_PROOF_1 -> "d".repeat(64);
            case ADDITIONAL_PROOF_2 -> "e".repeat(64);
        };
    }

    private String hash(char value) {
        return String.valueOf(value).repeat(64);
    }
}
