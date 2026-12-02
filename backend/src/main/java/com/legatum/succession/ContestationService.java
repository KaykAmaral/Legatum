package com.legatum.succession;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.legatum.auth.AuthenticatedUser;
import com.legatum.auth.AuthorizationPolicy;
import com.legatum.auth.UserRole;
import com.legatum.audit.AuditService;
import com.legatum.shared.ResourceNotFoundException;

@Service
public class ContestationService {

    private static final Logger SECURITY_LOG = LoggerFactory.getLogger("com.legatum.security.contestation");

    private final ContestationRepository repository;
    private final AuthorizationPolicy authorization;
    private final AuditService audit;

    ContestationService(
            ContestationRepository repository,
            AuthorizationPolicy authorization,
            AuditService audit) {
        this.repository = repository;
        this.authorization = authorization;
        this.audit = audit;
    }

    @Transactional
    public ContestationView submit(AuthenticatedUser actor, SubmitContestationRequest request) {
        authorization.requireSessionAndRole(actor, actor.sessionId(), UserRole.BENEFICIARY);
        requireExactlyOneTarget(request.caseId(), request.eventId());
        var affected = lockAffected(request.caseId(), request.eventId(), actor.sessionId());
        if (affected.isEmpty()) {
            throw new ResourceNotFoundException();
        }
        if (affected.stream().noneMatch(item -> item.beneficiaryId().equals(actor.userId()))) {
            throw new ResourceNotFoundException();
        }
        var now = OffsetDateTime.now(ZoneOffset.UTC);
        if (affected.stream().anyMatch(item -> now.isAfter(item.contestDeadline()))) {
            throw new ContestationConflictException("O prazo de contestação foi encerrado");
        }

        var id = UUID.randomUUID();
        try {
            repository.insert(
                    id, actor.sessionId(), request.caseId(), request.eventId(),
                    actor.userId(), request.reason().trim());
        } catch (DuplicateKeyException exception) {
            throw new ContestationConflictException("Já existe contestação aberta deste usuário para o alvo");
        }
        affected.forEach(item -> {
            if (item.status() == SuccessionCaseStatus.CONTESTATION_PERIOD
                    && item.status().canTransitionTo(SuccessionCaseStatus.UNDER_CONTESTATION)) {
                repository.updateCaseStatus(
                        item.caseId(), actor.sessionId(), SuccessionCaseStatus.UNDER_CONTESTATION);
            }
            repository.blockOperation(item.caseId(), actor.sessionId());
            var targetStatus = item.status() == SuccessionCaseStatus.CONTESTATION_PERIOD
                    ? SuccessionCaseStatus.UNDER_CONTESTATION
                    : item.status();
            audit.record(
                    actor, "CONTESTATION_SUBMITTED", "CONTESTATION", id,
                    item.caseId(), item.eventId(), item.ruleId(),
                    Map.of("caseStatus", item.status().name()),
                    Map.of(
                            "caseStatus", targetStatus.name(),
                            "contestationStatus", "OPEN",
                            "targetType", request.caseId() == null ? "EVENT" : "CASE"));
        });
        SECURITY_LOG.info("contestation_submitted contestationId={} actorId={} targetType={} targetId={}",
                id, actor.userId(), request.caseId() == null ? "EVENT" : "CASE",
                request.caseId() == null ? request.eventId() : request.caseId());
        return repository.find(id, actor.sessionId()).orElseThrow(ResourceNotFoundException::new);
    }

    @Transactional
    public ContestationView resolve(
            AuthenticatedUser actor,
            UUID contestationId,
            ResolveContestationRequest request) {
        authorization.requireSessionAndRole(actor, actor.sessionId(), UserRole.ANALYST);
        var contestation = repository.lockContestation(contestationId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
        if (!List.of("OPEN", "UNDER_REVIEW").contains(contestation.status())) {
            throw new ContestationConflictException("A contestação já foi resolvida");
        }
        var affected = lockAffected(contestation.caseId(), contestation.eventId(), actor.sessionId());
        if (!repository.analystAssignedToAny(
                actor.userId(), actor.sessionId(), affected.stream().map(
                        ContestationRepository.AffectedCase::caseId).toList())) {
            throw new AccessDeniedException("Acesso negado");
        }
        var now = OffsetDateTime.now(ZoneOffset.UTC);
        if (affected.stream().anyMatch(item -> now.isBefore(item.contestDeadline()))) {
            throw new ContestationConflictException("A resolução exige o encerramento do prazo");
        }
        if (repository.resolve(
                contestationId, actor.userId(), request.decision(),
                request.resolution().trim(), now) == 0) {
            throw new ContestationConflictException("A contestação já foi resolvida");
        }

        affected.forEach(item -> {
            var target = applyResolution(
                    actor.sessionId(), contestationId, contestation.eventId(), item, request.decision());
            audit.record(
                    actor, "CONTESTATION_RESOLVED", "CONTESTATION", contestationId,
                    item.caseId(), item.eventId(), item.ruleId(),
                    Map.of(
                            "caseStatus", item.status().name(),
                            "contestationStatus", contestation.status()),
                    Map.of(
                            "caseStatus", target.name(),
                            "contestationStatus", request.decision().name()));
        });
        SECURITY_LOG.info("contestation_resolved contestationId={} actorId={} decision={}",
                contestationId, actor.userId(), request.decision());
        return repository.find(contestationId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
    }

    private SuccessionCaseStatus applyResolution(
            UUID sessionId,
            UUID contestationId,
            UUID targetEventId,
            ContestationRepository.AffectedCase item,
            ContestationDecision decision) {
        if (decision == ContestationDecision.ACCEPTED) {
            if (item.status().canTransitionTo(SuccessionCaseStatus.REJECTED)) {
                repository.updateCaseStatus(item.caseId(), sessionId, SuccessionCaseStatus.REJECTED);
            }
            repository.blockOperation(item.caseId(), sessionId);
            return SuccessionCaseStatus.REJECTED;
        }
        if (item.status() == SuccessionCaseStatus.UNDER_CONTESTATION
                && !repository.hasOtherOpen(
                        item.caseId(), targetEventId == null ? item.eventId() : targetEventId,
                        contestationId, sessionId)
                && item.status().canTransitionTo(SuccessionCaseStatus.CONTESTATION_PERIOD)) {
            repository.updateCaseStatus(
                    item.caseId(), sessionId, SuccessionCaseStatus.CONTESTATION_PERIOD);
            return SuccessionCaseStatus.CONTESTATION_PERIOD;
        }
        return item.status();
    }

    private List<ContestationRepository.AffectedCase> lockAffected(
            UUID caseId, UUID eventId, UUID sessionId) {
        return caseId != null
                ? repository.lockByCase(caseId, sessionId)
                : repository.lockByEvent(eventId, sessionId);
    }

    private void requireExactlyOneTarget(UUID caseId, UUID eventId) {
        if ((caseId == null) == (eventId == null)) {
            throw new ContestationConflictException("Informe exclusivamente caseId ou eventId");
        }
    }
}
