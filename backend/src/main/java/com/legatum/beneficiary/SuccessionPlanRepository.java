package com.legatum.beneficiary;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class SuccessionPlanRepository {

    private final JdbcTemplate jdbc;

    SuccessionPlanRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    List<PlanRow> findHistory(UUID portfolioId, UUID sessionId) {
        return jdbc.query("""
                SELECT id, version, status, change_reason, effective_from, created_at
                FROM succession_plans
                WHERE portfolio_id = ? AND session_id = ?
                ORDER BY version DESC
                """, (result, rowNumber) -> new PlanRow(
                        result.getObject("id", UUID.class),
                        result.getInt("version"),
                        result.getString("status"),
                        result.getString("change_reason"),
                        result.getObject("effective_from", OffsetDateTime.class),
                        result.getObject("created_at", OffsetDateTime.class)), portfolioId, sessionId);
    }

    Optional<PlanRow> findActive(UUID portfolioId, UUID sessionId) {
        return jdbc.query("""
                SELECT id, version, status, change_reason, effective_from, created_at
                FROM succession_plans
                WHERE portfolio_id = ? AND session_id = ? AND status = 'ACTIVE'
                """, (result, rowNumber) -> new PlanRow(
                        result.getObject("id", UUID.class),
                        result.getInt("version"),
                        result.getString("status"),
                        result.getString("change_reason"),
                        result.getObject("effective_from", OffsetDateTime.class),
                        result.getObject("created_at", OffsetDateTime.class)), portfolioId, sessionId)
                .stream().findFirst();
    }

    int nextVersion(UUID portfolioId) {
        return jdbc.queryForObject(
                "SELECT COALESCE(MAX(version), 0) + 1 FROM succession_plans WHERE portfolio_id = ?",
                Integer.class,
                portfolioId);
    }

    List<AllocationRow> findAllocations(UUID planId, UUID sessionId) {
        return jdbc.query("""
                SELECT allocation.id,
                       allocation.beneficiary_id,
                       beneficiary.full_name AS beneficiary_name,
                       allocation.relationship,
                       allocation.percentage
                FROM plan_beneficiaries allocation
                JOIN users beneficiary
                  ON beneficiary.id = allocation.beneficiary_id
                 AND beneficiary.session_id = allocation.session_id
                WHERE allocation.plan_id = ? AND allocation.session_id = ?
                ORDER BY allocation.created_at, allocation.id
                """, (result, rowNumber) -> new AllocationRow(
                        result.getObject("id", UUID.class),
                        result.getObject("beneficiary_id", UUID.class),
                        result.getString("beneficiary_name"),
                        result.getString("relationship"),
                        result.getBigDecimal("percentage")), planId, sessionId);
    }

    boolean isActiveBeneficiary(UUID beneficiaryId, UUID sessionId) {
        var count = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM users
                WHERE id = ?
                  AND session_id = ?
                  AND role = 'BENEFICIARY'
                  AND active = TRUE
                """, Integer.class, beneficiaryId, sessionId);
        return count != null && count == 1;
    }

    void supersedeActive(UUID portfolioId, UUID sessionId) {
        jdbc.update("""
                UPDATE succession_plans
                SET status = 'SUPERSEDED'
                WHERE portfolio_id = ? AND session_id = ? AND status = 'ACTIVE'
                """, portfolioId, sessionId);
    }

    void insertPlan(
            UUID id,
            UUID sessionId,
            UUID portfolioId,
            int version,
            String status,
            UUID createdBy,
            String reason) {
        jdbc.update("""
                INSERT INTO succession_plans
                    (id, session_id, portfolio_id, version, status, created_by,
                     change_reason, effective_from)
                VALUES (?, ?, ?, ?, ?, ?, ?, NOW())
                """, id, sessionId, portfolioId, version, status, createdBy, reason);
    }

    void insertAllocation(
            UUID id,
            UUID sessionId,
            UUID planId,
            UUID beneficiaryId,
            String relationship,
            BigDecimal percentage) {
        jdbc.update("""
                INSERT INTO plan_beneficiaries
                    (id, session_id, plan_id, beneficiary_id, relationship, percentage)
                VALUES (?, ?, ?, ?, ?, ?)
                """, id, sessionId, planId, beneficiaryId, relationship, percentage);
    }

    record PlanRow(
            UUID id,
            int version,
            String status,
            String changeReason,
            OffsetDateTime effectiveFrom,
            OffsetDateTime createdAt) {
    }

    record AllocationRow(
            UUID id,
            UUID beneficiaryId,
            String beneficiaryName,
            String relationship,
            BigDecimal percentage) {
    }
}
