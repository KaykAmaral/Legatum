package com.legatum.succession;

import java.time.OffsetDateTime;
import java.util.UUID;

public record ContestationView(
        UUID id,
        UUID caseId,
        UUID eventId,
        UUID submittedBy,
        String reason,
        String status,
        UUID resolvedBy,
        String resolution,
        OffsetDateTime createdAt,
        OffsetDateTime resolvedAt) {
}
