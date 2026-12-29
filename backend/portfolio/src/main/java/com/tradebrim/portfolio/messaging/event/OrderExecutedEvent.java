package com.tradebrim.portfolio.messaging.event;

import com.tradebrim.portfolio.dto.Trade;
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
    @Valid @NotNull Trade trade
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
