package com.legatum.succession;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record SuccessionEventView(
        UUID id,
        UUID portfolioId,
        UUID planId,
        UUID jurisdictionRuleId,
        int jurisdictionRuleVersion,
        OffsetDateTime occurredAt,
        OffsetDateTime reportedAt,
        OffsetDateTime contestDeadline,
        BigDecimal totalAmount,
        String currency,
        String status,
        List<SuccessionCaseView> cases) {

    public SuccessionEventView {
        cases = List.copyOf(cases);
    }
}
