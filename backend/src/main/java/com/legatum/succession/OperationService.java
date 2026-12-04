package com.legatum.succession;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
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

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class OperationService {

    private static final Logger SECURITY_LOG = LoggerFactory.getLogger("com.legatum.security.operation");

    private final OperationRepository operations;
    private final SuccessionRepository successionRepository;
    private final SuccessionService succession;
    private final AuthorizationPolicy authorization;
    private final AuditService audit;
    private final ObjectMapper objectMapper;

    OperationService(
            OperationRepository operations,
            SuccessionRepository successionRepository,
            SuccessionService succession,
            AuthorizationPolicy authorization,
            AuditService audit,
            ObjectMapper objectMapper) {
        this.operations = operations;
        this.successionRepository = successionRepository;
        this.succession = succession;
        this.authorization = authorization;
        this.audit = audit;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public OperationView request(
            AuthenticatedUser actor,
            UUID caseId,
            RequestOperationRequest request) {
        authorization.requireSessionAndRole(actor, actor.sessionId(), UserRole.BENEFICIARY);
        succession.findAccessibleCase(actor, caseId);
        var context = operations.lockContext(caseId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
        authorization.requireLinkedUser(actor, context.beneficiaryId());

        var repeated = operations.findByIdempotencyKey(actor.sessionId(), request.idempotencyKey());
        if (repeated.isPresent()) {
            var row = repeated.get();
            if (row.caseId().equals(caseId)
                    && row.requestedBy().equals(actor.userId())
                    && row.type() == request.type()) {
                return view(row);
            }
            throw new OperationConflictException("A chave de idempotência já foi utilizada");
        }
        if (operations.findByCase(caseId, actor.sessionId()).isPresent()) {
            throw new OperationConflictException("O processo já possui uma operação");
        }
        if (context.status() != SuccessionCaseStatus.ELIGIBLE) {
            throw new OperationConflictException("O processo não está elegível para operação");
        }

        revalidate(context, SuccessionCaseStatus.ELIGIBLE);
        var destination = validateDestination(request.type(), request.destination());
        var gross = context.allocatedAmount().setScale(2, RoundingMode.HALF_EVEN);
        var penaltyRate = request.type() == OperationType.REDEMPTION
                ? context.redemptionPenalty().setScale(4, RoundingMode.HALF_EVEN)
                : BigDecimal.ZERO.setScale(4);
        var penalty = OperationAmounts.penalty(gross,penaltyRate);
        var net = gross.subtract(penalty);
        var operationId = UUID.randomUUID();
        try {
            operations.insert(
                    operationId, actor.sessionId(), caseId, actor.userId(), request.type(),
                    gross, penaltyRate, penalty, net, destination == null ? null : json(destination),
                    request.idempotencyKey());
        } catch (DuplicateKeyException exception) {
            throw new OperationConflictException("O processo já possui uma operação");
        }
        successionRepository.updateCaseStatus(
                caseId, actor.sessionId(), SuccessionCaseStatus.AWAITING_AUTHORIZATION);
        audit.record(
                actor, "OPERATION_REQUESTED", "OPERATION", operationId,
                caseId, null, context.ruleId(),
                Map.of("caseStatus", SuccessionCaseStatus.ELIGIBLE.name()),
                Map.of(
                        "caseStatus", SuccessionCaseStatus.AWAITING_AUTHORIZATION.name(),
                        "operationStatus", OperationStatus.REQUESTED.name(),
                        "operationType", request.type().name(),
                        "ruleVersion", context.ruleVersion()));
        SECURITY_LOG.info("operation_requested operationId={} caseId={} actorId={} type={} ruleVersion={}",
                operationId, caseId, actor.userId(), request.type(), context.ruleVersion());
        return findRow(operationId, actor.sessionId());
    }

    @Transactional
    public OperationView authorize(AuthenticatedUser actor, UUID operationId) {
        authorization.requireSessionAndRole(actor, actor.sessionId(), UserRole.OPERATOR);
        var reference = operations.find(operationId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
        succession.findAccessibleCase(actor, reference.caseId());
        var context = operations.lockContext(reference.caseId(), actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
        requireAssignedOperator(actor, context.caseId());
        var operation = operations.lock(operationId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);

        if (operation.status() == OperationStatus.AUTHORIZED
                || operation.status() == OperationStatus.EXECUTED) {
            return view(operation);
        }
        if (operation.status() != OperationStatus.REQUESTED) {
            throw new OperationConflictException("A operação não pode ser autorizada neste estado");
        }
        revalidate(context, SuccessionCaseStatus.AWAITING_AUTHORIZATION);
        var now = OffsetDateTime.now(ZoneOffset.UTC);
        var snapshot = Map.of(
                "caseId", context.caseId().toString(),
                "caseVersion", context.caseVersion(),
                "ruleId", context.ruleId().toString(),
                "ruleCode", context.ruleCode(),
                "ruleVersion", context.ruleVersion(),
                "operationType", operation.type().name());
        if (operations.authorize(
                operationId, actor.userId(), json(snapshot),
                operation.type() == OperationType.PORTABILITY, now) != 1) {
            throw new OperationConflictException("A operação não pode ser autorizada neste estado");
        }
        successionRepository.updateCaseStatus(
                context.caseId(), actor.sessionId(), SuccessionCaseStatus.AUTHORIZED);
        audit.record(
                actor, "OPERATION_AUTHORIZED", "OPERATION", operationId,
                context.caseId(), null, context.ruleId(),
                Map.of(
                        "caseStatus", SuccessionCaseStatus.AWAITING_AUTHORIZATION.name(),
                        "operationStatus", OperationStatus.REQUESTED.name()),
                Map.of(
                        "caseStatus", SuccessionCaseStatus.AUTHORIZED.name(),
                        "operationStatus", OperationStatus.AUTHORIZED.name(),
                        "ruleVersion", context.ruleVersion()));
        SECURITY_LOG.info("operation_authorized operationId={} caseId={} actorId={} type={} ruleVersion={}",
                operationId, context.caseId(), actor.userId(), operation.type(), context.ruleVersion());
        return findRow(operationId, actor.sessionId());
    }

    @Transactional
    public OperationView execute(AuthenticatedUser actor, UUID operationId) {
        authorization.requireSessionAndRole(actor, actor.sessionId(), UserRole.OPERATOR);
        var reference = operations.find(operationId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
        succession.findAccessibleCase(actor, reference.caseId());
        var context = operations.lockContext(reference.caseId(), actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
        requireAssignedOperator(actor, context.caseId());
        var operation = operations.lock(operationId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);

        if (operation.status() == OperationStatus.EXECUTED) {
            return view(operation);
        }
        if (operation.status() != OperationStatus.AUTHORIZED) {
            throw new OperationConflictException("A operação não está autorizada");
        }
        revalidate(context, SuccessionCaseStatus.AUTHORIZED);
        authorization.requireDifferentFromRequester(actor, operation.requestedBy());
        var now = OffsetDateTime.now(ZoneOffset.UTC);
        var receipt = Map.of(
                "simulation", true,
                "operationId", operation.id().toString(),
                "caseId", operation.caseId().toString(),
                "type", operation.type().name(),
                "executedAt", now.toString());
        if (operations.execute(operationId, actor.userId(), json(receipt), now) != 1) {
            throw new OperationConflictException("A operação não está autorizada");
        }
        successionRepository.updateCaseStatus(
                context.caseId(), actor.sessionId(), SuccessionCaseStatus.COMPLETED);
        audit.record(
                actor, "OPERATION_EXECUTED", "OPERATION", operationId,
                context.caseId(), null, context.ruleId(),
                Map.of(
                        "caseStatus", SuccessionCaseStatus.AUTHORIZED.name(),
                        "operationStatus", OperationStatus.AUTHORIZED.name()),
                Map.of(
                        "caseStatus", SuccessionCaseStatus.COMPLETED.name(),
                        "operationStatus", OperationStatus.EXECUTED.name(),
                        "ruleVersion", context.ruleVersion()));
        SECURITY_LOG.info("operation_executed operationId={} caseId={} actorId={} type={} ruleVersion={}",
                operationId, context.caseId(), actor.userId(), operation.type(), context.ruleVersion());
        return findRow(operationId, actor.sessionId());
    }

    @Transactional(readOnly = true)
    public OperationView find(AuthenticatedUser actor, UUID operationId) {
        var operation = operations.find(operationId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
        succession.findAccessibleCase(actor, operation.caseId());
        return view(operation);
    }

    private void revalidate(
            OperationRepository.OperationContext context,
            SuccessionCaseStatus expectedStatus) {
        var now = OffsetDateTime.now(ZoneOffset.UTC);
        var eligible = context.status() == expectedStatus
                && OperationEligibility.satisfied(context.approvedDocuments() == context.requiredDocuments(),
                        context.confirmations(),context.requiredConfirmations(),!now.isBefore(context.contestDeadline()),
                        context.openContestations()>0,context.requiresAnalystReview(),context.approvedReviews()>0,context.requiresFiscal(),context.fiscalApproved());
        if (!eligible) {
            throw new OperationConflictException("As condições da operação não são mais válidas");
        }
    }

    private void requireAssignedOperator(AuthenticatedUser actor, UUID caseId) {
        if (!operations.isAssignedOperator(caseId, actor.sessionId(), actor.userId())) {
            throw new AccessDeniedException("Acesso negado");
        }
    }

    private Map<String, String> validateDestination(
            OperationType type,
            Map<String, String> supplied) {
        if (type == OperationType.REDEMPTION) {
            if (supplied != null && !supplied.isEmpty()) {
                throw new OperationConflictException("Resgate não aceita destino de portabilidade");
            }
            return null;
        }
        if (supplied == null || supplied.isEmpty()) {
            throw new OperationConflictException("Portabilidade exige um destino");
        }
        var sanitized = new LinkedHashMap<String, String>();
        supplied.forEach((key, value) -> {
            if (key == null || key.isBlank() || value == null || value.isBlank()) {
                throw new OperationConflictException("O destino da portabilidade é inválido");
            }
            sanitized.put(key.trim(), value.trim());
        });
        return Map.copyOf(sanitized);
    }

    private OperationView findRow(UUID operationId, UUID sessionId) {
        return view(operations.find(operationId, sessionId)
                .orElseThrow(ResourceNotFoundException::new));
    }

    private OperationView view(OperationRepository.OperationRow row) {
        return new OperationView(
                row.id(), row.caseId(), row.requestedBy(), row.authorizedBy(), row.executedBy(),
                row.type(), row.status(), row.grossAmount(), row.penaltyRate(),
                row.penaltyAmount(), row.netAmount(), destination(row.destinationJson()),
                row.idempotencyKey(), row.createdAt(), row.authorizedAt(), row.executedAt());
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> destination(String value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.readValue(value, Map.class);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Destino persistido inválido", exception);
        }
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Não foi possível preservar a operação", exception);
        }
    }
}
