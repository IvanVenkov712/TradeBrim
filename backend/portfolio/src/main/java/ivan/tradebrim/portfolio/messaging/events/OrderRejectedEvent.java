package ivan.tradebrim.portfolio.messaging.events;

import java.util.UUID;

public record OrderRejectedEvent(
   UUID eventId,
   Long orderId
) implements Event {}
