package com.legatum.demo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import com.legatum.auth.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

@RestController
@RequestMapping("/api/demo/custom-families")
class CustomDemoFamilyController {
    private final CustomDemoFamilyService families;
    CustomDemoFamilyController(CustomDemoFamilyService families) { this.families = families; }

    @PostMapping
    CustomDemoFamilyService.Family create(@AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody CreateFamily request) {
        return families.create(actor, request);
    }

    @GetMapping
    List<CustomDemoFamilyService.Family> list(@AuthenticationPrincipal AuthenticatedUser actor) {
        return families.list(actor);
    }

    record CreateFamily(@NotBlank @Size(max = 100) String name,
            @NotBlank @Size(max = 150) String investorName,
            @NotBlank @Size(max = 150) String bankName,
            @NotBlank @Pattern(regexp = "[A-Z]{2}") String countryCode,
            @NotNull @DecimalMin("0.01") @Digits(integer = 11, fraction = 2) BigDecimal initialAmount,
            @NotEmpty @Size(max = 30) List<@Valid Beneficiary> beneficiaries) {}
    record Beneficiary(@NotBlank @Size(max = 150) String name,
            @NotBlank @Size(max = 50) String relationship,
            @NotNull @DecimalMin("0.0001") @Digits(integer = 3, fraction = 4) BigDecimal percentage,
            @Pattern(regexp = "[A-Z]{2}") String countryCode,
            @NotNull @Past LocalDate dateOfBirth) {
        Beneficiary(String name, String relationship, BigDecimal percentage) {
            this(name, relationship, percentage, null, null);
        }
    }
}
