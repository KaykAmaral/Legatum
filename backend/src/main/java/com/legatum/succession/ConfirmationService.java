package com.legatum.succession;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.legatum.auth.AuthenticatedUser;
import com.legatum.auth.AuthorizationPolicy;
import com.legatum.auth.UserRole;
import com.legatum.audit.AuditService;
import com.legatum.shared.ResourceNotFoundException;

@Service
public class ConfirmationService {

    private static final Logger SECURITY_LOG = LoggerFactory.getLogger("com.legatum.security.confirmation");

    private final ConfirmationRepository confirmations;
    private final SuccessionRepository succession;
    private final AuthorizationPolicy authorization;
    private final AuditService audit;

    ConfirmationService(
            ConfirmationRepository confirmations,
            SuccessionRepository succession,
            AuthorizationPolicy authorization,
            AuditService audit) {
        this.confirmations = confirmations;
        this.succession = succession;
        this.authorization = authorization;
        this.audit = audit;
    }

    @Transactional
    public ConfirmationProgressView confirm(
            AuthenticatedUser actor,
            UUID caseId,
            SubmitConfirmationRequest request) {
        authorization.requireSessionAndRole(actor, actor.sessionId(), UserRole.CONFIRMER);
        var context = confirmations.lockContext(caseId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
        requireIndependent(actor, context);
        if (context.status() != SuccessionCaseStatus.AWAITING_CONFIRMATIONS) {
            throw new ConfirmationConflictException("O processo não está aguardando confirmações");
        }

        var evidenceSetHash = currentEvidenceSetHash(caseId, actor.sessionId());
        var confirmationId = UUID.randomUUID();
        var inserted = confirmations.insert(
                confirmationId,
                actor.sessionId(),
                caseId,
                actor.userId(),
                evidenceSetHash,
                request.statement().trim());
        if (inserted == 0) {
            throw new ConfirmationConflictException("Esta pessoa já confirmou o conjunto documental");
        }

        var received = confirmations.countDistinct(caseId, actor.sessionId(), evidenceSetHash);
        if (received >= context.requiredConfirmations()
                && context.status().canTransitionTo(SuccessionCaseStatus.CONTESTATION_PERIOD)) {
            succession.updateCaseStatus(caseId, actor.sessionId(), SuccessionCaseStatus.CONTESTATION_PERIOD);
        }
        var after = succession.findAuditContext(caseId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
        audit.record(
                actor, "CONFIRMATION_REGISTERED", "CONFIRMATION", confirmationId,
                caseId, after.eventId(), context.ruleId(),
                Map.of(
                        "caseStatus", context.status().name(),
                        "receivedConfirmations", received - 1),
                Map.of(
                        "caseStatus", after.status().name(),
                        "receivedConfirmations", received,
                        "requiredConfirmations", context.requiredConfirmations()));
        SECURITY_LOG.info("confirmation_registered confirmationId={} caseId={} actorId={}",
                confirmationId, caseId, actor.userId());
        return progress(actor, context, evidenceSetHash);
    }

    @Transactional(readOnly = true)
    public ConfirmationProgressView findProgress(AuthenticatedUser actor, UUID caseId) {
        authorization.requireSessionAndRole(
                actor,
                actor.sessionId(),
                UserRole.BENEFICIARY,
                UserRole.CONFIRMER,
                UserRole.ANALYST);
        var context = confirmations.findContext(caseId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
        requireProgressAccess(actor, context);
        return progress(actor, context, currentEvidenceSetHash(caseId, actor.sessionId()));
    }

    private ConfirmationProgressView progress(
            AuthenticatedUser actor,
            ConfirmationRepository.ConfirmationContext context,
            String evidenceSetHash) {
        var rows = confirmations.findAll(context.caseId(), actor.sessionId(), evidenceSetHash);
        var currentStatus = succession.findCaseStatus(context.caseId(), actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
        return new ConfirmationProgressView(
                context.caseId(),
                evidenceSetHash,
                rows.size(),
                context.requiredConfirmations(),
                confirmations.hasConfirmation(
                        context.caseId(), actor.sessionId(), actor.userId(), evidenceSetHash),
                currentStatus.name(),
                rows);
    }

    private void requireIndependent(
            AuthenticatedUser actor,
            ConfirmationRepository.ConfirmationContext context) {
        authorization.requireDifferentFromRequester(actor, context.reportedBy());
        authorization.requireDifferentFromRequester(actor, context.beneficiaryId());
    }

    private void requireProgressAccess(
            AuthenticatedUser actor,
            ConfirmationRepository.ConfirmationContext context) {
        switch (actor.role()) {
            case BENEFICIARY -> authorization.requireLinkedUser(actor, context.beneficiaryId());
            case ANALYST -> {
                if (!succession.isAssigned(context.caseId(), actor.sessionId(), actor.userId())) {
                    throw new AccessDeniedException("Acesso negado");
                }
            }
            case CONFIRMER -> requireIndependent(actor, context);
            default -> throw new AccessDeniedException("Acesso negado");
        }
    }

    private String currentEvidenceSetHash(UUID caseId, UUID sessionId) {
        var rows = confirmations.findApprovedEvidenceHashes(caseId, sessionId);
        var types = rows.stream().map(row -> EvidenceType.valueOf(row.type())).toList();
        var required = succession.requiredEvidence(caseId,sessionId);
        if (rows.size() != required.size() || !types.containsAll(required)) {
            throw new ConfirmationConflictException("O conjunto documental aprovado está incompleto");
        }
        var canonical = new StringBuilder();
        rows.forEach(row -> canonical.append(row.type()).append(':').append(row.hash()).append('\n'));
        return sha256(canonical.toString());
    }

    private String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 indisponível", exception);
        }
    }
}
