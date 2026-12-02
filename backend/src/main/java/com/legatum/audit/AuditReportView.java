package com.legatum.audit;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

public record AuditReportView(
        UUID caseId,
        UUID eventId,
        String currentStatus,
        UUID ruleId,
        String ruleCode,
        int ruleVersion,
        long auditEventCount,
        Map<String, Long> actions,
        OffsetDateTime firstEventAt,
        OffsetDateTime lastEventAt,
        boolean sessionChainValid) {
}
