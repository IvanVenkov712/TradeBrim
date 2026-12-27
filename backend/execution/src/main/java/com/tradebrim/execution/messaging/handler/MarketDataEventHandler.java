package com.tradebrim.execution.messaging.handler;

import com.tradebrim.execution.dto.PriceRecord;
import com.tradebrim.execution.messaging.event.MarketPriceUpdatedEvent;
import com.tradebrim.execution.service.PricesService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class MarketDataEventHandler {
    private final PricesService pricesService;

    @KafkaListener(
        topics = "market-data",
        groupId = "execution-service-market-data",
        properties = {
            "spring.json.use.type.headers=false",
            "spring.json.value.default.type=com.tradebrim.execution.messaging.event.MarketPriceUpdatedEvent"
        }
    )
    public void handlePriceUpdate(
        @NotNull
        @Valid
        MarketPriceUpdatedEvent event
    ) {
        pricesService.updatePrice(
            new PriceRecord(
                event.asset(),
                event.price(),
                event.timestamp()
            )
        );
    }
}
