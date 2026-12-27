package com.tradebrim.execution.messaging.handler;


import com.tradebrim.execution.messaging.event.OrderApprovedEvent;
import com.tradebrim.execution.service.OrderExecutionEventService;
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
    groupId = "execution-service"
)
public class OrderEventHandler {
    private final OrderExecutionEventService orderExecutionEventService;

    @KafkaHandler
    public void handleOrderApprovedEvent(
        @Valid
        @NotNull
        @Payload
        OrderApprovedEvent event
    ) {
        orderExecutionEventService.processOrderApprovedEvent(event);
    }

    // The shared topic also delivers decisions that Portfolio has already made.
    @KafkaHandler(isDefault = true)
    public void ignoreOtherEvents(Object event) {
    }
}


