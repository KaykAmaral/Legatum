package com.legatum.beneficiary;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.legatum.auth.AuthenticatedUser;
import com.legatum.portfolio.PortfolioMutationGuard;
import com.legatum.portfolio.PortfolioQueryService;

@Service
public class SuccessionPlanService {

    private static final BigDecimal FULL_DISTRIBUTION = new BigDecimal("100.0000");

    private final SuccessionPlanRepository repository;
    private final PortfolioQueryService portfolios;
    private final PortfolioMutationGuard mutationGuard;

    SuccessionPlanService(
            SuccessionPlanRepository repository,
            PortfolioQueryService portfolios,
            PortfolioMutationGuard mutationGuard) {
        this.repository = repository;
        this.portfolios = portfolios;
        this.mutationGuard = mutationGuard;
    }

    @Transactional(readOnly = true)
    public List<SuccessionPlanView> findHistory(AuthenticatedUser actor, UUID portfolioId) {
        portfolios.findOwnedPortfolio(actor, portfolioId);
        return repository.findHistory(portfolioId, actor.sessionId()).stream()
                .map(plan -> toView(plan, actor.sessionId()))
                .toList();
    }

    @Transactional
    public SuccessionPlanView save(
            AuthenticatedUser actor,
            UUID portfolioId,
            SaveSuccessionPlanRequest request) {
        mutationGuard.lockEditable(actor, portfolioId);
        validateDistribution(request.beneficiaries(), actor.sessionId());

        var version = repository.nextVersion(portfolioId);
        var reason = normalizedReason(request.changeReason());
        if (version > 1 && reason == null) {
            throw new InvalidDistributionException("O motivo da alteração é obrigatório");
        }

        repository.supersedeActive(portfolioId, actor.sessionId());
        var planId = UUID.randomUUID();
        repository.insertPlan(
                planId,
                actor.sessionId(),
                portfolioId,
                version,
                "ACTIVE",
                actor.userId(),
                reason);

        request.beneficiaries().forEach(allocation -> repository.insertAllocation(
                UUID.randomUUID(),
                actor.sessionId(),
                planId,
                allocation.beneficiaryId(),
                allocation.relationship().trim(),
                allocation.percentage()));

        return findById(portfolioId, actor.sessionId(), planId);
    }

    @Transactional
    public SuccessionPlanView revoke(
            AuthenticatedUser actor,
            UUID portfolioId,
            UUID planId,
            RevokeSuccessionPlanRequest request) {
        mutationGuard.lockEditable(actor, portfolioId);

        var active = repository.findActive(portfolioId, actor.sessionId())
                .orElseThrow(() -> new SuccessionPlanConflictException("Não existe uma distribuição ativa"));
        if (!active.id().equals(planId)) {
            throw new SuccessionPlanConflictException("Somente a versão ativa pode ser revogada");
        }

        var allocations = repository.findAllocations(active.id(), actor.sessionId());
        var version = repository.nextVersion(portfolioId);
        repository.supersedeActive(portfolioId, actor.sessionId());

        var revokedId = UUID.randomUUID();
        repository.insertPlan(
                revokedId,
                actor.sessionId(),
                portfolioId,
                version,
                "REVOKED",
                actor.userId(),
                request.reason().trim());
        allocations.forEach(allocation -> repository.insertAllocation(
                UUID.randomUUID(),
                actor.sessionId(),
                revokedId,
                allocation.beneficiaryId(),
                allocation.relationship(),
                allocation.percentage()));

        return findById(portfolioId, actor.sessionId(), revokedId);
    }

    private void validateDistribution(
            List<BeneficiaryAllocationRequest> allocations,
            UUID sessionId) {
        var uniqueBeneficiaries = new HashSet<UUID>();
        var total = BigDecimal.ZERO;

        for (var allocation : allocations) {
            if (!uniqueBeneficiaries.add(allocation.beneficiaryId())) {
                throw new InvalidDistributionException("Um beneficiário não pode aparecer mais de uma vez");
            }
            if (!repository.isActiveBeneficiary(allocation.beneficiaryId(), sessionId)) {
                throw new InvalidDistributionException("Beneficiário inválido para esta sessão");
            }
            total = total.add(allocation.percentage());
        }

        if (total.compareTo(FULL_DISTRIBUTION) != 0) {
            throw new InvalidDistributionException("A distribuição deve totalizar exatamente 100%");
        }
    }

    private SuccessionPlanView findById(UUID portfolioId, UUID sessionId, UUID planId) {
        return repository.findHistory(portfolioId, sessionId).stream()
                .filter(plan -> plan.id().equals(planId))
                .findFirst()
                .map(plan -> toView(plan, sessionId))
                .orElseThrow();
    }

    private SuccessionPlanView toView(SuccessionPlanRepository.PlanRow plan, UUID sessionId) {
        return new SuccessionPlanView(
                plan.id(),
                plan.version(),
                plan.status(),
                plan.changeReason(),
                plan.effectiveFrom(),
                plan.createdAt(),
                repository.findAllocations(plan.id(), sessionId).stream()
                        .map(allocation -> new SuccessionPlanView.AllocationView(
                                allocation.id(),
                                allocation.beneficiaryId(),
                                allocation.beneficiaryName(),
                                allocation.relationship(),
                                allocation.percentage()))
                        .toList());
    }

    private String normalizedReason(String reason) {
        if (reason == null || reason.isBlank()) {
            return null;
        }
        return reason.trim();
    }
}
