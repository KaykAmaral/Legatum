package com.legatum.succession;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public enum SuccessionCaseStatus {
    AWAITING_DOCUMENTS,
    DOCUMENT_REVIEW,
    AWAITING_CONFIRMATIONS,
    CONTESTATION_PERIOD,
    UNDER_CONTESTATION,
    RULE_EVALUATION,
    ANALYST_REVIEW,
    ELIGIBLE,
    AWAITING_AUTHORIZATION,
    AUTHORIZED,
    COMPLETED,
    REJECTED;

    private static final Map<SuccessionCaseStatus, Set<SuccessionCaseStatus>> ALLOWED = Map.ofEntries(
            Map.entry(AWAITING_DOCUMENTS, EnumSet.of(DOCUMENT_REVIEW, REJECTED)),
            Map.entry(DOCUMENT_REVIEW, EnumSet.of(AWAITING_CONFIRMATIONS, REJECTED)),
            Map.entry(AWAITING_CONFIRMATIONS, EnumSet.of(CONTESTATION_PERIOD, REJECTED)),
            Map.entry(CONTESTATION_PERIOD, EnumSet.of(UNDER_CONTESTATION, RULE_EVALUATION)),
            Map.entry(UNDER_CONTESTATION, EnumSet.of(CONTESTATION_PERIOD, REJECTED)),
            Map.entry(RULE_EVALUATION, EnumSet.of(ANALYST_REVIEW, ELIGIBLE, REJECTED)),
            Map.entry(ANALYST_REVIEW, EnumSet.of(ELIGIBLE, REJECTED)),
            Map.entry(ELIGIBLE, EnumSet.of(AWAITING_AUTHORIZATION)),
            Map.entry(AWAITING_AUTHORIZATION, EnumSet.of(AUTHORIZED, REJECTED)),
            Map.entry(AUTHORIZED, EnumSet.of(COMPLETED, REJECTED)));

    public boolean canTransitionTo(SuccessionCaseStatus target) {
        return ALLOWED.getOrDefault(this, Set.of()).contains(target);
    }
}
