package com.legatum.beneficiary;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record SuccessionPlanView(
        UUID id,
        int version,
        String status,
        String changeReason,
        OffsetDateTime effectiveFrom,
        OffsetDateTime createdAt,
        List<AllocationView> beneficiaries) {

    public SuccessionPlanView {
        beneficiaries = List.copyOf(beneficiaries);
    }

    public record AllocationView(
            UUID id,
            UUID beneficiaryId,
            String beneficiaryName,
            String relationship,
            BigDecimal percentage) {
    }
}
