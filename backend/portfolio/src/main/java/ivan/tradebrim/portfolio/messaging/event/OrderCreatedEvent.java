package ivan.tradebrim.portfolio.messaging.event;

import ivan.tradebrim.portfolio.dto.Order;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record OrderCreatedEvent(
    @NotNull UUID eventId,
    @Valid @NotNull Order order
) implements OrderEvent {
    @Override
    public String key() {
        return order.id().toString();
    }
}
