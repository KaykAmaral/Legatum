package com.legatum.succession;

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
@RequestMapping("/api")
class SuccessionController {

    private final SuccessionService succession;

    SuccessionController(SuccessionService succession) {
        this.succession = succession;
    }

    @PostMapping("/succession-events")
    @ResponseStatus(HttpStatus.CREATED)
    SuccessionEventView report(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody ReportSuccessionEventRequest request) {
        return succession.report(actor, request);
    }

    @GetMapping("/succession-cases")
    List<SuccessionCaseView> findCases(@AuthenticationPrincipal AuthenticatedUser actor) {
        return succession.findAccessibleCases(actor);
    }

    @GetMapping("/succession-cases/{caseId}")
    SuccessionCaseView findCase(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID caseId) {
        return succession.findAccessibleCase(actor, caseId);
    }

    @GetMapping("/succession-cases/{caseId}/timeline")
    List<CaseTimelineEntry> timeline(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID caseId) {
        return succession.timeline(actor, caseId);
    }

    @PostMapping("/succession-cases/{caseId}/assignments")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void assign(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID caseId,
            @Valid @RequestBody CaseAssignmentRequest request) {
        succession.assignProfessional(actor, caseId, request);
    }
}
