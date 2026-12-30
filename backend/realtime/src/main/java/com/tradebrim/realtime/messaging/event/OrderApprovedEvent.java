package com.tradebrim.realtime.messaging.event;

import com.tradebrim.realtime.dto.Order;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Reports that Portfolio accepted the order and reserved the required cash or units.
 *
 * @param eventId the event ID
 * @param order the approved order
 */
public record OrderApprovedEvent(
    @NotNull UUID eventId,
    @Valid @NotNull Order order
) {
}
