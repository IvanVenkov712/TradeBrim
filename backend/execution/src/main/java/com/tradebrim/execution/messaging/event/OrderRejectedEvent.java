package com.tradebrim.execution.messaging.event;

import java.util.UUID;

public record OrderRejectedEvent(UUID eventId, UUID orderId, UUID userId, String rejectionReason) {
}
