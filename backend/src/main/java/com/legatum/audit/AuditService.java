package com.legatum.audit;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.legatum.auth.AuthenticatedUser;
import com.legatum.shared.ResourceNotFoundException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class AuditService {

    private static final String GENESIS_HASH = "0".repeat(64);

    private final AuditRepository repository;
    private final ObjectMapper objectMapper;

    AuditService(AuditRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public AuditEventView record(
            AuthenticatedUser actor,
            String action,
            String entityType,
            UUID entityId,
            UUID caseId,
            UUID eventId,
            UUID ruleId,
            Map<String, ?> previousState,
            Map<String, ?> newState) {
        repository.lockSession(actor.sessionId());
        var last = repository.findLast(actor.sessionId()).orElse(null);
        var sequence = last == null ? 1 : last.sequenceNumber() + 1;
        var previousHash = last == null ? GENESIS_HASH : last.currentHash();
        var previousJson = normalizedJson(previousState);
        var newJson = normalizedJson(newState);
        var createdAt = OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        var id = UUID.randomUUID();
        var currentHash = sha256(canonical(
                actor.sessionId(), sequence, actor.userId(), actor.role().name(), action,
                entityType, entityId, caseId, eventId, ruleId,
                previousJson, newJson, previousHash, createdAt));
        repository.insert(
                id, actor.sessionId(), sequence, actor.userId(), actor.role().name(),
                action, entityType, entityId, caseId, eventId, ruleId,
                previousJson, newJson, previousHash, currentHash, createdAt);
        return view(repository.findLast(actor.sessionId()).orElseThrow());
    }

    @Transactional(readOnly = true)
    public List<AuditEventView> findByCase(UUID caseId, UUID sessionId) {
        return repository.findByCase(caseId, sessionId).stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public AuditVerificationView verify(UUID sessionId) {
        var rows = repository.findBySession(sessionId);
        var invalid = new ArrayList<Long>();
        var expectedSequence = 1L;
        var expectedPreviousHash = GENESIS_HASH;
        for (var row : rows) {
            var calculated = sha256(canonical(
                    row.sessionId(), row.sequenceNumber(), row.actorId(), row.actorRole(),
                    row.action(), row.entityType(), row.entityId(), row.caseId(), row.eventId(),
                    row.ruleId(), row.previousState(), row.newState(), row.previousHash(), row.createdAt()));
            if (row.sequenceNumber() != expectedSequence
                    || !row.previousHash().equals(expectedPreviousHash)
                    || !row.currentHash().equals(calculated)) {
                invalid.add(row.sequenceNumber());
            }
            expectedSequence = row.sequenceNumber() + 1;
            expectedPreviousHash = row.currentHash();
        }
        return new AuditVerificationView(sessionId, invalid.isEmpty(), rows.size(), invalid);
    }

    @Transactional(readOnly = true)
    public AuditReportView report(UUID caseId, UUID sessionId) {
        var context = repository.findCaseReport(caseId, sessionId)
                .orElseThrow(ResourceNotFoundException::new);
        var rows = repository.findByCase(caseId, sessionId);
        var actions = rows.stream().collect(Collectors.groupingBy(
                AuditRepository.AuditRow::action,
                LinkedHashMap::new,
                Collectors.counting()));
        return new AuditReportView(
                caseId,
                context.eventId(),
                context.status(),
                context.ruleId(),
                context.ruleCode(),
                context.ruleVersion(),
                rows.size(),
                Map.copyOf(actions),
                rows.isEmpty() ? null : rows.getFirst().createdAt(),
                rows.isEmpty() ? null : rows.getLast().createdAt(),
                verify(sessionId).valid());
    }

    private String normalizedJson(Map<String, ?> state) {
        if (state == null || state.isEmpty()) {
            return null;
        }
        return repository.normalizeJson(json(state));
    }

    private String canonical(
            UUID sessionId,
            long sequence,
            UUID actorId,
            String actorRole,
            String action,
            String entityType,
            UUID entityId,
            UUID caseId,
            UUID eventId,
            UUID ruleId,
            String previousState,
            String newState,
            String previousHash,
            OffsetDateTime createdAt) {
        return String.join("|",
                value(sessionId),
                Long.toString(sequence),
                value(actorId),
                actorRole,
                action,
                entityType,
                value(entityId),
                value(caseId),
                value(eventId),
                value(ruleId),
                value(previousState),
                value(newState),
                previousHash,
                createdAt.toInstant().toString());
    }

    private String value(Object value) {
        return value == null ? "-" : value.toString();
    }

    private String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 indisponível", exception);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> state(String json) {
        if (json == null) {
            return null;
        }
        try {
            return objectMapper.readValue(json, Map.class);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Estado de auditoria inválido", exception);
        }
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Não foi possível serializar a auditoria", exception);
        }
    }

    private AuditEventView view(AuditRepository.AuditRow row) {
        return new AuditEventView(
                row.id(), row.sequenceNumber(), row.actorId(), row.actorRole(), row.action(),
                row.entityType(), row.entityId(), row.caseId(), row.eventId(), row.ruleId(),
                state(row.previousState()), state(row.newState()), row.previousHash(),
                row.currentHash(), row.createdAt());
    }
}
