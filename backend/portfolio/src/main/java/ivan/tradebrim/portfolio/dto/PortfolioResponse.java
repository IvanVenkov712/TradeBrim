package ivan.tradebrim.portfolio.dto;

import ivan.tradebrim.portfolio.domain.Portfolio;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record PortfolioResponse(
    UUID id,
    UUID userId,
    String name,
    BigDecimal cash,
    BigDecimal reservedCash
) {
    public static PortfolioResponse of(Portfolio portfolio) {
        return new PortfolioResponse(
            portfolio.getId(),
            portfolio.getUserId(),
            portfolio.getName(),
            portfolio.getCash(),
            portfolio.getReservedCash()
        );
    }
}
