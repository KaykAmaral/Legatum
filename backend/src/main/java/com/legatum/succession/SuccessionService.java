package com.legatum.succession;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.legatum.auth.AuthenticatedUser;
import com.legatum.auth.AuthorizationPolicy;
import com.legatum.auth.UserRole;
import com.legatum.audit.AuditService;
import com.legatum.notification.NotificationRepository;
import com.legatum.portfolio.PortfolioCommandService;
import com.legatum.portfolio.PortfolioSnapshot;
import com.legatum.shared.ResourceNotFoundException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class SuccessionService {

    private final SuccessionRepository repository;
    private final NotificationRepository notifications;
    private final ConfirmationRepository confirmations;
    private final JurisdictionRepository jurisdictions;
    private final ContestationRepository contestations;
    private final OperationRepository operations;
    private final PortfolioCommandService portfolios;
    private final AuthorizationPolicy authorization;
    private final ObjectMapper objectMapper;
    private final AuditService audit;

    SuccessionService(
            SuccessionRepository repository,
            NotificationRepository notifications,
            ConfirmationRepository confirmations,
            JurisdictionRepository jurisdictions,
            ContestationRepository contestations,
            OperationRepository operations,
            PortfolioCommandService portfolios,
            AuthorizationPolicy authorization,
            ObjectMapper objectMapper,
            AuditService audit) {
        this.repository = repository;
        this.notifications = notifications;
        this.confirmations = confirmations;
        this.jurisdictions = jurisdictions;
        this.contestations = contestations;
        this.operations = operations;
        this.portfolios = portfolios;
        this.authorization = authorization;
        this.objectMapper = objectMapper;
        this.audit = audit;
    }

    @Transactional
    public SuccessionEventView report(
            AuthenticatedUser actor,
            ReportSuccessionEventRequest request) {
        authorization.requireSessionAndRole(actor, actor.sessionId(), UserRole.BENEFICIARY);

        var now = OffsetDateTime.now(ZoneOffset.UTC);
        if (request.occurredAt().isAfter(now)) {
            throw new SuccessionConflictException("O evento não pode ocorrer no futuro");
        }

        var snapshot = portfolios.freezeForSuccession(actor.sessionId(), request.portfolioId());
        var plan = snapshot.instructions();
        if (plan == null || plan.distribution().isEmpty()) {
            throw new SuccessionConflictException("A carteira não possui distribuição ativa");
        }
        var reporterIsBeneficiary = plan.distribution().stream()
                .anyMatch(allocation -> allocation.beneficiaryId().equals(actor.userId()));
        if (!reporterIsBeneficiary) {
            throw new org.springframework.security.access.AccessDeniedException("Acesso negado");
        }

        var rule = repository.findApplicableRule(snapshot.jurisdictionCode(), request.occurredAt())
                .orElseThrow(() -> new SuccessionConflictException(
                        "Não existe regra jurisdicional vigente para o evento"));
        var eventId = UUID.randomUUID();
        var deadline = now.plusHours(rule.contestPeriodHours());
        repository.insertEvent(
                eventId,
                actor.sessionId(),
                snapshot.portfolioId(),
                plan.id(),
                rule.id(),
                actor.userId(),
                request.occurredAt(),
                deadline,
                snapshot.totalValue(),
                json(snapshot),
                snapshot.currency());

        var cases = createCases(actor.sessionId(), eventId, rule.id(), snapshot);
        audit.record(
                actor, "SUCCESSION_EVENT_REPORTED", "SUCCESSION_EVENT", eventId,
                null, eventId, rule.id(), null,
                Map.of(
                        "eventStatus", "REPORTED",
                        "caseCount", cases.size(),
                        "ruleVersion", rule.version()));
        cases.forEach(item -> audit.record(
                actor, "SUCCESSION_CASE_CREATED", "SUCCESSION_CASE", item.id(),
                item.id(), eventId, rule.id(), null,
                Map.of(
                        "caseStatus", item.status(),
                        "ruleVersion", rule.version())));
        return new SuccessionEventView(
                eventId,
                snapshot.portfolioId(),
                plan.id(),
                rule.id(),
                rule.version(),
                request.occurredAt(),
                now,
                deadline,
                snapshot.totalValue(),
                snapshot.currency(),
                "REPORTED",
                cases);
    }

    @Transactional(readOnly = true)
    public List<SuccessionCaseView> findAccessibleCases(AuthenticatedUser actor) {
        authorization.requireSessionAndRole(
                actor,
                actor.sessionId(),
                UserRole.BENEFICIARY,
                UserRole.ANALYST,
                UserRole.OPERATOR);
        return switch (actor.role()) {
            case BENEFICIARY -> repository.findCasesForBeneficiary(actor.sessionId(), actor.userId());
            case ANALYST, OPERATOR -> repository.findAssignedCases(actor.sessionId(), actor.userId());
            default -> List.of();
        };
    }

    @Transactional(readOnly = true)
    public SuccessionCaseView findAccessibleCase(AuthenticatedUser actor, UUID caseId) {
        return findAccessibleCases(actor).stream()
                .filter(item -> item.id().equals(caseId))
                .findFirst()
                .orElseThrow(ResourceNotFoundException::new);
    }

    @Transactional
    public void assignProfessional(
            AuthenticatedUser actor,
            UUID caseId,
            CaseAssignmentRequest request) {
        authorization.requireSessionAndRole(actor, actor.sessionId(), UserRole.ANALYST);
        if (!repository.caseExists(caseId, actor.sessionId())) {
            throw new ResourceNotFoundException();
        }
        if (!repository.isAssignableProfessional(request.userId(), actor.sessionId())) {
            throw new SuccessionConflictException("Profissional inválido para esta sessão");
        }
        repository.assign(caseId, actor.sessionId(), request.userId());
        var context = repository.findAuditContext(caseId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
        audit.record(
                actor, "PROFESSIONAL_ASSIGNED", "CASE_ASSIGNMENT", request.userId(),
                caseId, context.eventId(), context.ruleId(), null,
                Map.of(
                        "caseStatus", context.status().name(),
                        "assignedUserId", request.userId().toString()));
    }

    @Transactional(readOnly = true)
    public List<CaseTimelineEntry> timeline(AuthenticatedUser actor, UUID caseId) {
        findAccessibleCase(actor, caseId);
        var source = repository.findEventForCase(caseId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
        var entries = new ArrayList<CaseTimelineEntry>();
        entries.add(new CaseTimelineEntry(
                "EVENT_REPORTED",
                "Evento sucessório comunicado",
                "O evento foi registrado e a fotografia patrimonial foi preservada.",
                source.reportedAt()));
        entries.add(new CaseTimelineEntry(
                "CASE_CREATED",
                "Processo individual criado",
                "O processo foi criado para a parcela do beneficiário.",
                source.caseCreatedAt()));
        repository.findNotificationTimes(caseId, actor.sessionId()).forEach(time -> entries.add(
                new CaseTimelineEntry(
                        "NOTIFICATION_SENT",
                        "Beneficiário notificado",
                        "Uma notificação interna foi disponibilizada ao beneficiário.",
                        time)));
        repository.findEvidenceTimeline(caseId, actor.sessionId()).forEach(evidence -> {
            entries.add(new CaseTimelineEntry(
                    "EVIDENCE_SUBMITTED",
                    "Evidência documental enviada",
                    "Tipo documental: " + evidence.type() + ". O conteúdo não é exposto na linha do tempo.",
                    evidence.submittedAt()));
            if (evidence.reviewedAt() != null) {
                entries.add(new CaseTimelineEntry(
                        "EVIDENCE_REVIEWED",
                        "Evidência documental revisada",
                        "Resultado de autenticidade: " + evidence.status() + ".",
                        evidence.reviewedAt()));
            }
        });
        confirmations.findTimes(caseId, actor.sessionId()).forEach(time -> entries.add(
                new CaseTimelineEntry(
                        "INDEPENDENT_CONFIRMATION_REGISTERED",
                        "Confirmação independente registrada",
                        "Uma pessoa autorizada confirmou o conjunto documental.",
                        time)));
        jurisdictions.findReviewTimeline(caseId, actor.sessionId()).forEach(review -> entries.add(
                new CaseTimelineEntry(
                        "ANALYST_REVIEW_REGISTERED",
                        "Revisão humana registrada",
                        "Resultado da revisão: " + review.decision() + ".",
                        review.createdAt())));
        contestations.findTimeline(caseId, source.eventId(), actor.sessionId()).forEach(contestation -> {
            entries.add(new CaseTimelineEntry(
                    "CONTESTATION_SUBMITTED",
                    "Contestação registrada",
                    "Uma contestação relacionada ao processo foi registrada.",
                    contestation.createdAt()));
            if (contestation.resolvedAt() != null) {
                entries.add(new CaseTimelineEntry(
                        "CONTESTATION_RESOLVED",
                        "Contestação resolvida",
                        "Resultado: " + contestation.status() + ".",
                        contestation.resolvedAt()));
            }
        });
        operations.findTimeline(caseId, actor.sessionId()).forEach(operation -> {
            entries.add(new CaseTimelineEntry(
                    "OPERATION_REQUESTED",
                    "Operação solicitada",
                    "Tipo da operação: " + operation.type() + ".",
                    operation.requestedAt()));
            if (operation.authorizedAt() != null) {
                entries.add(new CaseTimelineEntry(
                        "OPERATION_AUTHORIZED",
                        "Operação autorizada",
                        "As condições foram verificadas para a operação.",
                        operation.authorizedAt()));
            }
            if (operation.executedAt() != null) {
                entries.add(new CaseTimelineEntry(
                        "OPERATION_EXECUTED",
                        "Operação simulada executada",
                        "A execução simulada foi concluída uma única vez.",
                        operation.executedAt()));
            }
        });
        entries.add(new CaseTimelineEntry(
                "CURRENT_STATUS",
                "Estado atual: " + source.status(),
                "Última atualização conhecida do processo.",
                source.caseUpdatedAt()));
        return entries.stream()
                .sorted(Comparator.comparing(CaseTimelineEntry::occurredAt))
                .toList();
    }

    private List<SuccessionCaseView> createCases(
            UUID sessionId,
            UUID eventId,
            UUID ruleId,
            PortfolioSnapshot snapshot) {
        var plan = snapshot.instructions();
        var allocations = plan.distribution();
        var cases = new ArrayList<SuccessionCaseView>();
        var allocated = BigDecimal.ZERO.setScale(2);

        for (var index = 0; index < allocations.size(); index++) {
            var allocation = allocations.get(index);
            var amount = index == allocations.size() - 1
                    ? snapshot.totalValue().subtract(allocated)
                    : snapshot.totalValue()
                            .multiply(allocation.percentage())
                            .divide(new BigDecimal("100"), 2, RoundingMode.HALF_EVEN);
            allocated = allocated.add(amount);

            var caseId = UUID.randomUUID();
            repository.insertCase(
                    caseId,
                    sessionId,
                    eventId,
                    plan.id(),
                    allocation.id(),
                    ruleId,
                    amount,
                    json(allocation));
            notifications.insert(UUID.randomUUID(), sessionId, allocation.beneficiaryId(), caseId);
            var currentTime = OffsetDateTime.now(ZoneOffset.UTC);
            cases.add(new SuccessionCaseView(
                    caseId,
                    eventId,
                    allocation.beneficiaryId(),
                    allocation.beneficiaryName(),
                    allocation.percentage(),
                    amount,
                    "AWAITING_DOCUMENTS",
                    0,
                    currentTime,
                    currentTime));
        }
        return List.copyOf(cases);
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Não foi possível preservar a fotografia", exception);
        }
    }
}
