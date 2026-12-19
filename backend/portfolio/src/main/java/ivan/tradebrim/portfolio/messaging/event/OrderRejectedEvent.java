package ivan.tradebrim.portfolio.messaging.event;

import java.util.UUID;

public record OrderRejectedEvent(
   UUID eventId,
   Long orderId
) implements Event {}
