package com.legatum.succession;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class ConfirmationRepository {

    private final JdbcTemplate jdbc;

    ConfirmationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Optional<ConfirmationContext> lockContext(UUID caseId, UUID sessionId) {
        return jdbc.query("""
                SELECT cases.id, cases.status, cases.jurisdiction_rule_id,
                       event.reported_by, allocation.beneficiary_id,
                       rule.required_confirmations
                FROM succession_cases cases
                JOIN succession_events event
                  ON event.id = cases.event_id AND event.session_id = cases.session_id
                JOIN plan_beneficiaries allocation
                  ON allocation.id = cases.plan_beneficiary_id
                 AND allocation.session_id = cases.session_id
                JOIN jurisdiction_rules rule ON rule.id = cases.jurisdiction_rule_id
                WHERE cases.id = ? AND cases.session_id = ?
                FOR UPDATE OF cases
                """, (result, rowNumber) -> new ConfirmationContext(
                        result.getObject("id", UUID.class),
                        SuccessionCaseStatus.valueOf(result.getString("status")),
                        result.getObject("jurisdiction_rule_id", UUID.class),
                        result.getObject("reported_by", UUID.class),
                        result.getObject("beneficiary_id", UUID.class),
                        result.getInt("required_confirmations")),
                caseId, sessionId).stream().findFirst();
    }

    Optional<ConfirmationContext> findContext(UUID caseId, UUID sessionId) {
        return jdbc.query("""
                SELECT cases.id, cases.status, cases.jurisdiction_rule_id,
                       event.reported_by, allocation.beneficiary_id,
                       rule.required_confirmations
                FROM succession_cases cases
                JOIN succession_events event
                  ON event.id = cases.event_id AND event.session_id = cases.session_id
                JOIN plan_beneficiaries allocation
                  ON allocation.id = cases.plan_beneficiary_id
                 AND allocation.session_id = cases.session_id
                JOIN jurisdiction_rules rule ON rule.id = cases.jurisdiction_rule_id
                WHERE cases.id = ? AND cases.session_id = ?
                """, (result, rowNumber) -> new ConfirmationContext(
                        result.getObject("id", UUID.class),
                        SuccessionCaseStatus.valueOf(result.getString("status")),
                        result.getObject("jurisdiction_rule_id", UUID.class),
                        result.getObject("reported_by", UUID.class),
                        result.getObject("beneficiary_id", UUID.class),
                        result.getInt("required_confirmations")),
                caseId, sessionId).stream().findFirst();
    }

    List<EvidenceHashRow> findApprovedEvidenceHashes(UUID caseId, UUID sessionId) {
        return jdbc.query("""
                SELECT type, document_hash
                FROM evidences
                WHERE case_id = ? AND session_id = ? AND status = 'APPROVED'
                ORDER BY type, document_hash
                """, (result, rowNumber) -> new EvidenceHashRow(
                        result.getString("type"),
                        result.getString("document_hash")), caseId, sessionId);
    }

    int insert(UUID id, UUID sessionId, UUID caseId, UUID confirmerId,
            String evidenceSetHash, String statement) {
        return jdbc.update("""
                INSERT INTO confirmations
                    (id, session_id, case_id, confirmer_id, evidence_set_hash, statement)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (case_id, confirmer_id, evidence_set_hash) DO NOTHING
                """, id, sessionId, caseId, confirmerId, evidenceSetHash, statement);
    }

    List<ConfirmationView> findAll(UUID caseId, UUID sessionId, String evidenceSetHash) {
        return jdbc.query("""
                SELECT id, case_id, confirmer_id, evidence_set_hash, created_at
                FROM confirmations
                WHERE case_id = ? AND session_id = ? AND evidence_set_hash = ?
                ORDER BY created_at, id
                """, (result, rowNumber) -> new ConfirmationView(
                        result.getObject("id", UUID.class),
                        result.getObject("case_id", UUID.class),
                        result.getObject("confirmer_id", UUID.class),
                        result.getString("evidence_set_hash"),
                        result.getObject("created_at", OffsetDateTime.class)),
                caseId, sessionId, evidenceSetHash);
    }

    int countDistinct(UUID caseId, UUID sessionId, String evidenceSetHash) {
        var count = jdbc.queryForObject("""
                SELECT COUNT(DISTINCT confirmer_id)
                FROM confirmations
                WHERE case_id = ? AND session_id = ? AND evidence_set_hash = ?
                """, Integer.class, caseId, sessionId, evidenceSetHash);
        return count == null ? 0 : count;
    }

    boolean hasConfirmation(UUID caseId, UUID sessionId, UUID confirmerId, String evidenceSetHash) {
        var count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM confirmations
                WHERE case_id = ? AND session_id = ? AND confirmer_id = ?
                  AND evidence_set_hash = ?
                """, Integer.class, caseId, sessionId, confirmerId, evidenceSetHash);
        return count != null && count > 0;
    }

    List<OffsetDateTime> findTimes(UUID caseId, UUID sessionId) {
        return jdbc.queryForList("""
                SELECT created_at FROM confirmations
                WHERE case_id = ? AND session_id = ?
                ORDER BY created_at, id
                """, OffsetDateTime.class, caseId, sessionId);
    }

    record ConfirmationContext(
            UUID caseId,
            SuccessionCaseStatus status,
            UUID ruleId,
            UUID reportedBy,
            UUID beneficiaryId,
            int requiredConfirmations) {
    }

    record EvidenceHashRow(String type, String hash) {
    }
}
