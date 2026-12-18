package ivan.tradebrim.portfolio.events;

import java.util.UUID;

public record OrderRejectedEvent(
   UUID eventId,
   Long orderId
) {}
