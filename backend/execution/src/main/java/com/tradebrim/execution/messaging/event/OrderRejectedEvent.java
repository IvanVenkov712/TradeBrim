package com.tradebrim.execution.messaging.event;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record OrderRejectedEvent(UUID eventId, UUID orderId, @NotNull UUID userId, String rejectionReason) {
}
