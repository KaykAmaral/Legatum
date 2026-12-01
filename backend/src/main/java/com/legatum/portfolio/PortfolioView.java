package com.legatum.portfolio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record PortfolioView(
        UUID id,
        String name,
        String currency,
        String jurisdictionCode,
        String status,
        BigDecimal totalValue,
        List<AssetView> assets,
        PlanView activePlan) {

    public PortfolioView {
        assets = List.copyOf(assets);
    }

    public record AssetView(
            UUID id,
            String name,
            String symbol,
            BigDecimal quantity,
            BigDecimal unitPrice,
            String currency,
            BigDecimal marketValue) {
    }

    public record PlanView(
            UUID id,
            int version,
            String status,
            OffsetDateTime effectiveFrom,
            List<AllocationView> distribution) {

        public PlanView {
            distribution = List.copyOf(distribution);
        }
    }

    public record AllocationView(
            UUID id,
            UUID beneficiaryId,
            String beneficiaryName,
            String relationship,
            BigDecimal percentage) {
    }
}
