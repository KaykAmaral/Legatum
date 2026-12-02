package com.legatum.succession;

import java.util.Map;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;

public record RequestOperationRequest(
        @NotNull OperationType type,
        Map<String, String> destination,
        @NotNull UUID idempotencyKey) {
}
