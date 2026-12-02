package com.legatum.succession;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record JurisdictionOpinionView(
        UUID caseId,
        String ruleCode,
        int ruleVersion,
        String result,
        List<RuleConditionView> conditions,
        List<String> impediments,
        OffsetDateTime evaluatedAt) {
}
