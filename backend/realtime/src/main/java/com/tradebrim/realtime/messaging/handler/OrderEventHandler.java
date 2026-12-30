package com.tradebrim.realtime.messaging.handler;

import com.tradebrim.realtime.messaging.event.OrderApprovedEvent;
import com.tradebrim.realtime.messaging.event.OrderCreatedEvent;
import com.tradebrim.realtime.messaging.event.OrderExecutedEvent;
import com.tradebrim.realtime.messaging.event.OrderRejectedEvent;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@KafkaListener(
    topics = "orders",
    groupId = "portfolio-service"
)
public class OrderEventHandler {
    private final SimpMessagingTemplate messaging;

    @KafkaHandler
    public void handleOrderCreatedEvent(
        @Valid
        @NotNull
        @Payload
        OrderCreatedEvent event
    ) {
        messaging.convertAndSendToUser(
            event.order().userId().toString(), "/queue/orders", event
        );
    }

    @KafkaHandler
    public void handleOrderExecutedEvent(
        @Valid
        @NotNull
        @Payload
        OrderExecutedEvent event
    ) {
        messaging.convertAndSendToUser(
            event.trade().userId().toString(), "/queue/orders", event
        );
    }

    @KafkaHandler
    public void handleOrderApprovedEvent(
        @Valid
        @NotNull
        @Payload
        OrderApprovedEvent event
    ) {
        messaging.convertAndSendToUser(
            event.order().userId().toString(), "/queue/orders", event
        );
    }

    @KafkaHandler
    public void handleOrderRejectedEvent(
        @Valid
        @NotNull
        @Payload
        OrderRejectedEvent event
    ) {
        messaging.convertAndSendToUser(
            event.order().userId().toString(), "/queue/orders", event
        );
    }

    @KafkaHandler(isDefault = true)
    public void ignoreOtherEvents(Object event) {
    }
}

