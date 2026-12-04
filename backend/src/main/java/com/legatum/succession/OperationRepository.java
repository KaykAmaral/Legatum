package com.legatum.succession;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class OperationRepository {

    private final JdbcTemplate jdbc;

    OperationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Optional<OperationContext> lockContext(UUID caseId, UUID sessionId) {
        return jdbc.query("""
                SELECT cases.id, cases.status, cases.allocated_amount, cases.version,
                       cases.jurisdiction_rule_id, allocation.beneficiary_id,
                       event.contest_deadline, rule.code AS rule_code,
                       rule.version AS rule_version, rule.required_confirmations,cases.required_document_count,
                       COALESCE((rule.configuration->>'requiresFiscalOpinion')::boolean,false) AS needs_fiscal,
                       cases.fiscal_approved_at IS NOT NULL AS fiscal_approved,
                       rule.requires_analyst_review, rule.redemption_penalty,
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
                       (SELECT COUNT(*) FROM analyst_reviews review
                        WHERE review.case_id = cases.id AND review.session_id = cases.session_id
                          AND review.rule_id = cases.jurisdiction_rule_id
                          AND review.decision = 'APPROVED') AS approved_reviews
                FROM succession_cases cases
                JOIN succession_events event
                  ON event.id = cases.event_id AND event.session_id = cases.session_id
                JOIN plan_beneficiaries allocation
                  ON allocation.id = cases.plan_beneficiary_id
                 AND allocation.session_id = cases.session_id
                JOIN jurisdiction_rules rule ON rule.id = cases.jurisdiction_rule_id
                WHERE cases.id = ? AND cases.session_id = ?
                FOR UPDATE OF cases
                """, (result, rowNumber) -> new OperationContext(
                        result.getObject("id", UUID.class),
                        SuccessionCaseStatus.valueOf(result.getString("status")),
                        result.getBigDecimal("allocated_amount"),
                        result.getLong("version"),
                        result.getObject("jurisdiction_rule_id", UUID.class),
                        result.getObject("beneficiary_id", UUID.class),
                        result.getObject("contest_deadline", OffsetDateTime.class),
                        result.getString("rule_code"),
                        result.getInt("rule_version"),
                        result.getInt("required_confirmations"),
                        result.getBoolean("requires_analyst_review"),
                        result.getBigDecimal("redemption_penalty"),
                        result.getInt("required_document_count"),result.getBoolean("needs_fiscal"),result.getBoolean("fiscal_approved"),
                        result.getInt("approved_documents"),
                        result.getInt("confirmations"),
                        result.getInt("open_contestations"),
                        result.getInt("approved_reviews")), caseId, sessionId).stream().findFirst();
    }

    boolean isAssignedOperator(UUID caseId, UUID sessionId, UUID userId) {
        var count = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM case_assignments assignment
                JOIN users actor
                  ON actor.id = assignment.user_id AND actor.session_id = assignment.session_id
                WHERE assignment.case_id = ? AND assignment.session_id = ?
                  AND assignment.user_id = ? AND actor.role = 'OPERATOR' AND actor.active = TRUE
                """, Integer.class, caseId, sessionId, userId);
        return count != null && count > 0;
    }

    Optional<OperationRow> findByIdempotencyKey(UUID sessionId, UUID key) {
        return query("WHERE operation.session_id = ? AND operation.idempotency_key = ?", sessionId, key)
                .stream().findFirst();
    }

    Optional<OperationRow> findByCase(UUID caseId, UUID sessionId) {
        return query("WHERE operation.case_id = ? AND operation.session_id = ?", caseId, sessionId)
                .stream().findFirst();
    }

    Optional<OperationRow> find(UUID operationId, UUID sessionId) {
        return query("WHERE operation.id = ? AND operation.session_id = ?", operationId, sessionId)
                .stream().findFirst();
    }

    Optional<OperationRow> lock(UUID operationId, UUID sessionId) {
        return query("WHERE operation.id = ? AND operation.session_id = ? FOR UPDATE OF operation",
                operationId, sessionId).stream().findFirst();
    }

    void insert(UUID id, UUID sessionId, UUID caseId, UUID requestedBy,
            OperationType type, BigDecimal grossAmount, BigDecimal penaltyRate,
            BigDecimal penaltyAmount, BigDecimal netAmount, String destinationJson,
            UUID idempotencyKey) {
        jdbc.update("""
                INSERT INTO operations
                    (id, session_id, case_id, requested_by, type, status,
                     gross_amount, penalty_rate, penalty_amount, net_amount,
                     destination, idempotency_key)
                VALUES (?, ?, ?, ?, ?, 'REQUESTED', ?, ?, ?, ?, CAST(? AS jsonb), ?)
                """, id, sessionId, caseId, requestedBy, type.name(), grossAmount,
                penaltyRate, penaltyAmount, netAmount, destinationJson, idempotencyKey);
    }

    int authorize(UUID operationId, UUID operatorId, String snapshotJson,
            boolean verifyDestination, OffsetDateTime authorizedAt) {
        return jdbc.update("""
                UPDATE operations
                SET status = 'AUTHORIZED', authorized_by = ?,
                    authorization_snapshot = CAST(? AS jsonb), authorized_at = ?,
                    destination_verified_at = CASE WHEN ? THEN ? ELSE NULL END
                WHERE id = ? AND status = 'REQUESTED'
                """, operatorId, snapshotJson, authorizedAt,
                verifyDestination, authorizedAt, operationId);
    }

    int execute(UUID operationId, UUID operatorId, String receiptJson, OffsetDateTime executedAt) {
        return jdbc.update("""
                UPDATE operations
                SET status = 'EXECUTED', executed_by = ?,
                    execution_receipt = CAST(? AS jsonb), executed_at = ?
                WHERE id = ? AND status = 'AUTHORIZED'
                """, operatorId, receiptJson, executedAt, operationId);
    }

    List<OperationTimelineRow> findTimeline(UUID caseId, UUID sessionId) {
        return jdbc.query("""
                SELECT type, status, created_at, authorized_at, executed_at
                FROM operations
                WHERE case_id = ? AND session_id = ?
                ORDER BY created_at, id
                """, (result, rowNumber) -> new OperationTimelineRow(
                        result.getString("type"),
                        result.getString("status"),
                        result.getObject("created_at", OffsetDateTime.class),
                        result.getObject("authorized_at", OffsetDateTime.class),
                        result.getObject("executed_at", OffsetDateTime.class)), caseId, sessionId);
    }

    private List<OperationRow> query(String clause, Object... parameters) {
        return jdbc.query("""
                SELECT operation.id, operation.case_id, operation.requested_by,
                       operation.authorized_by, operation.executed_by, operation.type,
                       operation.status, operation.gross_amount, operation.penalty_rate,
                       operation.penalty_amount, operation.net_amount,
                       operation.destination::text AS destination,
                       operation.idempotency_key, operation.created_at,
                       operation.authorized_at, operation.executed_at
                FROM operations operation
                """ + clause, (result, rowNumber) -> new OperationRow(
                        result.getObject("id", UUID.class),
                        result.getObject("case_id", UUID.class),
                        result.getObject("requested_by", UUID.class),
                        result.getObject("authorized_by", UUID.class),
                        result.getObject("executed_by", UUID.class),
                        OperationType.valueOf(result.getString("type")),
                        OperationStatus.valueOf(result.getString("status")),
                        result.getBigDecimal("gross_amount"),
                        result.getBigDecimal("penalty_rate"),
                        result.getBigDecimal("penalty_amount"),
                        result.getBigDecimal("net_amount"),
                        result.getString("destination"),
                        result.getObject("idempotency_key", UUID.class),
                        result.getObject("created_at", OffsetDateTime.class),
                        result.getObject("authorized_at", OffsetDateTime.class),
                        result.getObject("executed_at", OffsetDateTime.class)), parameters);
    }

    record OperationContext(
            UUID caseId,
            SuccessionCaseStatus status,
            BigDecimal allocatedAmount,
            long caseVersion,
            UUID ruleId,
            UUID beneficiaryId,
            OffsetDateTime contestDeadline,
            String ruleCode,
            int ruleVersion,
            int requiredConfirmations,
            boolean requiresAnalystReview,
            BigDecimal redemptionPenalty,
            int requiredDocuments, boolean requiresFiscal, boolean fiscalApproved,
            int approvedDocuments,
            int confirmations,
            int openContestations,
            int approvedReviews) {
    }

    record OperationRow(
            UUID id,
            UUID caseId,
            UUID requestedBy,
            UUID authorizedBy,
            UUID executedBy,
            OperationType type,
            OperationStatus status,
            BigDecimal grossAmount,
            BigDecimal penaltyRate,
            BigDecimal penaltyAmount,
            BigDecimal netAmount,
            String destinationJson,
            UUID idempotencyKey,
            OffsetDateTime createdAt,
            OffsetDateTime authorizedAt,
            OffsetDateTime executedAt) {
    }

    record OperationTimelineRow(
            String type,
            String status,
            OffsetDateTime requestedAt,
            OffsetDateTime authorizedAt,
            OffsetDateTime executedAt) {
    }
}
