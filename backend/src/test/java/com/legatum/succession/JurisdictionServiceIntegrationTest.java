package com.legatum.succession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.legatum.auth.AuthenticatedUser;
import com.legatum.auth.UserRole;
import com.legatum.shared.ResourceNotFoundException;

@SpringBootTest
@Transactional
class JurisdictionServiceIntegrationTest {

    private static final UUID SESSION_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID INVESTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000101");
    private static final UUID BENEFICIARY_ID = UUID.fromString("00000000-0000-0000-0000-000000000102");
    private static final UUID FIRST_CONFIRMER_ID = UUID.fromString("00000000-0000-0000-0000-000000000103");
    private static final UUID ANALYST_ID = UUID.fromString("00000000-0000-0000-0000-000000000104");
    private static final UUID SECOND_CONFIRMER_ID = UUID.fromString("00000000-0000-0000-0000-000000000106");
    private static final UUID RULE_A_ID = UUID.fromString("70000000-0000-0000-0000-000000000001");
    private static final UUID RULE_B_ID = UUID.fromString("70000000-0000-0000-0000-000000000002");

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JurisdictionService jurisdictions;

    @Autowired
    private SuccessionService succession;

    private AuthenticatedUser beneficiary;
    private AuthenticatedUser analyst;

    @BeforeEach
    void setUp() {
        beneficiary = principal(BENEFICIARY_ID, UserRole.BENEFICIARY);
        analyst = principal(ANALYST_ID, UserRole.ANALYST);
    }

    @Test
    void persistsTheApprovedFictitiousRuleParameters() {
        assertThat(jdbc.queryForMap("""
                SELECT required_confirmations, contest_period_hours,
                       requires_analyst_review, redemption_penalty
                FROM jurisdiction_rules WHERE id = ?
                """, RULE_A_ID))
                .containsEntry("required_confirmations", 2)
                .containsEntry("contest_period_hours", 48)
                .containsEntry("requires_analyst_review", false);
        assertThat(jdbc.queryForObject(
                "SELECT redemption_penalty FROM jurisdiction_rules WHERE id = ?",
                java.math.BigDecimal.class, RULE_A_ID)).isEqualByComparingTo("0.0000");

        assertThat(jdbc.queryForMap("""
                SELECT required_confirmations, contest_period_hours,
                       requires_analyst_review, redemption_penalty
                FROM jurisdiction_rules WHERE id = ?
                """, RULE_B_ID))
                .containsEntry("required_confirmations", 2)
                .containsEntry("contest_period_hours", 72)
                .containsEntry("requires_analyst_review", true);
        assertThat(jdbc.queryForObject(
                "SELECT redemption_penalty FROM jurisdiction_rules WHERE id = ?",
                java.math.BigDecimal.class, RULE_B_ID)).isEqualByComparingTo("10.0000");
    }

    @Test
    void emitsADeterministicEligibleOpinionForRuleAAfterItsConditions() {
        var caseId = createReadyCase(RULE_A_ID);

        var opinion = jurisdictions.evaluate(beneficiary, caseId);

        assertThat(opinion.ruleCode()).isEqualTo("A");
        assertThat(opinion.ruleVersion()).isEqualTo(1);
        assertThat(opinion.result()).isEqualTo("ELIGIBLE");
        assertThat(opinion.impediments()).isEmpty();
        assertThat(opinion.conditions()).allMatch(RuleConditionView::satisfied);
        assertThat(caseStatus(caseId)).isEqualTo("ELIGIBLE");
    }

    @Test
    void keepsRuleBPendingUntilAnAssignedAnalystApprovesIt() {
        var caseId = createReadyCase(RULE_B_ID);
        assign(caseId, ANALYST_ID);

        var pending = jurisdictions.evaluate(beneficiary, caseId);
        assertThat(pending.result()).isEqualTo("PENDING");
        assertThat(pending.impediments()).containsExactly("ANALYST_REVIEW");
        assertThat(caseStatus(caseId)).isEqualTo("ANALYST_REVIEW");

        var approved = jurisdictions.review(
                analyst,
                caseId,
                new SubmitAnalystReviewRequest(
                        AnalystDecision.APPROVED,
                        "Condições fictícias verificadas manualmente"));
        assertThat(approved.result()).isEqualTo("ELIGIBLE");
        assertThat(approved.ruleCode()).isEqualTo("B");
        assertThat(succession.timeline(beneficiary, caseId))
                .extracting(CaseTimelineEntry::type)
                .contains("ANALYST_REVIEW_REGISTERED");
    }

