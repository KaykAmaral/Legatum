package com.legatum.succession;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

public record OperationView(
        UUID id,
        UUID caseId,
        UUID requestedBy,
        UUID authorizedBy,
        UUID executedBy,
        OperationType type,
        OperationStatus status,
        BigDecimal grossAmount,
        BigDecimal penaltyRate,
        BigDecimal penaltyAmount,
        BigDecimal netAmount,
        Map<String, String> destination,
        UUID idempotencyKey,
        OffsetDateTime createdAt,
        OffsetDateTime authorizedAt,
        OffsetDateTime executedAt) {
}
