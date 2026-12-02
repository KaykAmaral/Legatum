package com.legatum.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.legatum.auth.AuthenticatedUser;
import com.legatum.auth.UserRole;
import com.legatum.shared.ResourceNotFoundException;

@SpringBootTest
@Transactional
class AuditServiceIntegrationTest {

    private static final UUID SESSION_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID INVESTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000101");
    private static final UUID BENEFICIARY_ID = UUID.fromString("00000000-0000-0000-0000-000000000102");
    private static final UUID ANALYST_ID = UUID.fromString("00000000-0000-0000-0000-000000000104");
    private static final UUID RULE_ID = UUID.fromString("70000000-0000-0000-0000-000000000001");

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AuditService audit;

    @Autowired
    private AuditQueryService queries;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private UUID portfolioId;
    private UUID planId;
    private UUID allocationId;
    private UUID eventId;
    private UUID caseId;
    private AuthenticatedUser beneficiary;
    private AuthenticatedUser analyst;

    @BeforeEach
    void setUp() {
        portfolioId = UUID.randomUUID();
        planId = UUID.randomUUID();
        allocationId = UUID.randomUUID();
        eventId = UUID.randomUUID();
        caseId = UUID.randomUUID();
        beneficiary = principal(BENEFICIARY_ID, UserRole.BENEFICIARY);
        analyst = principal(ANALYST_ID, UserRole.ANALYST);
        createScenario();
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM audit_events WHERE case_id = ? OR event_id = ?", caseId, eventId);
        jdbc.update("DELETE FROM case_assignments WHERE case_id = ?", caseId);
        jdbc.update("DELETE FROM succession_cases WHERE id = ?", caseId);
        jdbc.update("DELETE FROM succession_events WHERE id = ?", eventId);
        jdbc.update("DELETE FROM plan_beneficiaries WHERE id = ?", allocationId);
        jdbc.update("DELETE FROM succession_plans WHERE id = ?", planId);
        jdbc.update("DELETE FROM portfolios WHERE id = ?", portfolioId);
    }

    @Test
    void buildsAVerifiableChainAndConsolidatedCaseReport() {
        record("CASE_CREATED", UUID.randomUUID(), null, Map.of("caseStatus", "ELIGIBLE"));
        record("OPERATION_REQUESTED", UUID.randomUUID(),
                Map.of("caseStatus", "ELIGIBLE"),
                Map.of("caseStatus", "AWAITING_AUTHORIZATION"));
        record("OPERATION_AUTHORIZED", UUID.randomUUID(),
                Map.of("caseStatus", "AWAITING_AUTHORIZATION"),
                Map.of("caseStatus", "AUTHORIZED", "ruleVersion", 1));

        var events = queries.findByCase(beneficiary, caseId);
        var verification = queries.verify(analyst);
        var report = queries.report(beneficiary, caseId);

        assertThat(events).hasSize(3);
        assertThat(events).extracting(AuditEventView::sequenceNumber).isSorted();
        assertThat(events.get(1).previousHash()).isEqualTo(events.get(0).currentHash());
        assertThat(verification.valid()).isTrue();
        assertThat(report.auditEventCount()).isEqualTo(3);
        assertThat(report.actions()).containsEntry("OPERATION_REQUESTED", 1L);
        assertThat(report.ruleVersion()).isEqualTo(1);
        assertThat(report.sessionChainValid()).isTrue();
    }

    @Test
    void detectsDatabaseTampering() {
        record("CASE_CREATED", UUID.randomUUID(), null, Map.of("caseStatus", "ELIGIBLE"));
        var second = record("CASE_UPDATED", UUID.randomUUID(),
                Map.of("caseStatus", "ELIGIBLE"),
                Map.of("caseStatus", "AUTHORIZED"));

        jdbc.update("UPDATE audit_events SET new_state = '{\"caseStatus\":\"REJECTED\"}'::jsonb WHERE id = ?",
                second.id());

        var verification = audit.verify(SESSION_ID);
        assertThat(verification.valid()).isFalse();
        assertThat(verification.invalidSequences()).contains(second.sequenceNumber());
    }

