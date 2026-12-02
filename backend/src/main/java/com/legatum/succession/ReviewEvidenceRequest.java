package com.legatum.succession;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReviewEvidenceRequest(
        @NotNull EvidenceDecision decision,
        @Size(max = 2_000) String reason) {
}
