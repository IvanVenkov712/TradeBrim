package ivan.tradebrim.portfolio.messaging.events;

import ivan.tradebrim.portfolio.enums.OrderSide;
import ivan.tradebrim.portfolio.enums.OrderType;

import java.math.BigInteger;
import java.util.UUID;

public record OrderCreatedEvent(
    UUID eventId,
    UUID orderId,
    UUID userId,
    UUID portfolioId,
    String asset,
    BigInteger quantity,
    OrderSide side,
    OrderType type
) implements Event {
}
