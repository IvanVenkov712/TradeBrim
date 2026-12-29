package com.tradebrim.portfolio.messaging.event;

import com.tradebrim.portfolio.dto.Order;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Requests a portfolio approval decision for an order created by Order Management.
 *
 * @param eventId the event ID
 * @param order the order submitted for approval
 */
public record OrderCreatedEvent(
    @NotNull UUID eventId,
    @Valid @NotNull Order order
) implements OrderEvent {
    @Override
    public String key() {
        return order.id().toString();
    }

    @Override
    public String type() {
        return "order-created";
    }
}
