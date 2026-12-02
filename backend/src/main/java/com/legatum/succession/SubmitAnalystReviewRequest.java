package com.legatum.succession;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SubmitAnalystReviewRequest(
        @NotNull AnalystDecision decision,
        @NotBlank @Size(max = 2_000) String justification) {
}
