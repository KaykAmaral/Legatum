package com.legatum.succession;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class JurisdictionRepository {

    private final JdbcTemplate jdbc;

    JurisdictionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Optional<RuleEvaluationContext> lockContext(UUID caseId, UUID sessionId) {
        return queryContext(" FOR UPDATE OF cases", caseId, sessionId);
    }

    Optional<RuleEvaluationContext> findContext(UUID caseId, UUID sessionId) {
        return queryContext("", caseId, sessionId);
    }

    private Optional<RuleEvaluationContext> queryContext(String suffix, UUID caseId, UUID sessionId) {
        return jdbc.query("""
                SELECT cases.id, cases.status, cases.jurisdiction_rule_id,
                       rule.code, rule.version, rule.required_confirmations, cases.required_document_count,
                       COALESCE((rule.configuration->>'requiresFiscalOpinion')::boolean,false) AS needs_fiscal,
                       cases.fiscal_approved_at IS NOT NULL AS fiscal_approved,
                       rule.requires_analyst_review, event.contest_deadline,
                       (SELECT COUNT(DISTINCT evidence.type) FROM evidences evidence
                        WHERE evidence.case_id = cases.id AND evidence.session_id = cases.session_id
                          AND evidence.status = 'APPROVED') AS approved_documents,
                       (SELECT COUNT(DISTINCT confirmation.confirmer_id) FROM confirmations confirmation
                        WHERE confirmation.case_id = cases.id
                          AND confirmation.session_id = cases.session_id) AS confirmations,
                       (SELECT COUNT(*) FROM contestations contestation
                        WHERE contestation.session_id = cases.session_id
                          AND contestation.status IN ('OPEN', 'UNDER_REVIEW')
                          AND (contestation.case_id = cases.id OR contestation.event_id = cases.event_id))
                          AS open_contestations,
                       COALESCE((SELECT string_agg(evidence.type || ':' || evidence.document_hash, E'\\n'
                                                  ORDER BY evidence.type, evidence.document_hash)
                                 FROM evidences evidence
                                 WHERE evidence.case_id = cases.id
                                   AND evidence.session_id = cases.session_id
                                   AND evidence.status = 'APPROVED'), '') AS evidence_context
                FROM succession_cases cases
                JOIN succession_events event
                  ON event.id = cases.event_id AND event.session_id = cases.session_id
                JOIN jurisdiction_rules rule ON rule.id = cases.jurisdiction_rule_id
                WHERE cases.id = ? AND cases.session_id = ?
                """ + suffix, (result, rowNumber) -> new RuleEvaluationContext(
                        result.getObject("id", UUID.class),
                        SuccessionCaseStatus.valueOf(result.getString("status")),
                        result.getObject("jurisdiction_rule_id", UUID.class),
                        result.getString("code"),
                        result.getInt("version"),
                        result.getInt("required_confirmations"),
                        result.getBoolean("requires_analyst_review"),
                        result.getObject("contest_deadline", OffsetDateTime.class),
                        result.getInt("required_document_count"),result.getBoolean("needs_fiscal"),result.getBoolean("fiscal_approved"),
                        result.getInt("approved_documents"),
                        result.getInt("confirmations"),
                        result.getInt("open_contestations"),
                        result.getString("evidence_context")), caseId, sessionId).stream().findFirst();
    }

    void recordFiscalApproval(UUID caseId,UUID sessionId,UUID analystId) {
        jdbc.update("UPDATE succession_cases SET fiscal_approved_at=NOW(),fiscal_approved_by=? WHERE id=? AND session_id=?",
                analystId,caseId,sessionId);
    }

    Optional<AnalystDecision> findReview(UUID caseId, UUID sessionId, String contextHash) {
        return jdbc.query("""
                SELECT review.decision
                FROM analyst_reviews review
                WHERE review.case_id = ? AND review.session_id = ?
                  AND review.decision_context_hash = ?
                """, (result, rowNumber) -> AnalystDecision.valueOf(result.getString("decision")),
                caseId, sessionId, contextHash).stream().findFirst();
    }

    int insertReview(UUID id, UUID sessionId, UUID caseId, UUID analystId,
            UUID ruleId, String contextHash, AnalystDecision decision, String justification) {
        return jdbc.update("""
                INSERT INTO analyst_reviews
                    (id, session_id, case_id, analyst_id, rule_id,
                     decision_context_hash, decision, justification)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (case_id, decision_context_hash) DO NOTHING
                """, id, sessionId, caseId, analystId, ruleId,
                contextHash, decision.name(), justification);
    }

    List<ReviewTimelineRow> findReviewTimeline(UUID caseId, UUID sessionId) {
        return jdbc.query("""
                SELECT decision, created_at FROM analyst_reviews
                WHERE case_id = ? AND session_id = ? ORDER BY created_at, id
                """, (result, rowNumber) -> new ReviewTimelineRow(
                        result.getString("decision"),
                        result.getObject("created_at", OffsetDateTime.class)), caseId, sessionId);
    }

    record RuleEvaluationContext(
            UUID caseId,
            SuccessionCaseStatus status,
            UUID ruleId,
            String ruleCode,
            int ruleVersion,
            int requiredConfirmations,
            boolean requiresAnalystReview,
            OffsetDateTime contestDeadline,
            int requiredDocuments, boolean requiresFiscal, boolean fiscalApproved,
            int approvedDocuments,
            int confirmations,
            int openContestations,
            String evidenceContext) {
    }

    record ReviewTimelineRow(String decision, OffsetDateTime createdAt) {
    }
}
