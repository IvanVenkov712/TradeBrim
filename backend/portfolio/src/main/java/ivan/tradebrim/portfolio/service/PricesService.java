package ivan.tradebrim.portfolio.service;

import ivan.tradebrim.portfolio.domain.PriceRecord;
import ivan.tradebrim.portfolio.exception.PriceNotFoundException;
import ivan.tradebrim.portfolio.exception.PriceOlderException;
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

    public PriceRecord getPrice(String asset) {
        return Optional.ofNullable(prices.get(asset))
            .orElseThrow(() -> new PriceNotFoundException("No price price found for asset " + asset));
    }

    public void updatePrice(PriceRecord priceRecord) {
        prices.compute(
            priceRecord.asset(),
            (key, value) -> {
                if (value != null && priceRecord.timestamp().isAfter(value.timestamp())) {
                    throw new PriceOlderException(
                        "Trying to update with older price for asset " + priceRecord.asset());
                }
                return priceRecord;
            }
        );
    }
}
