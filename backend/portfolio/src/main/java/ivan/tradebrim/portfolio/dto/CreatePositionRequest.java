package ivan.tradebrim.portfolio.dto;

import java.math.BigInteger;
import java.util.UUID;

public record CreatePositionRequest(
    UUID portfolioId,
    String asset,
    BigInteger quantity
) {
}
