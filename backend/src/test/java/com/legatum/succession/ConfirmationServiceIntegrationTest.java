package com.legatum.succession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.legatum.auth.AuthenticatedUser;
import com.legatum.auth.UserRole;
import com.legatum.shared.ResourceNotFoundException;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

@SpringBootTest
@Transactional
class ConfirmationServiceIntegrationTest {

    private static final UUID SESSION_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID INVESTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000101");
    private static final UUID BENEFICIARY_ID = UUID.fromString("00000000-0000-0000-0000-000000000102");
    private static final UUID FIRST_CONFIRMER_ID = UUID.fromString("00000000-0000-0000-0000-000000000103");
    private static final UUID ANALYST_ID = UUID.fromString("00000000-0000-0000-0000-000000000104");
    private static final UUID SECOND_CONFIRMER_ID = UUID.fromString("00000000-0000-0000-0000-000000000106");

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ConfirmationService confirmations;

    @Autowired
    private SuccessionService succession;

    private UUID portfolioId;
    private UUID planId;
    private UUID allocationId;
    private UUID ruleId;
    private UUID eventId;
    private UUID caseId;
    private AuthenticatedUser firstConfirmer;
    private AuthenticatedUser secondConfirmer;

    @BeforeEach
    void setUp() {
        portfolioId = UUID.randomUUID();
        planId = UUID.randomUUID();
        allocationId = UUID.randomUUID();
        ruleId = UUID.randomUUID();
        eventId = UUID.randomUUID();
        caseId = UUID.randomUUID();
        firstConfirmer = principal(FIRST_CONFIRMER_ID, SESSION_ID, UserRole.CONFIRMER);
        secondConfirmer = principal(SECOND_CONFIRMER_ID, SESSION_ID, UserRole.CONFIRMER);

        jdbc.update("""
                INSERT INTO portfolios
                    (id, session_id, investor_id, name, currency, jurisdiction_code, status)
                VALUES (?, ?, ?, 'Carteira de confirmação', 'BRL', 'A', 'IN_SUCCESSION')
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
                VALUES (?, 'A', 99, 'Regra concorrente', 2, FALSE, 48, 0.0000,
                        NOW() - INTERVAL '30 days')
                """, ruleId);
        jdbc.update("""
                INSERT INTO succession_events
                    (id, session_id, portfolio_id, plan_id, jurisdiction_rule_id,
                     reported_by, occurred_at, reported_at, contest_deadline,
                     total_amount, asset_snapshot, currency)
                VALUES (?, ?, ?, ?, ?, ?, NOW() - INTERVAL '2 days',
                        NOW() - INTERVAL '1 day', NOW() + INTERVAL '1 day',
                        100.00, '{}'::jsonb, 'BRL')
                """, eventId, SESSION_ID, portfolioId, planId, ruleId, BENEFICIARY_ID);
        jdbc.update("""
                INSERT INTO succession_cases
                    (id, session_id, event_id, plan_id, plan_beneficiary_id,
                     jurisdiction_rule_id, allocated_amount, allocation_snapshot, status)
                VALUES (?, ?, ?, ?, ?, ?, 100.00, '{}'::jsonb, 'AWAITING_CONFIRMATIONS')
                """, caseId, SESSION_ID, eventId, planId, allocationId, ruleId);
        for (var type : EvidenceType.forCount(3)) {
            jdbc.update("""
                    INSERT INTO evidences
                        (id, session_id, case_id, submitted_by, type, content,
                         document_hash, status, reviewed_by, reviewed_at)
                    VALUES (?, ?, ?, ?, ?, 'CONTEÚDO FICTÍCIO', ?, 'APPROVED', ?, NOW())
                    """, UUID.randomUUID(), SESSION_ID, caseId, BENEFICIARY_ID, type.name(),
                    hashFor(type), ANALYST_ID);
        }
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM audit_events WHERE case_id = ?", caseId);
        jdbc.update("DELETE FROM confirmations WHERE case_id = ?", caseId);
        jdbc.update("DELETE FROM evidences WHERE case_id = ?", caseId);
        jdbc.update("DELETE FROM succession_cases WHERE id = ?", caseId);
        jdbc.update("DELETE FROM succession_events WHERE id = ?", eventId);
        jdbc.update("DELETE FROM plan_beneficiaries WHERE id = ?", allocationId);
        jdbc.update("DELETE FROM succession_plans WHERE id = ?", planId);
        jdbc.update("DELETE FROM portfolios WHERE id = ?", portfolioId);
        jdbc.update("DELETE FROM jurisdiction_rules WHERE id = ?", ruleId);
    }

