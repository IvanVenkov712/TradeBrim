package ivan.tradebrim.portfolio.events.handlers;

import ivan.tradebrim.portfolio.domain.PriceRecord;
import ivan.tradebrim.portfolio.events.PriceUpdatedEvent;
import ivan.tradebrim.portfolio.service.PricesService;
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
            "spring.json.value.default.type=ivan.tradebrim.portfolio.events.PriceUpdatedEvent"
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
