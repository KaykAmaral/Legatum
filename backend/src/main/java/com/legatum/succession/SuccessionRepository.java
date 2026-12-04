package com.legatum.succession;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class SuccessionRepository {

    private final JdbcTemplate jdbc;

    SuccessionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Optional<RuleRow> findApplicableRule(String code, OffsetDateTime occurredAt) {
        return jdbc.query("""
                SELECT id, version, contest_period_hours
                FROM jurisdiction_rules
                WHERE code = ? AND effective_from <= ?
                ORDER BY effective_from DESC, version DESC
                LIMIT 1
                """, (result, rowNumber) -> new RuleRow(
                        result.getObject("id", UUID.class),
                        result.getInt("version"),
                        result.getInt("contest_period_hours")), code, occurredAt).stream().findFirst();
    }

    int requiredDocuments(UUID ruleId) {
        return jdbc.queryForObject("SELECT COALESCE((configuration->>'requiredDocumentCount')::integer, CASE code WHEN 'A' THEN 5 WHEN 'B' THEN 3 WHEN 'C' THEN 2 ELSE NULL END) FROM jurisdiction_rules WHERE id=?",
                Integer.class,ruleId);
    }

    void insertEvent(
            UUID id,
            UUID sessionId,
            UUID portfolioId,
            UUID planId,
            UUID ruleId,
            UUID reportedBy,
            OffsetDateTime occurredAt,
            OffsetDateTime contestDeadline,
            BigDecimal totalAmount,
            String snapshotJson,
            String currency) {
        jdbc.update("""
                INSERT INTO succession_events
                    (id, session_id, portfolio_id, plan_id, jurisdiction_rule_id,
                     reported_by, occurred_at, contest_deadline, total_amount,
                     asset_snapshot, currency)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?)
                """, id, sessionId, portfolioId, planId, ruleId, reportedBy, occurredAt,
                contestDeadline, totalAmount, snapshotJson, currency);
    }

    void insertCase(
            UUID id,
            UUID sessionId,
            UUID eventId,
            UUID planId,
            UUID planBeneficiaryId,
            UUID ruleId,
            BigDecimal amount,
            int requiredDocuments,
            String allocationJson) {
        jdbc.update("""
                INSERT INTO succession_cases
                    (id, session_id, event_id, plan_id, plan_beneficiary_id,
                     jurisdiction_rule_id, allocated_amount, required_document_count, allocation_snapshot)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb))
                """, id, sessionId, eventId, planId, planBeneficiaryId, ruleId, amount, requiredDocuments, allocationJson);
    }

    List<SuccessionCaseView> findCasesForBeneficiary(UUID sessionId, UUID beneficiaryId) {
        return queryCases("""
                WHERE cases.session_id = ? AND allocation.beneficiary_id = ?
                """, sessionId, beneficiaryId);
    }

    List<SuccessionCaseView> findAssignedCases(UUID sessionId, UUID userId) {
        return queryCases("""
                JOIN case_assignments assignment
                  ON assignment.case_id = cases.id AND assignment.session_id = cases.session_id
                WHERE cases.session_id = ? AND assignment.user_id = ?
                """, sessionId, userId);
    }

    List<EvidenceType> requiredEvidence(UUID caseId, UUID sessionId) {
        int count=jdbc.queryForObject("SELECT required_document_count FROM succession_cases WHERE id=? AND session_id=?",
                Integer.class,caseId,sessionId);
        return EvidenceType.forCount(count);
    }

    boolean caseExists(UUID caseId, UUID sessionId) {
        var count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM succession_cases WHERE id = ? AND session_id = ?",
                Integer.class,
                caseId,
                sessionId);
        return count != null && count == 1;
    }

    boolean isAssignableProfessional(UUID userId, UUID sessionId) {
        var count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM users
                WHERE id = ? AND session_id = ? AND active = TRUE
                  AND role IN ('ANALYST', 'OPERATOR')
                """, Integer.class, userId, sessionId);
        return count != null && count == 1;
    }

    void assign(UUID caseId, UUID sessionId, UUID userId) {
        jdbc.update("""
                INSERT INTO case_assignments (id, session_id, case_id, user_id)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (case_id, user_id) DO NOTHING
                """, UUID.randomUUID(), sessionId, caseId, userId);
    }

    boolean isAssigned(UUID caseId, UUID sessionId, UUID userId) {
        var count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM case_assignments
                WHERE case_id = ? AND session_id = ? AND user_id = ?
                """, Integer.class, caseId, sessionId, userId);
        return count != null && count > 0;
    }

    Optional<EventTimelineRow> findEventForCase(UUID caseId, UUID sessionId) {
        return jdbc.query("""
                SELECT event.id AS event_id, event.reported_at,
                       cases.created_at, cases.updated_at, cases.status
                FROM succession_cases cases
                JOIN succession_events event ON event.id = cases.event_id
                WHERE cases.id = ? AND cases.session_id = ?
                """, (result, rowNumber) -> new EventTimelineRow(
                        result.getObject("event_id", UUID.class),
                        result.getObject("reported_at", OffsetDateTime.class),
                        result.getObject("created_at", OffsetDateTime.class),
                        result.getObject("updated_at", OffsetDateTime.class),
                        result.getString("status")), caseId, sessionId).stream().findFirst();
    }

    List<OffsetDateTime> findNotificationTimes(UUID caseId, UUID sessionId) {
        return jdbc.queryForList("""
                SELECT created_at FROM notifications
                WHERE case_id = ? AND session_id = ?
                ORDER BY created_at
                """, OffsetDateTime.class, caseId, sessionId);
    }

    boolean hasActiveEvidence(UUID caseId, UUID sessionId, EvidenceType type) {
        var count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM evidences
                WHERE case_id = ? AND session_id = ? AND type = ?
                  AND status IN ('PENDING', 'APPROVED')
                """, Integer.class, caseId, sessionId, type.name());
        return count != null && count > 0;
    }

    void insertEvidence(UUID id, UUID sessionId, UUID caseId, UUID submittedBy,
            EvidenceType type, String content, String hash) {
        jdbc.update("""
                INSERT INTO evidences
                    (id, session_id, case_id, submitted_by, type, content, document_hash)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, sessionId, caseId, submittedBy, type.name(), content, hash);
    }

    Optional<EvidenceView> findEvidence(UUID evidenceId, UUID caseId, UUID sessionId) {
        return queryEvidences("WHERE evidence.id = ? AND evidence.case_id = ? AND evidence.session_id = ?",
                evidenceId, caseId, sessionId).stream().findFirst();
    }

    List<EvidenceView> findEvidences(UUID caseId, UUID sessionId) {
        return queryEvidences("WHERE evidence.case_id = ? AND evidence.session_id = ?", caseId, sessionId);
    }

    int reviewEvidence(UUID evidenceId, UUID reviewerId, EvidenceDecision decision,
            String reason, OffsetDateTime reviewedAt) {
        return jdbc.update("""
                UPDATE evidences
                SET status = ?, reviewed_by = ?, review_reason = ?, reviewed_at = ?
                WHERE id = ? AND status = 'PENDING'
                """, decision.name(), reviewerId, reason, reviewedAt, evidenceId);
    }

    long countDistinctActiveTypes(UUID caseId, UUID sessionId) {
        var count = jdbc.queryForObject("""
                SELECT COUNT(DISTINCT type) FROM evidences
                WHERE case_id = ? AND session_id = ?
                  AND status IN ('PENDING', 'APPROVED')
                """, Long.class, caseId, sessionId);
        return count == null ? 0 : count;
    }

    long countDistinctApprovedTypes(UUID caseId, UUID sessionId) {
        var count = jdbc.queryForObject("""
                SELECT COUNT(DISTINCT type) FROM evidences
                WHERE case_id = ? AND session_id = ? AND status = 'APPROVED'
                """, Long.class, caseId, sessionId);
        return count == null ? 0 : count;
    }

    Optional<SuccessionCaseStatus> findCaseStatus(UUID caseId, UUID sessionId) {
        return jdbc.query("SELECT status FROM succession_cases WHERE id = ? AND session_id = ?",
                (result, rowNumber) -> SuccessionCaseStatus.valueOf(result.getString("status")),
                caseId, sessionId).stream().findFirst();
    }

    Optional<CaseAuditContext> findAuditContext(UUID caseId, UUID sessionId) {
        return jdbc.query("""
                SELECT id, event_id, jurisdiction_rule_id, status, version
                FROM succession_cases
                WHERE id = ? AND session_id = ?
                """, (result, rowNumber) -> new CaseAuditContext(
                        result.getObject("id", UUID.class),
                        result.getObject("event_id", UUID.class),
                        result.getObject("jurisdiction_rule_id", UUID.class),
                        SuccessionCaseStatus.valueOf(result.getString("status")),
                        result.getLong("version")), caseId, sessionId).stream().findFirst();
    }

    void updateCaseStatus(UUID caseId, UUID sessionId, SuccessionCaseStatus status) {
        jdbc.update("""
                UPDATE succession_cases
                SET status = ?, version = version + 1, updated_at = NOW()
                WHERE id = ? AND session_id = ?
                """, status.name(), caseId, sessionId);
    }

    List<EvidenceTimelineRow> findEvidenceTimeline(UUID caseId, UUID sessionId) {
        return jdbc.query("""
                SELECT type, status, created_at, reviewed_at
                FROM evidences
                WHERE case_id = ? AND session_id = ?
                ORDER BY created_at, id
                """, (result, rowNumber) -> new EvidenceTimelineRow(
                        result.getString("type"),
                        result.getString("status"),
                        result.getObject("created_at", OffsetDateTime.class),
                        result.getObject("reviewed_at", OffsetDateTime.class)),
                caseId, sessionId);
    }

    private List<EvidenceView> queryEvidences(String clause, Object... parameters) {
        return jdbc.query("""
                SELECT evidence.id, evidence.case_id, evidence.submitted_by, evidence.type,
                       evidence.content, evidence.document_hash, evidence.status,
                       evidence.reviewed_by, evidence.review_reason, evidence.reviewed_at,
                       evidence.created_at
                FROM evidences evidence
                """ + clause + " ORDER BY evidence.created_at, evidence.id",
                (result, rowNumber) -> new EvidenceView(
                        result.getObject("id", UUID.class),
                        result.getObject("case_id", UUID.class),
                        result.getObject("submitted_by", UUID.class),
                        EvidenceType.valueOf(result.getString("type")),
                        result.getString("content"),
                        result.getString("document_hash"),
                        result.getString("status"),
                        "NOT_EVALUATED",
                        "NOT_EVALUATED",
                        result.getObject("reviewed_by", UUID.class),
                        result.getString("review_reason"),
                        result.getObject("reviewed_at", OffsetDateTime.class),
                        result.getObject("created_at", OffsetDateTime.class)), parameters);
    }

    private List<SuccessionCaseView> queryCases(String accessClause, Object... parameters) {
        var sql = """
                SELECT cases.id, cases.event_id, allocation.beneficiary_id,
                       beneficiary.full_name AS beneficiary_name,
                       allocation.percentage, cases.allocated_amount, cases.status,
                       cases.version, cases.created_at, cases.updated_at
                FROM succession_cases cases
                JOIN plan_beneficiaries allocation
                  ON allocation.id = cases.plan_beneficiary_id
                 AND allocation.session_id = cases.session_id
                JOIN users beneficiary
                  ON beneficiary.id = allocation.beneficiary_id
                 AND beneficiary.session_id = cases.session_id
                """ + accessClause + " ORDER BY cases.created_at DESC, cases.id";
        return jdbc.query(sql, (result, rowNumber) -> new SuccessionCaseView(
                result.getObject("id", UUID.class),
                result.getObject("event_id", UUID.class),
                result.getObject("beneficiary_id", UUID.class),
                result.getString("beneficiary_name"),
                result.getBigDecimal("percentage"),
                result.getBigDecimal("allocated_amount"),
                result.getString("status"),
                result.getLong("version"),
                result.getObject("created_at", OffsetDateTime.class),
                result.getObject("updated_at", OffsetDateTime.class)), parameters);
    }

    record RuleRow(UUID id, int version, int contestPeriodHours) {
    }

    record EventTimelineRow(
            UUID eventId,
            OffsetDateTime reportedAt,
            OffsetDateTime caseCreatedAt,
            OffsetDateTime caseUpdatedAt,
            String status) {
    }

    record EvidenceTimelineRow(
            String type,
            String status,
            OffsetDateTime submittedAt,
            OffsetDateTime reviewedAt) {
    }

    record CaseAuditContext(
            UUID caseId,
            UUID eventId,
            UUID ruleId,
            SuccessionCaseStatus status,
            long version) {
    }
}
