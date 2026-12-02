package com.legatum.audit;

import java.util.List;
import java.util.UUID;

public record AuditVerificationView(
        UUID sessionId,
        boolean valid,
        long eventCount,
        List<Long> invalidSequences) {

    public AuditVerificationView {
        invalidSequences = List.copyOf(invalidSequences);
    }
}
