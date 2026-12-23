package ivan.tradebrim.portfolio.messaging.handler;

import ivan.tradebrim.portfolio.dto.PriceRecord;
import ivan.tradebrim.portfolio.messaging.event.PriceUpdatedEvent;
import ivan.tradebrim.portfolio.service.PricesService;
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
        groupId = "portfolio-service-market-data",
        properties = {
            "spring.json.use.type.headers=false",
            "spring.json.value.default.type=ivan.tradebrim.portfolio.messaging.event.PriceUpdatedEvent"
        }
    )
    public void handlePriceUpdate(
        @NotNull
        @Valid
        PriceUpdatedEvent event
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
