package ivan.tradebrim.portfolio.messaging.event;

import ivan.tradebrim.portfolio.dto.Order;

import java.util.UUID;

public record OrderCreatedEvent(
    UUID eventId,
    Order order
) implements OrderEvent {
}
