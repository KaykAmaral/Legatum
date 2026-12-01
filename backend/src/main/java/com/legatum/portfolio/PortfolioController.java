package com.legatum.portfolio;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.legatum.auth.AuthenticatedUser;

@RestController
@RequestMapping("/api/portfolios")
class PortfolioController {

    private final PortfolioQueryService portfolios;

    PortfolioController(PortfolioQueryService portfolios) {
        this.portfolios = portfolios;
    }

    @GetMapping
    List<PortfolioView> findAll(@AuthenticationPrincipal AuthenticatedUser actor) {
        return portfolios.findOwnedPortfolios(actor);
    }

    @GetMapping("/{portfolioId}")
    PortfolioView findById(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID portfolioId) {
        return portfolios.findOwnedPortfolio(actor, portfolioId);
    }
}
