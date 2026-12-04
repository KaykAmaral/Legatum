package com.legatum.succession;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.legatum.auth.AuthenticatedUser;
import com.legatum.auth.AuthorizationPolicy;
import com.legatum.auth.UserRole;
import com.legatum.audit.AuditService;
import com.legatum.shared.ResourceNotFoundException;

@Service
public class EvidenceService {

    private static final Logger SECURITY_LOG = LoggerFactory.getLogger("com.legatum.security.evidence");

    private final SuccessionRepository repository;
    private final SuccessionService succession;
    private final AuthorizationPolicy authorization;
    private final AuditService audit;

    EvidenceService(
            SuccessionRepository repository,
            SuccessionService succession,
            AuthorizationPolicy authorization,
            AuditService audit) {
        this.repository = repository;
        this.succession = succession;
        this.authorization = authorization;
        this.audit = audit;
    }

    @Transactional
    public EvidenceView submit(AuthenticatedUser actor, UUID caseId, SubmitEvidenceRequest request) {
        authorization.requireSessionAndRole(actor, actor.sessionId(), UserRole.BENEFICIARY);
        succession.findAccessibleCase(actor, caseId);
        var before = repository.findAuditContext(caseId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
        if (!repository.requiredEvidence(caseId,actor.sessionId()).contains(request.type()))
            throw new EvidenceConflictException("Tipo documental não exigido neste processo");
        if (repository.hasActiveEvidence(caseId, actor.sessionId(), request.type())) {
            throw duplicate(request.type());
        }

        var evidenceId = UUID.randomUUID();
        try {
            repository.insertEvidence(
                    evidenceId,
                    actor.sessionId(),
                    caseId,
                    actor.userId(),
                    request.type(),
                    request.content(),
                    sha256(request.content()));
        } catch (DuplicateKeyException exception) {
            throw duplicate(request.type());
        }
        moveToReviewWhenComplete(caseId, actor.sessionId());
        var after = repository.findAuditContext(caseId, actor.sessionId()).orElseThrow();
        audit.record(
                actor, "EVIDENCE_SUBMITTED", "EVIDENCE", evidenceId,
                caseId, before.eventId(), before.ruleId(),
                Map.of("caseStatus", before.status().name()),
                Map.of(
                        "caseStatus", after.status().name(),
                        "evidenceStatus", "PENDING",
                        "evidenceType", request.type().name()));
        SECURITY_LOG.info("evidence_submitted evidenceId={} caseId={} actorId={} type={}",
                evidenceId, caseId, actor.userId(), request.type());
        return repository.findEvidence(evidenceId, caseId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
    }

    @Transactional(readOnly = true)
    public List<EvidenceView> findAll(AuthenticatedUser actor, UUID caseId) {
        authorization.requireSessionAndRole(
                actor,
                actor.sessionId(),
                UserRole.BENEFICIARY,
                UserRole.ANALYST);
        succession.findAccessibleCase(actor, caseId);
        return repository.findEvidences(caseId, actor.sessionId());
    }

    @Transactional
    public EvidenceView review(
            AuthenticatedUser actor,
            UUID caseId,
            UUID evidenceId,
            ReviewEvidenceRequest request) {
        authorization.requireSessionAndRole(actor, actor.sessionId(), UserRole.ANALYST);
        succession.findAccessibleCase(actor, caseId);
        var evidence = repository.findEvidence(evidenceId, caseId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
        var before = repository.findAuditContext(caseId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
        if (!"PENDING".equals(evidence.authenticityStatus())) {
            throw new EvidenceConflictException("A evidência já foi revisada");
        }
        var reason = normalizeReason(request);
        var updated = repository.reviewEvidence(
                evidenceId,
                actor.userId(),
                request.decision(),
                reason,
                OffsetDateTime.now(ZoneOffset.UTC));
        if (updated == 0) {
            throw new EvidenceConflictException("A evidência já foi revisada");
        }
        moveToConfirmationsWhenApproved(caseId, actor.sessionId());
        var after = repository.findAuditContext(caseId, actor.sessionId()).orElseThrow();
        audit.record(
                actor, "EVIDENCE_REVIEWED", "EVIDENCE", evidenceId,
                caseId, before.eventId(), before.ruleId(),
                Map.of(
                        "caseStatus", before.status().name(),
                        "evidenceStatus", "PENDING",
                        "evidenceType", evidence.type().name()),
                Map.of(
                        "caseStatus", after.status().name(),
                        "evidenceStatus", request.decision().name(),
                        "evidenceType", evidence.type().name()));
        SECURITY_LOG.info("evidence_reviewed evidenceId={} caseId={} actorId={} type={} decision={}",
                evidenceId, caseId, actor.userId(), evidence.type(), request.decision());
        return repository.findEvidence(evidenceId, caseId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
    }

    private String normalizeReason(ReviewEvidenceRequest request) {
        var reason = request.reason() == null ? null : request.reason().trim();
        if (request.decision() == EvidenceDecision.REJECTED && (reason == null || reason.isEmpty())) {
            throw new EvidenceConflictException("A rejeição exige uma justificativa");
        }
        return reason == null || reason.isEmpty() ? null : reason;
    }

    private void moveToReviewWhenComplete(UUID caseId, UUID sessionId) {
        if (repository.countDistinctActiveTypes(caseId, sessionId) == repository.requiredEvidence(caseId,sessionId).size()) {
            transition(caseId, sessionId,
                    SuccessionCaseStatus.AWAITING_DOCUMENTS,
                    SuccessionCaseStatus.DOCUMENT_REVIEW);
        }
    }

    private void moveToConfirmationsWhenApproved(UUID caseId, UUID sessionId) {
        if (repository.countDistinctApprovedTypes(caseId, sessionId) == repository.requiredEvidence(caseId,sessionId).size()) {
            transition(caseId, sessionId,
                    SuccessionCaseStatus.DOCUMENT_REVIEW,
                    SuccessionCaseStatus.AWAITING_CONFIRMATIONS);
        }
    }

    private void transition(UUID caseId, UUID sessionId,
            SuccessionCaseStatus expected, SuccessionCaseStatus target) {
        var current = repository.findCaseStatus(caseId, sessionId)
                .orElseThrow(ResourceNotFoundException::new);
        if (current == expected && current.canTransitionTo(target)) {
            repository.updateCaseStatus(caseId, sessionId, target);
        }
    }

    private String sha256(String content) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256")
                            .digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 indisponível", exception);
        }
    }

    private EvidenceConflictException duplicate(EvidenceType type) {
        return new EvidenceConflictException("Já existe uma evidência ativa do tipo " + type);
    }
}
