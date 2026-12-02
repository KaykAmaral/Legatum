package com.legatum.beneficiary;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RevokeSuccessionPlanRequest(@NotBlank @Size(max = 1000) String reason) {
}
