package com.tradebrim.realtime.messaging.handler;

import com.tradebrim.realtime.messaging.event.PriceUpdatedEvent;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class MarketDataHandler {

    private final SimpMessagingTemplate messaging;

    @KafkaListener(
        topics = "market-data",
        groupId = "realtime-service-market-data",
        properties = {
            "spring.json.use.type.headers=false",
            "spring.json.value.default.type=com.tradebrim.realtime.messaging.event.PriceUpdatedEvent"
        }
    )
    public void handlePriceUpdate(
        @NotNull
        @Valid
        PriceUpdatedEvent event
    ) {
        messaging.convertAndSend(
            "/topic/prices/" + event.asset(), event
        );
    }
}