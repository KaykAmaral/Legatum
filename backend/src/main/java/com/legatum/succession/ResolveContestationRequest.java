package com.legatum.succession;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ResolveContestationRequest(
        @NotNull ContestationDecision decision,
        @NotBlank @Size(max = 2_000) String resolution) {
}
