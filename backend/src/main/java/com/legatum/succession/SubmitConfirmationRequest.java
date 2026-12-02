package com.legatum.succession;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SubmitConfirmationRequest(
        @NotBlank @Size(max = 1_000) String statement) {
}
