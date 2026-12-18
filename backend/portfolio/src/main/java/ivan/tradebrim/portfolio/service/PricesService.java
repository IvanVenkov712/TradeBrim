package ivan.tradebrim.portfolio.service;

import ivan.tradebrim.portfolio.domain.PriceRecord;
import ivan.tradebrim.portfolio.events.PriceUpdatedEvent;
import ivan.tradebrim.portfolio.exception.PriceNotFoundException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class PricesService {
    Map<String, PriceRecord> prices;

    protected PricesService(Map<String, PriceRecord> prices) {
        this.prices = prices;
    }

    public PricesService() {
        this.prices = new ConcurrentHashMap<>();
    }

    public PriceRecord getPrice(String symbol) {
        return Optional.ofNullable(prices.get(symbol))
            .orElseThrow(() -> new PriceNotFoundException(symbol));
    }

    @KafkaListener(
        topics = "market-data",
        groupId = "order-execution-service",
        properties = {
            "spring.json.use.type.headers=false",
            "spring.json.value.default.type=ivan.tradebrim.portfolio.events.PriceUpdatedEvent"
        }
    )
    public void handlePriceUpdate(PriceUpdatedEvent event) {
        prices.put(
            event.asset(),
            new PriceRecord(
                event.asset(),
                event.price(),
                event.timestamp()
            )
        );
    }
}
