package com.tradebrim.portfolio.messaging.event;

import com.tradebrim.portfolio.enums.OrderRejectionReason;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Reports a portfolio approval rejection with the business reason.
 *
 * @param eventId the event ID
 * @param orderId the rejected order's ID
 * @param userId the user who placed the order
 * @param rejectionReason the reason the order could not be approved
 */
public record OrderRejectedEvent(
   @NotNull UUID eventId,
   @NotNull UUID orderId,
   @NotNull UUID userId,
   @NotNull OrderRejectionReason rejectionReason
) implements OrderEvent {
    @Override
    public String key() {
        return orderId.toString();
    }

    @Override
    public String type() {
        return "order-rejected";
    }
}
