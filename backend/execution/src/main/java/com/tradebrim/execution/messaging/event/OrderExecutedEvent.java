package com.tradebrim.execution.messaging.event;

import com.tradebrim.execution.dto.TradeDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Reports a fill from Order Execution. Portfolio settles only full fills of approved orders.
 *
 * @param eventId the event ID
 * @param trade the fill, including its actual execution price and quantity
 */
public record OrderExecutedEvent (
    @NotNull UUID eventId,
    @Valid @NotNull TradeDto trade
) implements OrderEvent {
    @Override
    public String key() {
        return trade.orderId().toString();
    }

    @Override
    public String type() {
        return "order-executed";
    }
}
