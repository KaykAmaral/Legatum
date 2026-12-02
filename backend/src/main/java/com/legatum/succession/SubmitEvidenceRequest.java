package com.legatum.succession;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SubmitEvidenceRequest(
        @NotNull EvidenceType type,
        @NotBlank @Size(max = 10_000) String content) {
}
