package com.legatum.audit;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.legatum.auth.AuthenticatedUser;
@RestController
@RequestMapping("/api")
class AuditController {

    private final AuditQueryService audit;

    AuditController(AuditQueryService audit) {
        this.audit = audit;
    }

    @GetMapping("/succession-cases/{caseId}/audit")
    List<AuditEventView> findByCase(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID caseId) {
        return audit.findByCase(actor, caseId);
    }

    @GetMapping("/succession-cases/{caseId}/audit-report")
    AuditReportView report(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID caseId) {
        return audit.report(actor, caseId);
    }

    @GetMapping("/audit/verification")
    AuditVerificationView verify(@AuthenticationPrincipal AuthenticatedUser actor) {
        return audit.verify(actor);
    }
}
