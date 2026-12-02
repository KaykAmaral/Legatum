package com.legatum.audit;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

public record AuditEventView(
        UUID id,
        long sequenceNumber,
        UUID actorId,
        String actorRole,
        String action,
        String entityType,
        UUID entityId,
        UUID caseId,
        UUID eventId,
        UUID ruleId,
        Map<String, Object> previousState,
        Map<String, Object> newState,
        String previousHash,
        String currentHash,
        OffsetDateTime createdAt) {
}