    @Test
    void enforcesRelationshipAndVerificationRoles() {
        record("CASE_CREATED", UUID.randomUUID(), null, Map.of("caseStatus", "ELIGIBLE"));

        assertThatThrownBy(() -> queries.findByCase(
                principal(UUID.randomUUID(), UserRole.BENEFICIARY), caseId))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> queries.verify(beneficiary))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(queries.findByCase(analyst, caseId)).hasSize(1);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void rollsBackTheAuditWithTheFailedBusinessTransaction() {
        var before = countAuditEvents();
        var transaction = new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            record("ROLLBACK_TEST", UUID.randomUUID(), null, Map.of("caseStatus", "ELIGIBLE"));
            throw new IllegalStateException("falha simulada");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(countAuditEvents()).isEqualTo(before);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void serializesConcurrentEventsInTheSameSession() throws Exception {
        var start = new CountDownLatch(1);
        var transaction = new TransactionTemplate(transactionManager);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> transaction.execute(status -> {
                await(start);
                return record("CONCURRENT_ONE", UUID.randomUUID(), null, Map.of("caseStatus", "ELIGIBLE"));
            }));
            var second = executor.submit(() -> transaction.execute(status -> {
                await(start);
                return record("CONCURRENT_TWO", UUID.randomUUID(), null, Map.of("caseStatus", "ELIGIBLE"));
            }));
            start.countDown();
            var firstEvent = first.get(10, TimeUnit.SECONDS);
            var secondEvent = second.get(10, TimeUnit.SECONDS);

            assertThat(firstEvent.sequenceNumber()).isNotEqualTo(secondEvent.sequenceNumber());
            assertThat(Math.abs(firstEvent.sequenceNumber() - secondEvent.sequenceNumber())).isEqualTo(1);
        }
        assertThat(audit.verify(SESSION_ID).valid()).isTrue();
    }

    private AuditEventView record(
            String action,
            UUID entityId,
            Map<String, ?> previousState,
            Map<String, ?> newState) {
        return audit.record(
                beneficiary, action, "SUCCESSION_CASE", entityId,
                caseId, eventId, RULE_ID, previousState, newState);
    }

    private long countAuditEvents() {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_events WHERE case_id = ?", Long.class, caseId);
    }

    private void createScenario() {
        jdbc.update("""
                INSERT INTO portfolios
                    (id, session_id, investor_id, name, currency, jurisdiction_code, status)
                VALUES (?, ?, ?, 'Carteira auditável', 'BRL', 'A', 'IN_SUCCESSION')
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
                INSERT INTO succession_events
                    (id, session_id, portfolio_id, plan_id, jurisdiction_rule_id,
                     reported_by, occurred_at, reported_at, contest_deadline,
                     total_amount, asset_snapshot, currency)
                VALUES (?, ?, ?, ?, ?, ?, NOW() - INTERVAL '3 days',
                        NOW() - INTERVAL '2 days', NOW() - INTERVAL '1 day',
                        100.00, '{}'::jsonb, 'BRL')
                """, eventId, SESSION_ID, portfolioId, planId, RULE_ID, BENEFICIARY_ID);
        jdbc.update("""
                INSERT INTO succession_cases
                    (id, session_id, event_id, plan_id, plan_beneficiary_id,
                     jurisdiction_rule_id, allocated_amount, allocation_snapshot, status)
                VALUES (?, ?, ?, ?, ?, ?, 100.00, '{}'::jsonb, 'ELIGIBLE')
                """, caseId, SESSION_ID, eventId, planId, allocationId, RULE_ID);
        jdbc.update("""
                INSERT INTO case_assignments (id, session_id, case_id, user_id)
                VALUES (?, ?, ?, ?)
                """, UUID.randomUUID(), SESSION_ID, caseId, ANALYST_ID);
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
                id, SESSION_ID, "Usuário de auditoria", id + "@legatum.demo",
                "hash", role, true);
    }
}
