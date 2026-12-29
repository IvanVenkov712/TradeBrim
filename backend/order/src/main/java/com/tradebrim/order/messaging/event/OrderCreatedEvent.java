package com.tradebrim.order.messaging.event;

import com.tradebrim.order.dto.OrderDto;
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
    @Valid @NotNull OrderDto order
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
