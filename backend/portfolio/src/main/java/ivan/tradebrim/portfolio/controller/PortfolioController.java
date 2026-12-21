package ivan.tradebrim.portfolio.controller;

import ivan.tradebrim.portfolio.dto.PortfolioCreateRequest;
import ivan.tradebrim.portfolio.dto.PortfolioResponse;
import ivan.tradebrim.portfolio.service.PortfolioService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/portfolios")
@RequiredArgsConstructor
public class PortfolioController {
    private final PortfolioService portfolioService;

    @GetMapping("/all")
    @PreAuthorize()
    public List<PortfolioResponse> getPortfolios(
        @AuthenticationPrincipal Jwt jwt
    ) {
        UUID userId = UUID.fromString(jwt.getSubject());

        return portfolioService.getPortfoliosForUser(userId);
    }

    @GetMapping("/{portfolioId}")
    public PortfolioResponse getPortfolio(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable UUID portfolioId
    ) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return portfolioService.getPortfolio(portfolioId, userId);
    }

    @PostMapping("/create")
    public PortfolioResponse createPortfolio(
        @AuthenticationPrincipal Jwt jwt,
        @RequestBody PortfolioCreateRequest request
    ) {
        UUID userId = UUID.fromString(jwt.getSubject());

        return portfolioService.createPortfolio(
            userId, request
        );
    }
}
