package com.tradebrim.order.messaging.event;

import com.tradebrim.order.dto.OrderDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Reports that Portfolio accepted the order and reserved the required cash or units.
 * Debezium publishes the outbox entry after the reservation transaction commits.
 *
 * @param eventId the event ID
 * @param order the approved order
 */
public record OrderApprovedEvent(
    @NotNull UUID eventId,
    @Valid @NotNull OrderDto order
) implements OrderEvent {

    @Override
    public String key() {
        return order.id().toString();
    }

    @Override
    public String type() {
        return "order-approved";
    }

}
