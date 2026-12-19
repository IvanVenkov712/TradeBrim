package ivan.tradebrim.portfolio.messaging.handlers;

import ivan.tradebrim.portfolio.dto.PriceRecord;
import ivan.tradebrim.portfolio.messaging.events.PriceUpdatedEvent;
import ivan.tradebrim.portfolio.services.PricesService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class MarketDataHandler {
    private final PricesService pricesService;

    @KafkaListener(
        topics = "market-data",
        groupId = "order-execution-service",
        properties = {
            "spring.json.use.type.headers=false",
            "spring.json.value.default.type=ivan.tradebrim.portfolio.messaging.events.PriceUpdatedEvent"
        }
    )
    public void handlePriceUpdate(PriceUpdatedEvent event) {
        pricesService.updatePrice(
            new PriceRecord(
                event.asset(),
                event.price(),
                event.timestamp()
            )
        );
    }
}
