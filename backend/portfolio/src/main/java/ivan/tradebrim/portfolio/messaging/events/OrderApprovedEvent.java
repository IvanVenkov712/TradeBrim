package ivan.tradebrim.portfolio.messaging.events;

import java.math.BigDecimal;
import java.util.UUID;

public record OrderApprovedEvent(
    UUID eventId,
    Long orderId,
    BigDecimal reservedCash
) implements Event {
}
