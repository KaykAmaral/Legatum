package com.legatum.succession;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class ContestationRepository {

    private final JdbcTemplate jdbc;

    ContestationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    List<AffectedCase> lockByCase(UUID caseId, UUID sessionId) {
        return queryAffected("WHERE cases.id = ? AND cases.session_id = ? ORDER BY cases.id FOR UPDATE OF cases",
                caseId, sessionId);
    }

    List<AffectedCase> lockByEvent(UUID eventId, UUID sessionId) {
        return queryAffected("WHERE cases.event_id = ? AND cases.session_id = ? ORDER BY cases.id FOR UPDATE OF cases",
                eventId, sessionId);
    }

    private List<AffectedCase> queryAffected(String clause, Object... parameters) {
        return jdbc.query("""
                SELECT cases.id, cases.event_id, cases.jurisdiction_rule_id, cases.status,
                       allocation.beneficiary_id, event.contest_deadline
                FROM succession_cases cases
                JOIN succession_events event
                  ON event.id = cases.event_id AND event.session_id = cases.session_id
                JOIN plan_beneficiaries allocation
                  ON allocation.id = cases.plan_beneficiary_id
                 AND allocation.session_id = cases.session_id
                """ + clause,
                (result, rowNumber) -> new AffectedCase(
                        result.getObject("id", UUID.class),
                        result.getObject("event_id", UUID.class),
                        result.getObject("jurisdiction_rule_id", UUID.class),
                        SuccessionCaseStatus.valueOf(result.getString("status")),
                        result.getObject("beneficiary_id", UUID.class),
                        result.getObject("contest_deadline", OffsetDateTime.class)), parameters);
    }

    void insert(UUID id, UUID sessionId, UUID caseId, UUID eventId, UUID submittedBy, String reason) {
        jdbc.update("""
                INSERT INTO contestations
                    (id, session_id, case_id, event_id, submitted_by, reason)
                VALUES (?, ?, ?, ?, ?, ?)
                """, id, sessionId, caseId, eventId, submittedBy, reason);
    }

    Optional<ContestationView> lockContestation(UUID id, UUID sessionId) {
        return query("WHERE id = ? AND session_id = ? FOR UPDATE", id, sessionId).stream().findFirst();
    }

    Optional<ContestationView> find(UUID id, UUID sessionId) {
        return query("WHERE id = ? AND session_id = ?", id, sessionId).stream().findFirst();
    }

    private List<ContestationView> query(String clause, Object... parameters) {
        return jdbc.query("""
                SELECT id, case_id, event_id, submitted_by, reason, status,
                       resolved_by, resolution, created_at, resolved_at
                FROM contestations
                """ + clause, (result, rowNumber) -> new ContestationView(
                        result.getObject("id", UUID.class),
                        result.getObject("case_id", UUID.class),
                        result.getObject("event_id", UUID.class),
                        result.getObject("submitted_by", UUID.class),
                        result.getString("reason"),
                        result.getString("status"),
                        result.getObject("resolved_by", UUID.class),
                        result.getString("resolution"),
                        result.getObject("created_at", OffsetDateTime.class),
                        result.getObject("resolved_at", OffsetDateTime.class)), parameters);
    }

    int resolve(UUID id, UUID analystId, ContestationDecision decision,
            String resolution, OffsetDateTime resolvedAt) {
        return jdbc.update("""
                UPDATE contestations
                SET status = ?, resolved_by = ?, resolution = ?, resolved_at = ?
                WHERE id = ? AND status IN ('OPEN', 'UNDER_REVIEW')
                """, decision.name(), analystId, resolution, resolvedAt, id);
    }

    boolean analystAssignedToAny(UUID analystId, UUID sessionId, List<UUID> caseIds) {
        return caseIds.stream().anyMatch(caseId -> {
            var count = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM case_assignments
                    WHERE case_id = ? AND session_id = ? AND user_id = ?
                    """, Integer.class, caseId, sessionId, analystId);
            return count != null && count > 0;
        });
    }

    boolean hasOtherOpen(UUID caseId, UUID eventId, UUID excludedId, UUID sessionId) {
        var count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM contestations
                WHERE session_id = ? AND id <> ? AND status IN ('OPEN', 'UNDER_REVIEW')
                  AND (case_id = ? OR event_id = ?)
                """, Integer.class, sessionId, excludedId, caseId, eventId);
        return count != null && count > 0;
    }

    void updateCaseStatus(UUID caseId, UUID sessionId, SuccessionCaseStatus status) {
        jdbc.update("""
                UPDATE succession_cases
                SET status = ?, version = version + 1, updated_at = NOW()
                WHERE id = ? AND session_id = ?
                """, status.name(), caseId, sessionId);
    }

    void blockOperation(UUID caseId, UUID sessionId) {
        jdbc.update("""
                UPDATE operations
                SET status = 'BLOCKED', authorized_at = NULL, authorization_snapshot = NULL
                WHERE case_id = ? AND session_id = ? AND status IN ('REQUESTED', 'AUTHORIZED')
                """, caseId, sessionId);
    }

    List<ContestationTimelineRow> findTimeline(UUID caseId, UUID eventId, UUID sessionId) {
        return jdbc.query("""
                SELECT status, created_at, resolved_at FROM contestations
                WHERE session_id = ? AND (case_id = ? OR event_id = ?)
                ORDER BY created_at, id
                """, (result, rowNumber) -> new ContestationTimelineRow(
                        result.getString("status"),
                        result.getObject("created_at", OffsetDateTime.class),
                        result.getObject("resolved_at", OffsetDateTime.class)),
                sessionId, caseId, eventId);
    }

    record AffectedCase(
            UUID caseId,
            UUID eventId,
            UUID ruleId,
            SuccessionCaseStatus status,
            UUID beneficiaryId,
            OffsetDateTime contestDeadline) {
    }

    record ContestationTimelineRow(String status, OffsetDateTime createdAt, OffsetDateTime resolvedAt) {
    }
}
