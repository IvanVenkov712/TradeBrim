package ivan.tradebrim.portfolio.messaging.event;

import ivan.tradebrim.portfolio.dto.Trade;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record OrderExecutedEvent (
    @NotNull UUID eventId,
    @Valid @NotNull Trade trade
) implements OrderEvent {
    @Override
    public String key() {
        return trade.orderId().toString();
    }
}
