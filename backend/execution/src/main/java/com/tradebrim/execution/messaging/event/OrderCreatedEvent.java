package com.tradebrim.execution.messaging.event;

import com.tradebrim.execution.dto.Order;

import java.util.UUID;

public record OrderCreatedEvent(UUID eventId, Order order) {
}
