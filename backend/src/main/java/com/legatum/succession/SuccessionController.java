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
    private final EvidenceService evidences;
    private final ConfirmationService confirmations;
    private final JurisdictionService jurisdictions;
    private final ContestationService contestations;
    private final OperationService operations;

    SuccessionController(
            SuccessionService succession,
            EvidenceService evidences,
            ConfirmationService confirmations,
            JurisdictionService jurisdictions,
            ContestationService contestations,
            OperationService operations) {
        this.succession = succession;
        this.evidences = evidences;
        this.confirmations = confirmations;
        this.jurisdictions = jurisdictions;
        this.contestations = contestations;
        this.operations = operations;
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

    @PostMapping("/succession-cases/{caseId}/evidences")
    @ResponseStatus(HttpStatus.CREATED)
    EvidenceView submitEvidence(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID caseId,
            @Valid @RequestBody SubmitEvidenceRequest request) {
        return evidences.submit(actor, caseId, request);
    }

    @GetMapping("/succession-cases/{caseId}/evidences")
    List<EvidenceView> findEvidences(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID caseId) {
        return evidences.findAll(actor, caseId);
    }

    @PostMapping("/succession-cases/{caseId}/evidences/{evidenceId}/review")
    EvidenceView reviewEvidence(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID caseId,
            @PathVariable UUID evidenceId,
            @Valid @RequestBody ReviewEvidenceRequest request) {
        return evidences.review(actor, caseId, evidenceId, request);
    }

    @PostMapping("/succession-cases/{caseId}/confirmations")
    @ResponseStatus(HttpStatus.CREATED)
    ConfirmationProgressView confirm(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID caseId,
            @Valid @RequestBody SubmitConfirmationRequest request) {
        return confirmations.confirm(actor, caseId, request);
    }

    @GetMapping("/succession-cases/{caseId}/confirmations")
    ConfirmationProgressView confirmationProgress(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID caseId) {
        return confirmations.findProgress(actor, caseId);
    }

    @PostMapping("/succession-cases/{caseId}/jurisdiction-opinion")
    JurisdictionOpinionView evaluateJurisdiction(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID caseId) {
        return jurisdictions.evaluate(actor, caseId);
    }

    record FiscalOpinionRequest(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=2000) String justification) {}

    @PostMapping("/succession-cases/{caseId}/fiscal-opinion")
    JurisdictionOpinionView fiscalOpinion(@AuthenticationPrincipal AuthenticatedUser actor,@PathVariable UUID caseId,
            @Valid @RequestBody FiscalOpinionRequest request) {
        return jurisdictions.fiscalOpinion(actor,caseId,request.justification());
    }

    @PostMapping("/succession-cases/{caseId}/analyst-review")
    JurisdictionOpinionView reviewJurisdiction(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID caseId,
            @Valid @RequestBody SubmitAnalystReviewRequest request) {
        return jurisdictions.review(actor, caseId, request);
    }

    @PostMapping("/contestations")
    @ResponseStatus(HttpStatus.CREATED)
    ContestationView submitContestation(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody SubmitContestationRequest request) {
        return contestations.submit(actor, request);
    }

    @PostMapping("/contestations/{contestationId}/resolution")
    ContestationView resolveContestation(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID contestationId,
            @Valid @RequestBody ResolveContestationRequest request) {
        return contestations.resolve(actor, contestationId, request);
    }

    @PostMapping("/succession-cases/{caseId}/operations")
    @ResponseStatus(HttpStatus.CREATED)
    OperationView requestOperation(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID caseId,
            @Valid @RequestBody RequestOperationRequest request) {
        return operations.request(actor, caseId, request);
    }

    @GetMapping("/operations/{operationId}")
    OperationView findOperation(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID operationId) {
        return operations.find(actor, operationId);
    }

    @PostMapping("/operations/{operationId}/authorization")
    OperationView authorizeOperation(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID operationId) {
        return operations.authorize(actor, operationId);
    }

    @PostMapping("/operations/{operationId}/execution")
    OperationView executeOperation(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID operationId) {
        return operations.execute(actor, operationId);
    }
}
