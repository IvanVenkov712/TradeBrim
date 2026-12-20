package ivan.tradebrim.portfolio.messaging.event;

import ivan.tradebrim.portfolio.enums.OrderRejectionReason;

import java.util.UUID;

public record OrderRejectedEvent(
   UUID eventId,
   UUID orderId,
   OrderRejectionReason rejectionReason
) implements OrderEvent {
}
