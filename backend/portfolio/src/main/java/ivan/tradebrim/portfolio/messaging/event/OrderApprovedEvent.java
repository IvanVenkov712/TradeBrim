package ivan.tradebrim.portfolio.messaging.event;

import ivan.tradebrim.portfolio.dto.Order;

import java.util.UUID;

public record OrderApprovedEvent(
    UUID eventId,
    Order order
) implements OrderEvent {
}
