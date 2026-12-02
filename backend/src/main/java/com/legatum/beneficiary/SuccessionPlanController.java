package com.legatum.beneficiary;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.legatum.auth.AuthenticatedUser;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/portfolios/{portfolioId}/succession-plans")
class SuccessionPlanController {

    private final SuccessionPlanService plans;

    SuccessionPlanController(SuccessionPlanService plans) {
        this.plans = plans;
    }

    @GetMapping
    List<SuccessionPlanView> findHistory(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID portfolioId) {
        return plans.findHistory(actor, portfolioId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    SuccessionPlanView save(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID portfolioId,
            @Valid @RequestBody SaveSuccessionPlanRequest request) {
        return plans.save(actor, portfolioId, request);
    }

    @PostMapping("/{planId}/revoke")
    @ResponseStatus(HttpStatus.CREATED)
    SuccessionPlanView revoke(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID portfolioId,
            @PathVariable UUID planId,
            @Valid @RequestBody RevokeSuccessionPlanRequest request) {
        return plans.revoke(actor, portfolioId, planId, request);
    }
}
