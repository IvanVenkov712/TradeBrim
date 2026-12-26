package com.tradebrim.order.messaging.handler;

import com.tradebrim.order.messaging.event.OrderApprovedEvent;
import com.tradebrim.order.messaging.event.OrderCreatedEvent;
import com.tradebrim.order.messaging.event.OrderExecutedEvent;
import com.tradebrim.order.messaging.event.OrderRejectedEvent;
import com.tradebrim.order.service.OrderEventService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@KafkaListener(
    topics = "orders",
    groupId = "order-service"
)
public class OrderEventHandler {
    private final OrderEventService orderEventService;

    @KafkaHandler
    public void handleOrderApprovedEvent(
        @Valid
        @NotNull
        @Payload
        OrderApprovedEvent event
    ) {
        orderEventService.processOrderApprovedEvent(event);
    }

    @KafkaHandler
    public void handleOrderRejectedEvent(
        @Valid
        @NotNull
        @Payload
        OrderRejectedEvent event
    ) {
        orderEventService.processOrderRejectedEvent(event);
    }

    @KafkaHandler
    public void handleOrderExecutedEvent(
        @Valid
        @NotNull
        @Payload
        OrderExecutedEvent event
    ) {
        orderEventService.processOrderExecutedEvent(event);
    }

    // The shared topic also delivers decisions that Portfolio has already made.
    @KafkaHandler(isDefault = true)
    public void ignoreOtherEvents(Object event) {
    }
}

