package com.legatum.succession;

import java.time.OffsetDateTime;
import java.util.UUID;

public record ConfirmationView(
        UUID id,
        UUID caseId,
        UUID confirmerId,
        String evidenceSetHash,
        OffsetDateTime createdAt) {
}
