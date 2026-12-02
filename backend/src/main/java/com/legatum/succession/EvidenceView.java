package com.legatum.succession;

import java.time.OffsetDateTime;
import java.util.UUID;

public record EvidenceView(
        UUID id,
        UUID caseId,
        UUID submittedBy,
        EvidenceType type,
        String content,
        String documentHash,
        String authenticityStatus,
        String eligibilityStatus,
        String operationalAuthorizationStatus,
        UUID reviewedBy,
        String reviewReason,
        OffsetDateTime reviewedAt,
        OffsetDateTime createdAt) {
}
