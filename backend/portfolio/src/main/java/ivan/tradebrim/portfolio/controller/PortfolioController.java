package ivan.tradebrim.portfolio.controller;

import ivan.tradebrim.portfolio.dto.PortfolioCreateRequest;
import ivan.tradebrim.portfolio.dto.PortfolioResponse;
import ivan.tradebrim.portfolio.dto.PositionResponse;
import ivan.tradebrim.portfolio.service.PortfolioService;
import ivan.tradebrim.portfolio.service.PositionService;
import jakarta.validation.Valid;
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
    private final PositionService positionService;

    @GetMapping("/all")
    @PreAuthorize("hasRole('TRADER')")
    public List<PortfolioResponse> getPortfolios(
        @AuthenticationPrincipal Jwt jwt
    ) {
        UUID userId = UUID.fromString(jwt.getSubject());

        return portfolioService.getPortfoliosForUser(userId);
    }

    @GetMapping("/{portfolioId}")
    @PreAuthorize("hasRole('TRADER')")
    public PortfolioResponse getPortfolio(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable UUID portfolioId
    ) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return portfolioService.getPortfolio(userId, portfolioId);
    }

    @GetMapping("/{portfolioId}/positions")
    @PreAuthorize("hasRole('TRADER')")
    public List<PositionResponse> getPortfolioPositions(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable UUID portfolioId
    ) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return positionService.getByPortfolioId(userId, portfolioId);
    }

    @GetMapping("/{portfolioId}/positions/{asset}")
    @PreAuthorize("hasRole('TRADER')")
    public PositionResponse getPortfolioPosition(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable UUID portfolioId,
        @PathVariable String asset
    ) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return positionService.getPositionByPortfolioAndAsset(userId, portfolioId, asset);
    }

    @PostMapping("/create")
    @PreAuthorize("hasRole('TRADER')")
    public PortfolioResponse createPortfolio(
        @AuthenticationPrincipal Jwt jwt,
        @Valid @RequestBody PortfolioCreateRequest request
    ) {
        UUID userId = UUID.fromString(jwt.getSubject());

        return portfolioService.createPortfolio(
            userId, request
        );
    }
}
