package com.legatum.portfolio;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.legatum.auth.AuthenticatedUser;

@Service
public class PortfolioCommandService {

    private final PortfolioReadRepository repository;
    private final PortfolioQueryService queries;
    private final PortfolioMutationGuard mutationGuard;

    PortfolioCommandService(
            PortfolioReadRepository repository,
            PortfolioQueryService queries,
            PortfolioMutationGuard mutationGuard) {
        this.repository = repository;
        this.queries = queries;
        this.mutationGuard = mutationGuard;
    }

    @Transactional
    public PortfolioSnapshot freezeForAnalysis(AuthenticatedUser actor, UUID portfolioId) {
        mutationGuard.lockEditable(actor, portfolioId);

        var current = queries.loadOwnedPortfolio(actor, portfolioId);
        var snapshot = snapshot(actor.sessionId(), current);
        repository.markInSuccession(portfolioId, actor.sessionId());
        return snapshot;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public PortfolioSnapshot freezeForSuccession(UUID sessionId, UUID portfolioId) {
        var locked = repository.lockPortfolio(portfolioId, sessionId)
                .orElseThrow(com.legatum.shared.ResourceNotFoundException::new);
        if (!"ACTIVE".equals(locked.status()) || repository.belongsToInteractiveJourney(portfolioId,sessionId)) {
            throw new PortfolioNotEditableException();
        }

        var snapshot = snapshot(sessionId, queries.loadPortfolio(sessionId, portfolioId));
        repository.markInSuccession(portfolioId, sessionId);
        return snapshot;
    }

    private PortfolioSnapshot snapshot(UUID sessionId, PortfolioView portfolio) {
        var assets = portfolio.assets().stream()
                .map(asset -> new PortfolioSnapshot.AssetSnapshot(
                        asset.id(),
                        asset.name(),
                        asset.symbol(),
                        asset.quantity(),
                        asset.unitPrice(),
                        asset.currency(),
                        asset.marketValue()))
                .toList();

        var plan = portfolio.activePlan() == null
                ? null
                : new PortfolioSnapshot.PlanSnapshot(
                        portfolio.activePlan().id(),
                        portfolio.activePlan().version(),
                        portfolio.activePlan().distribution().stream()
                                .map(allocation -> new PortfolioSnapshot.AllocationSnapshot(
                                        allocation.id(),
                                        allocation.beneficiaryId(),
                                        allocation.beneficiaryName(),
                                        allocation.relationship(),
                                        allocation.percentage()))
                                .toList());

        return new PortfolioSnapshot(
                portfolio.id(),
                sessionId,
                OffsetDateTime.now(ZoneOffset.UTC),
                portfolio.currency(),
                portfolio.jurisdictionCode(),
                portfolio.totalValue(),
                assets,
                plan);
    }
}
