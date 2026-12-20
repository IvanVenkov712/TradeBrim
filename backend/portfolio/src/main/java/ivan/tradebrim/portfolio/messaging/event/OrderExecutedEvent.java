package ivan.tradebrim.portfolio.messaging.event;

import ivan.tradebrim.portfolio.dto.Trade;

import java.util.UUID;

public record OrderExecutedEvent (
    UUID eventId,
    Trade trade
) implements OrderEvent {
}
