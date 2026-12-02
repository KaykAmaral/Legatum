package com.legatum.succession;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record SuccessionCaseView(
        UUID id,
        UUID eventId,
        UUID beneficiaryId,
        String beneficiaryName,
        BigDecimal percentage,
        BigDecimal allocatedAmount,
        String status,
        long version,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {
}
