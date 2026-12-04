package com.legatum.portfolio;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class PortfolioReadRepository {

    private final JdbcTemplate jdbc;

    PortfolioReadRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    List<UUID> findOwnedPortfolioIds(UUID sessionId, UUID investorId) {
        return jdbc.queryForList("""
                SELECT id
                FROM portfolios
                WHERE session_id = ? AND investor_id = ?
                ORDER BY created_at, id
                """, UUID.class, sessionId, investorId);
    }

    boolean belongsToInteractiveJourney(UUID portfolioId,UUID sessionId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM demo_workflows WHERE portfolio_id=? AND session_id=?)",
                Boolean.class,portfolioId,sessionId));
    }

    Optional<PortfolioRow> findOwnedPortfolio(UUID id, UUID sessionId, UUID investorId) {
        return jdbc.query("""
                SELECT id, session_id, investor_id, name, currency, jurisdiction_code, status
                FROM portfolios
                WHERE id = ? AND session_id = ? AND investor_id = ?
                """, this::portfolioRow, id, sessionId, investorId).stream().findFirst();
    }

    Optional<PortfolioRow> lockOwnedPortfolio(UUID id, UUID sessionId, UUID investorId) {
        return jdbc.query("""
                SELECT id, session_id, investor_id, name, currency, jurisdiction_code, status
                FROM portfolios
                WHERE id = ? AND session_id = ? AND investor_id = ?
                FOR UPDATE
                """, this::portfolioRow, id, sessionId, investorId).stream().findFirst();
    }

    Optional<PortfolioRow> lockPortfolio(UUID id, UUID sessionId) {
        return jdbc.query("""
                SELECT id, session_id, investor_id, name, currency, jurisdiction_code, status
                FROM portfolios
                WHERE id = ? AND session_id = ?
                FOR UPDATE
                """, this::portfolioRow, id, sessionId).stream().findFirst();
    }

    Optional<PortfolioRow> findPortfolio(UUID id, UUID sessionId) {
        return jdbc.query("""
                SELECT id, session_id, investor_id, name, currency, jurisdiction_code, status
                FROM portfolios
                WHERE id = ? AND session_id = ?
                """, this::portfolioRow, id, sessionId).stream().findFirst();
    }

    List<AssetRow> findAssets(UUID portfolioId, UUID sessionId) {
        return jdbc.query("""
                SELECT id, name, symbol, quantity, unit_price, currency
                FROM assets
                WHERE portfolio_id = ? AND session_id = ?
                ORDER BY created_at, id
                """, (result, rowNumber) -> new AssetRow(
                        result.getObject("id", UUID.class),
                        result.getString("name"),
                        result.getString("symbol"),
                        result.getBigDecimal("quantity"),
                        result.getBigDecimal("unit_price"),
                        result.getString("currency").trim()), portfolioId, sessionId);
    }

    Optional<PlanRow> findActivePlan(UUID portfolioId, UUID sessionId) {
        return jdbc.query("""
                SELECT id, version, status, effective_from
                FROM succession_plans
                WHERE portfolio_id = ? AND session_id = ? AND status = 'ACTIVE'
                """, (result, rowNumber) -> new PlanRow(
                        result.getObject("id", UUID.class),
                        result.getInt("version"),
                        result.getString("status"),
                        result.getObject("effective_from", java.time.OffsetDateTime.class)),
                portfolioId, sessionId).stream().findFirst();
    }

    List<AllocationRow> findDistribution(UUID planId, UUID sessionId) {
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

    void markInSuccession(UUID portfolioId, UUID sessionId) {
        jdbc.update("""
                UPDATE portfolios
                SET status = 'IN_SUCCESSION'
                WHERE id = ? AND session_id = ? AND status = 'ACTIVE'
                """, portfolioId, sessionId);
    }

    private PortfolioRow portfolioRow(ResultSet result, int rowNumber) throws SQLException {
        return new PortfolioRow(
                result.getObject("id", UUID.class),
                result.getObject("session_id", UUID.class),
                result.getObject("investor_id", UUID.class),
                result.getString("name"),
                result.getString("currency").trim(),
                result.getString("jurisdiction_code").trim(),
                result.getString("status"));
    }

    record PortfolioRow(
            UUID id,
            UUID sessionId,
            UUID investorId,
            String name,
            String currency,
            String jurisdictionCode,
            String status) {
    }

    record AssetRow(
            UUID id,
            String name,
            String symbol,
            java.math.BigDecimal quantity,
            java.math.BigDecimal unitPrice,
            String currency) {
    }

    record PlanRow(UUID id, int version, String status, java.time.OffsetDateTime effectiveFrom) {
    }

    record AllocationRow(
            UUID id,
            UUID beneficiaryId,
            String beneficiaryName,
            String relationship,
            java.math.BigDecimal percentage) {
    }
}
