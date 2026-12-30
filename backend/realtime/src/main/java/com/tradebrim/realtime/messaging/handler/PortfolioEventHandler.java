package com.tradebrim.realtime.messaging.handler;

import com.tradebrim.realtime.messaging.event.OrderCreatedEvent;
import com.tradebrim.realtime.messaging.event.PortfolioCashShortfallDetectedEvent;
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
    topics = "portfolio-events",
    groupId = "realtime-service"
)
public class PortfolioEventHandler {
    private final SimpMessagingTemplate messaging;

    @KafkaHandler
    public void handlePortfolioCashShortfallDetectedEvent(
        @Valid
        @NotNull
        @Payload
        PortfolioCashShortfallDetectedEvent event
    ) {
        messaging.convertAndSendToUser(
            event.userId().toString(), "/queue/portfolio", event
        );
    }

}
