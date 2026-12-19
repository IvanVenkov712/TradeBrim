package ivan.tradebrim.portfolio.messaging.event;

import ivan.tradebrim.portfolio.dto.Order;
import ivan.tradebrim.portfolio.enums.OrderSide;
import ivan.tradebrim.portfolio.enums.OrderType;

import java.math.BigInteger;
import java.util.UUID;

public record OrderCreatedEvent(
    UUID eventId,
    Order order
) implements Event {
}