    @Test
    void countsDistinctAuthorizedPeopleAndDoesNotIncrementDuplicates() {
        var first = confirmations.confirm(firstConfirmer, caseId, request("CONFIRMAÇÃO UM"));

        assertThat(first.receivedConfirmations()).isEqualTo(1);
        assertThat(first.requiredConfirmations()).isEqualTo(2);
        assertThat(first.caseStatus()).isEqualTo("AWAITING_CONFIRMATIONS");
        assertThat(succession.timeline(
                principal(BENEFICIARY_ID, SESSION_ID, UserRole.BENEFICIARY), caseId))
                .extracting(CaseTimelineEntry::type)
                .contains("INDEPENDENT_CONFIRMATION_REGISTERED");
        assertThatThrownBy(() -> confirmations.confirm(
                firstConfirmer, caseId, request("CONFIRMAÇÃO REPETIDA")))
                .isInstanceOf(ConfirmationConflictException.class)
                .hasMessageContaining("já confirmou");

        var second = confirmations.confirm(secondConfirmer, caseId, request("CONFIRMAÇÃO DOIS"));
        assertThat(second.receivedConfirmations()).isEqualTo(2);
        assertThat(second.caseStatus()).isEqualTo("CONTESTATION_PERIOD");
        assertThat(second.confirmations())
                .extracting(ConfirmationView::confirmerId)
                .containsExactlyInAnyOrder(FIRST_CONFIRMER_ID, SECOND_CONFIRMER_ID);
    }

    @Test
    void appliesRoleSessionResourceAndRequesterSegregation() {
        var beneficiary = principal(BENEFICIARY_ID, SESSION_ID, UserRole.BENEFICIARY);
        var analyst = principal(ANALYST_ID, SESSION_ID, UserRole.ANALYST);
        var requesterWithWrongRoleClaim = principal(BENEFICIARY_ID, SESSION_ID, UserRole.CONFIRMER);
        var otherSession = principal(FIRST_CONFIRMER_ID, UUID.randomUUID(), UserRole.CONFIRMER);

        assertThatThrownBy(() -> confirmations.confirm(beneficiary, caseId, request("NEGADA")))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> confirmations.confirm(analyst, caseId, request("NEGADA")))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> confirmations.confirm(
                requesterWithWrongRoleClaim, caseId, request("NEGADA")))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> confirmations.confirm(otherSession, caseId, request("NEGADA")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void neverLogsTheConfirmationStatementOrEvidenceSetHash() {
        var logger = (Logger) LoggerFactory.getLogger("com.legatum.security.confirmation");
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            var statement = "DECLARAÇÃO-FICTÍCIA-NÃO-DEVE-IR-AO-LOG";
            var progress = confirmations.confirm(firstConfirmer, caseId, request(statement));

            assertThat(appender.list)
                    .extracting(ILoggingEvent::getFormattedMessage)
                    .allSatisfy(message -> {
                        assertThat(message).doesNotContain(statement);
                        assertThat(message).doesNotContain(progress.evidenceSetHash());
                    });
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void serializesSimultaneousConfirmationsWithoutLosingEitherPerson() throws Exception {
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                await(start);
                return confirmations.confirm(firstConfirmer, caseId, request("SIMULTÂNEA UM"));
            });
            var second = executor.submit(() -> {
                await(start);
                return confirmations.confirm(secondConfirmer, caseId, request("SIMULTÂNEA DOIS"));
            });

            start.countDown();
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
        }

        var progress = confirmations.findProgress(firstConfirmer, caseId);
        assertThat(progress.receivedConfirmations()).isEqualTo(2);
        assertThat(progress.caseStatus()).isEqualTo("CONTESTATION_PERIOD");
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(DISTINCT confirmer_id) FROM confirmations WHERE case_id = ?",
                Integer.class,
                caseId)).isEqualTo(2);
    }

    private void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private SubmitConfirmationRequest request(String statement) {
        return new SubmitConfirmationRequest(statement);
    }

    private AuthenticatedUser principal(UUID userId, UUID sessionId, UserRole role) {
        return new AuthenticatedUser(
                userId,
                sessionId,
                "Usuário de confirmação",
                userId + "@legatum.demo",
                "hash",
                role,
                true);
    }

    private String hashFor(EvidenceType type) {
        return switch (type) {
            case DEATH_NOTIFICATION -> "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
            case IDENTITY_PROOF -> "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";
            case RELATIONSHIP_PROOF -> "cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc";
            case ADDITIONAL_PROOF_1 -> "d".repeat(64);
            case ADDITIONAL_PROOF_2 -> "e".repeat(64);
        };
    }
}
