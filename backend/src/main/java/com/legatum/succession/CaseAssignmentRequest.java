package com.legatum.succession;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

public record CaseAssignmentRequest(@NotNull UUID userId) {
}
