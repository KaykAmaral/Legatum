package com.legatum.succession;

public record RuleConditionView(
        String code,
        boolean satisfied,
        String description) {
}
