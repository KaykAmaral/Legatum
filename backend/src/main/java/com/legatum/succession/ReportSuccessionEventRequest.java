package com.legatum.succession;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;

public record ReportSuccessionEventRequest(
        @NotNull UUID portfolioId,
        @NotNull OffsetDateTime occurredAt) {
}
