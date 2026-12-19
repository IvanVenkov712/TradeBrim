package ivan.tradebrim.portfolio.messaging.event;

import java.math.BigDecimal;
import java.util.UUID;

public record OrderApprovedEvent(
    UUID eventId,
    Long orderId,
    BigDecimal reservedCash
) implements Event {
}
