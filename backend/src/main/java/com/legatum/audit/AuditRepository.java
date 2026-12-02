package com.legatum.audit;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class AuditRepository {

    private final JdbcTemplate jdbc;

    AuditRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    void lockSession(UUID sessionId) {
        jdbc.queryForObject(
                "SELECT id FROM demo_sessions WHERE id = ? FOR UPDATE",
                UUID.class,
                sessionId);
    }

    Optional<AuditRow> findLast(UUID sessionId) {
        return query("WHERE session_id = ? ORDER BY sequence_number DESC LIMIT 1", sessionId)
                .stream().findFirst();
    }

    String normalizeJson(String json) {
        if (json == null) {
            return null;
        }
        return jdbc.queryForObject("SELECT CAST(? AS jsonb)::text", String.class, json);
    }

    void insert(
            UUID id,
            UUID sessionId,
            long sequence,
            UUID actorId,
            String actorRole,
            String action,
            String entityType,
            UUID entityId,
            UUID caseId,
            UUID eventId,
            UUID ruleId,
            String previousState,
            String newState,
            String previousHash,
            String currentHash,
            OffsetDateTime createdAt) {
        jdbc.update("""
                INSERT INTO audit_events
                    (id, session_id, sequence_number, actor_id, actor_role,
                     action, entity_type, entity_id, case_id, event_id, rule_id,
                     previous_state, new_state, previous_hash, current_hash, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                        CAST(? AS jsonb), CAST(? AS jsonb), ?, ?, ?)
                """, id, sessionId, sequence, actorId, actorRole,
                action, entityType, entityId, caseId, eventId, ruleId,
                previousState, newState, previousHash, currentHash, createdAt);
    }

    List<AuditRow> findBySession(UUID sessionId) {
        return query("WHERE session_id = ? ORDER BY sequence_number", sessionId);
    }

    List<AuditRow> findByCase(UUID caseId, UUID sessionId) {
        return query("WHERE case_id = ? AND session_id = ? ORDER BY sequence_number", caseId, sessionId);
    }

    Optional<CaseReportRow> findCaseReport(UUID caseId, UUID sessionId) {
        return jdbc.query("""
                SELECT cases.id, cases.event_id, cases.status,
                       cases.jurisdiction_rule_id, rule.code, rule.version
                FROM succession_cases cases
                JOIN jurisdiction_rules rule ON rule.id = cases.jurisdiction_rule_id
                WHERE cases.id = ? AND cases.session_id = ?
                """, (result, rowNumber) -> new CaseReportRow(
                        result.getObject("id", UUID.class),
                        result.getObject("event_id", UUID.class),
                        result.getString("status"),
                        result.getObject("jurisdiction_rule_id", UUID.class),
                        result.getString("code"),
                        result.getInt("version")), caseId, sessionId).stream().findFirst();
    }

    private List<AuditRow> query(String clause, Object... parameters) {
        return jdbc.query("""
                SELECT id, session_id, sequence_number, actor_id, actor_role,
                       action, entity_type, entity_id, case_id, event_id, rule_id,
                       previous_state::text AS previous_state,
                       new_state::text AS new_state,
                       previous_hash, current_hash, created_at
                FROM audit_events
                """ + clause, (result, rowNumber) -> new AuditRow(
                        result.getObject("id", UUID.class),
                        result.getObject("session_id", UUID.class),
                        result.getLong("sequence_number"),
                        result.getObject("actor_id", UUID.class),
                        result.getString("actor_role"),
                        result.getString("action"),
                        result.getString("entity_type"),
                        result.getObject("entity_id", UUID.class),
                        result.getObject("case_id", UUID.class),
                        result.getObject("event_id", UUID.class),
                        result.getObject("rule_id", UUID.class),
                        result.getString("previous_state"),
                        result.getString("new_state"),
                        result.getString("previous_hash"),
                        result.getString("current_hash"),
                        result.getObject("created_at", OffsetDateTime.class)), parameters);
    }

    record AuditRow(
            UUID id,
            UUID sessionId,
            long sequenceNumber,
            UUID actorId,
            String actorRole,
            String action,
            String entityType,
            UUID entityId,
            UUID caseId,
            UUID eventId,
            UUID ruleId,
            String previousState,
            String newState,
            String previousHash,
            String currentHash,
            OffsetDateTime createdAt) {
    }

    record CaseReportRow(
            UUID caseId,
            UUID eventId,
            String status,
            UUID ruleId,
            String ruleCode,
            int ruleVersion) {
    }
}
