package ivan.tradebrim.portfolio.messaging.events;

import ivan.tradebrim.portfolio.enums.OrderSide;
import ivan.tradebrim.portfolio.enums.OrderType;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.UUID;

public record OrderExecutedEvent (
    UUID eventId,
    UUID orderId,
    UUID userId,
    UUID portfolioId,
    String asset,
    OrderSide side,
    OrderType orderType,
    BigInteger executionQuantity,
    BigDecimal executionPrice
) implements Event {
}
