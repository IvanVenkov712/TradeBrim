package com.tradebrim.portfolio.messaging.handler;

import com.tradebrim.portfolio.messaging.event.OrderCreatedEvent;
import com.tradebrim.portfolio.messaging.event.OrderExecutedEvent;
import com.tradebrim.portfolio.service.OrderEventProcessingService;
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
    groupId = "portfolio-service"
)
public class OrderEventHandler {
    private final OrderEventProcessingService orderEventProcessingService;

    @KafkaHandler
    public void handleOrderCreatedEvent(
        @Valid
        @NotNull
        @Payload
        OrderCreatedEvent event
    ) {
        orderEventProcessingService.processOrderCreatedEvent(event);
    }

    @KafkaHandler
    public void handleOrderExecutedEvent(
        @Valid
        @NotNull
        @Payload
        OrderExecutedEvent event
    ) {
        orderEventProcessingService.processOrderExecutedEvent(event);
    }

    // The shared topic also delivers decisions that Portfolio has already made.
    @KafkaHandler(isDefault = true)
    public void ignoreOtherEvents(Object event) {
    }
}