    @Test
    void blocksUnassignedAnalystsAndOpenContestations() {
        var caseId = createReadyCase(RULE_B_ID);
        var eventId = jdbc.queryForObject(
                "SELECT event_id FROM succession_cases WHERE id = ?", UUID.class, caseId);
        jdbc.update("""
                INSERT INTO contestations
                    (id, session_id, event_id, submitted_by, reason)
                VALUES (?, ?, ?, ?, 'Contestação fictícia aberta')
                """, UUID.randomUUID(), SESSION_ID, eventId, BENEFICIARY_ID);

        var blocked = jurisdictions.evaluate(beneficiary, caseId);
        assertThat(blocked.result()).isEqualTo("PENDING");
        assertThat(blocked.impediments()).contains("NO_OPEN_CONTESTATION", "ANALYST_REVIEW");
        assertThat(caseStatus(caseId)).isEqualTo("CONTESTATION_PERIOD");

        jdbc.update("DELETE FROM contestations WHERE event_id = ?", eventId);
        jurisdictions.evaluate(beneficiary, caseId);
        assertThatThrownBy(() -> jurisdictions.review(
                analyst,
                caseId,
                new SubmitAnalystReviewRequest(AnalystDecision.APPROVED, "Sem atribuição")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void recordsAJustifiedRejectionOnlyOnceForTheSameContext() {
        var caseId = createReadyCase(RULE_B_ID);
        assign(caseId, ANALYST_ID);
        jurisdictions.evaluate(beneficiary, caseId);

        var rejected = jurisdictions.review(
                analyst,
                caseId,
                new SubmitAnalystReviewRequest(
                        AnalystDecision.REJECTED,
                        "Impedimento fictício identificado na revisão"));

        assertThat(rejected.result()).isEqualTo("REJECTED");
        assertThat(caseStatus(caseId)).isEqualTo("REJECTED");
        assertThatThrownBy(() -> jurisdictions.review(
                analyst,
                caseId,
                new SubmitAnalystReviewRequest(AnalystDecision.APPROVED, "Tentativa duplicada")))
                .isInstanceOf(JurisdictionConflictException.class);
    }

    @Test
    void requiresFiscalOpinionForTheGermanReview() {
        var caseId=createReadyCase(UUID.fromString("70000000-0000-0000-0000-000000000003"));
        assign(caseId,ANALYST_ID);
        assertThat(jurisdictions.evaluate(beneficiary,caseId).impediments()).contains("FISCAL_OPINION");
        var approval=new SubmitAnalystReviewRequest(AnalystDecision.APPROVED,"Revisão fictícia");
        assertThatThrownBy(()->jurisdictions.review(analyst,caseId,approval)).isInstanceOf(JurisdictionConflictException.class);
        jurisdictions.fiscalOpinion(analyst,caseId,"Parecer fictício");
        assertThat(jurisdictions.review(analyst,caseId,approval).result()).isEqualTo("ELIGIBLE");
    }

    private UUID createReadyCase(UUID ruleId) {
        var portfolioId = UUID.randomUUID();
        var planId = UUID.randomUUID();
        var allocationId = UUID.randomUUID();
        var eventId = UUID.randomUUID();
        var caseId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO portfolios
                    (id, session_id, investor_id, name, currency, jurisdiction_code, status)
                VALUES (?, ?, ?, 'Carteira jurisdicional', 'BRL',
                        (SELECT code FROM jurisdiction_rules WHERE id = ?), 'IN_SUCCESSION')
                """, portfolioId, SESSION_ID, INVESTOR_ID, ruleId);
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
                VALUES (?, ?, ?, ?, ?, ?, NOW() - INTERVAL '4 days',
                        NOW() - INTERVAL '3 days', NOW() - INTERVAL '1 hour',
                        100.00, '{}'::jsonb, 'BRL')
                """, eventId, SESSION_ID, portfolioId, planId, ruleId, BENEFICIARY_ID);
        jdbc.update("""
                INSERT INTO succession_cases
                    (id, session_id, event_id, plan_id, plan_beneficiary_id,
                     jurisdiction_rule_id, allocated_amount, allocation_snapshot, status)
                VALUES (?, ?, ?, ?, ?, ?, 100.00, '{}'::jsonb, 'CONTESTATION_PERIOD')
                """, caseId, SESSION_ID, eventId, planId, allocationId, ruleId);
        for (var type : EvidenceType.forCount(3)) {
            jdbc.update("""
                    INSERT INTO evidences
                        (id, session_id, case_id, submitted_by, type, content,
                         document_hash, status, reviewed_by, reviewed_at)
                    VALUES (?, ?, ?, ?, ?, 'FICTÍCIO', ?, 'APPROVED', ?, NOW())
                    """, UUID.randomUUID(), SESSION_ID, caseId, BENEFICIARY_ID,
                    type.name(), hashFor(type), ANALYST_ID);
        }
        insertConfirmation(caseId, FIRST_CONFIRMER_ID);
        insertConfirmation(caseId, SECOND_CONFIRMER_ID);
        return caseId;
    }

    private void insertConfirmation(UUID caseId, UUID confirmerId) {
        jdbc.update("""
                INSERT INTO confirmations
                    (id, session_id, case_id, confirmer_id, evidence_set_hash, statement)
                VALUES (?, ?, ?, ?, ?, 'CONFIRMAÇÃO FICTÍCIA')
                """, UUID.randomUUID(), SESSION_ID, caseId, confirmerId,
                "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd");
    }

    private void assign(UUID caseId, UUID analystId) {
        jdbc.update("""
                INSERT INTO case_assignments (id, session_id, case_id, user_id)
                VALUES (?, ?, ?, ?)
                """, UUID.randomUUID(), SESSION_ID, caseId, analystId);
    }

    private String caseStatus(UUID caseId) {
        return jdbc.queryForObject(
                "SELECT status FROM succession_cases WHERE id = ?", String.class, caseId);
    }

    private AuthenticatedUser principal(UUID userId, UserRole role) {
        return new AuthenticatedUser(
                userId, SESSION_ID, "Usuário jurisdicional",
                userId + "@legatum.demo", "hash", role, true);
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
