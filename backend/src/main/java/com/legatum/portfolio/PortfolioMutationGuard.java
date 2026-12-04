package com.legatum.portfolio;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.legatum.auth.AuthenticatedUser;
import com.legatum.auth.AuthorizationPolicy;
import com.legatum.auth.UserRole;
import com.legatum.shared.ResourceNotFoundException;

@Component
public class PortfolioMutationGuard {

    private final PortfolioReadRepository repository;
    private final AuthorizationPolicy authorization;

    PortfolioMutationGuard(PortfolioReadRepository repository, AuthorizationPolicy authorization) {
        this.repository = repository;
        this.authorization = authorization;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void lockEditable(AuthenticatedUser actor, UUID portfolioId) {
        authorization.requireSessionAndRole(actor, actor.sessionId(), UserRole.INVESTOR);
        var portfolio = repository.lockOwnedPortfolio(portfolioId, actor.sessionId(), actor.userId())
                .orElseThrow(ResourceNotFoundException::new);
        if (!"ACTIVE".equals(portfolio.status()) || repository.belongsToInteractiveJourney(portfolioId,actor.sessionId())) {
            throw new PortfolioNotEditableException();
        }
    }
}
