package ivan.tradebrim.portfolio.messaging.event;

import ivan.tradebrim.portfolio.enums.OrderRejectionReason;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record OrderRejectedEvent(
   @NotNull UUID eventId,
   @NotNull UUID orderId,
   @NotNull OrderRejectionReason rejectionReason
) implements OrderEvent {
    @Override
    public String key() {
        return orderId.toString();
    }
}
