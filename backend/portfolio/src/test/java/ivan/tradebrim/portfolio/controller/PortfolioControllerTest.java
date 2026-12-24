package ivan.tradebrim.portfolio.controller;

import ivan.tradebrim.portfolio.dto.PortfolioCreateRequest;
import ivan.tradebrim.portfolio.service.PortfolioService;
import ivan.tradebrim.portfolio.service.PositionService;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import java.math.BigDecimal;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class PortfolioControllerTest {
    private final UUID userId = UUID.randomUUID();
    private final UUID portfolioId = UUID.randomUUID();
    private final Jwt jwt = Jwt.withTokenValue("token")
        .header("alg", "RS256")
        .subject(userId.toString())
        .build();
    private final PortfolioService portfolios = mock(PortfolioService.class);
    private final PositionService positions = mock(PositionService.class);
    private final PortfolioController controller = new PortfolioController(portfolios, positions);

    @Test
    void createsPortfolioForJwtSubject() {
        var request = new PortfolioCreateRequest("Trading", new BigDecimal("100.00"));

        controller.createPortfolio(jwt, request);

        verify(portfolios).createPortfolio(userId, request);
    }

    @Test
    void passesJwtSubjectToPortfolioReads() {
        controller.getPortfolios(jwt);
        controller.getPortfolio(jwt, portfolioId);

        verify(portfolios).getPortfoliosForUser(userId);
        verify(portfolios).getPortfolio(userId, portfolioId);
    }

    @Test
    void passesJwtSubjectToPositionReads() {
        controller.getPortfolioPositions(jwt, portfolioId);
        controller.getPortfolioPosition(jwt, portfolioId, "AAPL");

        verify(positions).getByPortfolioId(userId, portfolioId);
        verify(positions).getPositionByPortfolioAndAsset(userId, portfolioId, "AAPL");
    }
}
