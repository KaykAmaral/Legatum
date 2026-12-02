package com.legatum.succession;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SubmitContestationRequest(
        UUID caseId,
        UUID eventId,
        @NotBlank @Size(max = 2_000) String reason) {
}
