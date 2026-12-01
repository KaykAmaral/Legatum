package com.legatum.portfolio;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.legatum.auth.AuthenticatedUser;
import com.legatum.auth.AuthorizationPolicy;
import com.legatum.auth.UserRole;
import com.legatum.shared.ResourceNotFoundException;

@Service
public class PortfolioCommandService {

    private final PortfolioReadRepository repository;
    private final PortfolioQueryService queries;
    private final AuthorizationPolicy authorization;

    PortfolioCommandService(
            PortfolioReadRepository repository,
            PortfolioQueryService queries,
            AuthorizationPolicy authorization) {
        this.repository = repository;
        this.queries = queries;
        this.authorization = authorization;
    }

    @Transactional
    public PortfolioSnapshot freezeForAnalysis(AuthenticatedUser actor, UUID portfolioId) {
        authorization.requireSessionAndRole(actor, actor.sessionId(), UserRole.INVESTOR);

        var locked = repository.lockOwnedPortfolio(portfolioId, actor.sessionId(), actor.userId())
                .orElseThrow(ResourceNotFoundException::new);
        if (!"ACTIVE".equals(locked.status())) {
            throw new PortfolioNotEditableException();
        }

        var current = queries.loadOwnedPortfolio(actor, portfolioId);
        var snapshot = snapshot(actor.sessionId(), current);
        repository.markInSuccession(portfolioId, actor.sessionId());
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
                portfolio.totalValue(),
                assets,
                plan);
    }
}
