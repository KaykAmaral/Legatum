package com.legatum.beneficiary;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

public record SaveSuccessionPlanRequest(
        @Size(max = 1000) String changeReason,
        @NotEmpty List<@Valid BeneficiaryAllocationRequest> beneficiaries) {

    public SaveSuccessionPlanRequest {
        beneficiaries = beneficiaries == null ? null : List.copyOf(beneficiaries);
    }
}
