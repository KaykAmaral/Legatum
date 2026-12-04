package com.legatum.succession;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.legatum.auth.AuthenticatedUser;
import com.legatum.auth.AuthorizationPolicy;
import com.legatum.auth.UserRole;
import com.legatum.audit.AuditService;
import com.legatum.shared.ResourceNotFoundException;

@Service
public class JurisdictionService {

    private static final Logger SECURITY_LOG = LoggerFactory.getLogger("com.legatum.security.jurisdiction");

    private final JurisdictionRepository rules;
    private final SuccessionRepository successionRepository;
    private final SuccessionService succession;
    private final AuthorizationPolicy authorization;
    private final AuditService audit;

    JurisdictionService(
            JurisdictionRepository rules,
            SuccessionRepository successionRepository,
            SuccessionService succession,
            AuthorizationPolicy authorization,
            AuditService audit) {
        this.rules = rules;
        this.successionRepository = successionRepository;
        this.succession = succession;
        this.authorization = authorization;
        this.audit = audit;
    }

    @Transactional
    public JurisdictionOpinionView evaluate(AuthenticatedUser actor, UUID caseId) {
        authorization.requireSessionAndRole(
                actor, actor.sessionId(), UserRole.BENEFICIARY, UserRole.ANALYST);
        succession.findAccessibleCase(actor, caseId);
        var context = rules.lockContext(caseId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
        advanceWhenPossible(context, actor.sessionId());
        var current = rules.findContext(caseId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
        var opinion = opinion(current, actor.sessionId());
        var auditContext = successionRepository.findAuditContext(caseId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
        audit.record(
                actor, "JURISDICTION_EVALUATED", "SUCCESSION_CASE", caseId,
                caseId, auditContext.eventId(), current.ruleId(),
                Map.of(
                        "caseStatus", context.status().name(),
                        "ruleVersion", context.ruleVersion()),
                Map.of(
                        "caseStatus", current.status().name(),
                        "opinionResult", opinion.result(),
                        "ruleVersion", current.ruleVersion()));
        SECURITY_LOG.info("jurisdiction_evaluated caseId={} actorId={} ruleCode={} ruleVersion={} result={}",
                caseId, actor.userId(), opinion.ruleCode(), opinion.ruleVersion(), opinion.result());
        return opinion;
    }

    @Transactional
    public JurisdictionOpinionView review(
            AuthenticatedUser actor,
            UUID caseId,
            SubmitAnalystReviewRequest request) {
        authorization.requireSessionAndRole(actor, actor.sessionId(), UserRole.ANALYST);
        succession.findAccessibleCase(actor, caseId);
        var context = rules.lockContext(caseId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
        if (!context.requiresAnalystReview() || context.status() != SuccessionCaseStatus.ANALYST_REVIEW) {
            throw new JurisdictionConflictException("O processo não está aguardando revisão do analista");
        }
        if (request.decision()==AnalystDecision.APPROVED && context.requiresFiscal() && !context.fiscalApproved())
            throw new JurisdictionConflictException("Registre o parecer fiscal antes da decisão");
        var contextHash = contextHash(context);
        var reviewId = UUID.randomUUID();
        if (rules.insertReview(
                reviewId, actor.sessionId(), caseId, actor.userId(), context.ruleId(),
                contextHash, request.decision(), request.justification().trim()) == 0) {
            throw new JurisdictionConflictException("Este contexto já possui revisão humana");
        }
        var target = request.decision() == AnalystDecision.APPROVED
                ? SuccessionCaseStatus.ELIGIBLE
                : SuccessionCaseStatus.REJECTED;
        if (!context.status().canTransitionTo(target)) {
            throw new JurisdictionConflictException("Transição de revisão inválida");
        }
        successionRepository.updateCaseStatus(caseId, actor.sessionId(), target);
        var auditContext = successionRepository.findAuditContext(caseId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new);
        audit.record(
                actor, "ANALYST_REVIEW_REGISTERED", "ANALYST_REVIEW", reviewId,
                caseId, auditContext.eventId(), context.ruleId(),
                Map.of(
                        "caseStatus", context.status().name(),
                        "ruleVersion", context.ruleVersion()),
                Map.of(
                        "caseStatus", target.name(),
                        "decision", request.decision().name(),
                        "ruleVersion", context.ruleVersion()));
        SECURITY_LOG.info("analyst_review_registered caseId={} actorId={} decision={} ruleVersion={}",
                caseId, actor.userId(), request.decision(), context.ruleVersion());
        return opinion(rules.findContext(caseId, actor.sessionId())
                .orElseThrow(ResourceNotFoundException::new), actor.sessionId());
    }

    @Transactional
    public JurisdictionOpinionView fiscalOpinion(AuthenticatedUser actor,UUID caseId,String justification) {
        authorization.requireSessionAndRole(actor,actor.sessionId(),UserRole.ANALYST);
        succession.findAccessibleCase(actor,caseId);
        var context=rules.lockContext(caseId,actor.sessionId()).orElseThrow(ResourceNotFoundException::new);
        if(!context.requiresFiscal() || context.fiscalApproved() || context.status()!=SuccessionCaseStatus.ANALYST_REVIEW)
            throw new JurisdictionConflictException("O processo não aguarda parecer fiscal");
        rules.recordFiscalApproval(caseId,actor.sessionId(),actor.userId());
        audit.record(actor,"FISCAL_OPINION_REGISTERED","SUCCESSION_CASE",caseId,caseId,null,context.ruleId(),
                null,Map.of("justification",justification.trim()));
        return opinion(rules.findContext(caseId,actor.sessionId()).orElseThrow(),actor.sessionId());
    }

    private void advanceWhenPossible(
            JurisdictionRepository.RuleEvaluationContext context,
            UUID sessionId) {
        if (context.status() != SuccessionCaseStatus.CONTESTATION_PERIOD) {
            return;
        }
        var baseConditionsMet = context.approvedDocuments() == context.requiredDocuments()
                && context.confirmations() >= context.requiredConfirmations()
                && !OffsetDateTime.now(ZoneOffset.UTC).isBefore(context.contestDeadline())
                && context.openContestations() == 0;
        if (!baseConditionsMet) {
            return;
        }
        successionRepository.updateCaseStatus(
                context.caseId(), sessionId, SuccessionCaseStatus.RULE_EVALUATION);
        var target = context.requiresAnalystReview()
                ? SuccessionCaseStatus.ANALYST_REVIEW
                : SuccessionCaseStatus.ELIGIBLE;
        successionRepository.updateCaseStatus(context.caseId(), sessionId, target);
    }

    private JurisdictionOpinionView opinion(
            JurisdictionRepository.RuleEvaluationContext context,
            UUID sessionId) {
        var now = OffsetDateTime.now(ZoneOffset.UTC);
        var contextHash = contextHash(context);
        var review = rules.findReview(context.caseId(), sessionId, contextHash).orElse(null);
        var conditions = new ArrayList<>(List.of(
                new RuleConditionView(
                        "APPROVED_DOCUMENTS",
                        context.approvedDocuments() == context.requiredDocuments(),
                        context.approvedDocuments()+" de "+context.requiredDocuments()+" documentos aprovados"),
                new RuleConditionView(
                        "INDEPENDENT_CONFIRMATIONS",
                        context.confirmations() >= context.requiredConfirmations(),
                        context.confirmations() + " de " + context.requiredConfirmations() + " confirmações"),
                new RuleConditionView(
                        "CONTEST_PERIOD_CLOSED",
                        !now.isBefore(context.contestDeadline()),
                        "Prazo final: " + context.contestDeadline()),
                new RuleConditionView(
                        "NO_OPEN_CONTESTATION",
                        context.openContestations() == 0,
                        context.openContestations() + " contestação(ões) aberta(s)"),
                new RuleConditionView(
                        "ANALYST_REVIEW",
                        !context.requiresAnalystReview() || review == AnalystDecision.APPROVED,
                        context.requiresAnalystReview()
                                ? (review == null ? "Revisão pendente" : "Revisão " + review)
                                : "Não exigida pela regra")));
        if(context.requiresFiscal()) conditions.add(new RuleConditionView("FISCAL_OPINION",context.fiscalApproved(),
                context.fiscalApproved()?"Parecer fiscal registrado":"Parecer fiscal pendente"));
        var impediments = new ArrayList<String>();
        conditions.stream().filter(condition -> !condition.satisfied())
                .map(RuleConditionView::code).forEach(impediments::add);
        var result = context.status() == SuccessionCaseStatus.REJECTED || review == AnalystDecision.REJECTED
                ? "REJECTED"
                : context.status() == SuccessionCaseStatus.ELIGIBLE ? "ELIGIBLE" : "PENDING";
        return new JurisdictionOpinionView(
                context.caseId(), context.ruleCode(), context.ruleVersion(), result,
                conditions, List.copyOf(impediments), now);
    }

    private String contextHash(JurisdictionRepository.RuleEvaluationContext context) {
        var canonical = context.caseId() + "|" + context.ruleId() + "|" + context.ruleVersion()
                + "|" + context.requiredConfirmations() + "|" + context.contestDeadline()
                + "|" + context.evidenceContext();
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 indisponível", exception);
        }
    }
}
