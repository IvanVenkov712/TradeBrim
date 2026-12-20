package ivan.tradebrim.portfolio.dto;

import ivan.tradebrim.portfolio.enums.OrderSide;
import ivan.tradebrim.portfolio.enums.OrderState;
import ivan.tradebrim.portfolio.enums.OrderType;

import java.math.BigInteger;
import java.util.UUID;

public record Order(
    UUID id,
    UUID userId,
    UUID portfolioId,
    BigInteger quantity,
    String asset,
    OrderSide side,
    OrderType type,
    OrderState state
) {
}
