package com.legatum.portfolio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record PortfolioSnapshot(
        UUID portfolioId,
        UUID sessionId,
        OffsetDateTime capturedAt,
        String currency,
        String jurisdictionCode,
        BigDecimal totalValue,
        List<AssetSnapshot> assets,
        PlanSnapshot instructions) {

    public PortfolioSnapshot {
        assets = List.copyOf(assets);
    }

    public record AssetSnapshot(
            UUID id,
            String name,
            String symbol,
            BigDecimal quantity,
            BigDecimal unitPrice,
            String currency,
            BigDecimal marketValue) {
    }

    public record PlanSnapshot(UUID id, int version, List<AllocationSnapshot> distribution) {
        public PlanSnapshot {
            distribution = List.copyOf(distribution);
        }
    }

    public record AllocationSnapshot(
            UUID id,
            UUID beneficiaryId,
            String beneficiaryName,
            String relationship,
            BigDecimal percentage) {
    }
}
