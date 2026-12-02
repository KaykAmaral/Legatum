package com.legatum.portfolio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.legatum.auth.AuthenticatedUser;
import com.legatum.auth.AuthorizationPolicy;
import com.legatum.auth.UserRole;
import com.legatum.shared.ResourceNotFoundException;

@Service
public class PortfolioQueryService {

    private static final int MONEY_SCALE = 2;

    private final PortfolioReadRepository repository;
    private final AuthorizationPolicy authorization;

    PortfolioQueryService(PortfolioReadRepository repository, AuthorizationPolicy authorization) {
        this.repository = repository;
        this.authorization = authorization;
    }

    @Transactional(readOnly = true)
    public List<PortfolioView> findOwnedPortfolios(AuthenticatedUser actor) {
        requireInvestor(actor);
        return repository.findOwnedPortfolioIds(actor.sessionId(), actor.userId()).stream()
                .map(id -> loadOwnedPortfolio(actor, id))
                .toList();
    }

    @Transactional(readOnly = true)
    public PortfolioView findOwnedPortfolio(AuthenticatedUser actor, UUID portfolioId) {
        requireInvestor(actor);
        return loadOwnedPortfolio(actor, portfolioId);
    }

    PortfolioView loadOwnedPortfolio(AuthenticatedUser actor, UUID portfolioId) {
        var portfolio = repository.findOwnedPortfolio(portfolioId, actor.sessionId(), actor.userId())
                .orElseThrow(ResourceNotFoundException::new);

        return buildView(portfolio);
    }

    PortfolioView loadPortfolio(UUID sessionId, UUID portfolioId) {
        var portfolio = repository.findPortfolio(portfolioId, sessionId)
                .orElseThrow(ResourceNotFoundException::new);

        return buildView(portfolio);
    }

    private PortfolioView buildView(PortfolioReadRepository.PortfolioRow portfolio) {

        var assets = repository.findAssets(portfolio.id(), portfolio.sessionId()).stream()
                .map(asset -> new PortfolioView.AssetView(
                        asset.id(),
                        asset.name(),
                        asset.symbol(),
                        asset.quantity(),
                        asset.unitPrice(),
                        asset.currency(),
                        monetaryValue(asset.quantity().multiply(asset.unitPrice()))))
                .toList();

        var total = assets.stream()
                .map(PortfolioView.AssetView::marketValue)
                .reduce(moneyZero(), BigDecimal::add);

        var activePlan = repository.findActivePlan(portfolio.id(), portfolio.sessionId())
                .map(plan -> new PortfolioView.PlanView(
                        plan.id(),
                        plan.version(),
                        plan.status(),
                        plan.effectiveFrom(),
                        repository.findDistribution(plan.id(), portfolio.sessionId()).stream()
                                .map(allocation -> new PortfolioView.AllocationView(
                                        allocation.id(),
                                        allocation.beneficiaryId(),
                                        allocation.beneficiaryName(),
                                        allocation.relationship(),
                                        allocation.percentage()))
                                .toList()))
                .orElse(null);

        return new PortfolioView(
                portfolio.id(),
                portfolio.name(),
                portfolio.currency(),
                portfolio.jurisdictionCode(),
                portfolio.status(),
                total,
                assets,
                activePlan);
    }

    private void requireInvestor(AuthenticatedUser actor) {
        authorization.requireSessionAndRole(actor, actor.sessionId(), UserRole.INVESTOR);
    }

    private BigDecimal monetaryValue(BigDecimal value) {
        return value.setScale(MONEY_SCALE, RoundingMode.HALF_EVEN);
    }

    private BigDecimal moneyZero() {
        return BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.UNNECESSARY);
    }
}
