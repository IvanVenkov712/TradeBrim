package ivan.tradebrim.portfolio.dto;

import ivan.tradebrim.portfolio.domain.Portfolio;
import ivan.tradebrim.portfolio.domain.Position;

import java.math.BigInteger;
import java.util.UUID;

public record PositionResponse(
    UUID id,
    UUID portfolioId,
    String asset,
    BigInteger quantity
) {
    public static PositionResponse of(Position position) {
        return new PositionResponse(
            position.getId(),
            position.getPortfolio().getId(),
            position.getAsset(),
            position.getQuantity()
        );
    }
}
