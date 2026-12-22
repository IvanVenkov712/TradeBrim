package ivan.tradebrim.portfolio.service;

import ivan.tradebrim.portfolio.dto.PriceRecord;
import ivan.tradebrim.portfolio.exception.PriceOlderException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Map;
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

    public PriceRecord getPriceRecord(String asset) {
        return prices.get(asset);
    }

    public void updatePrice(PriceRecord priceRecord) {
        if (priceRecord.price().compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Price cannot be negative");
        }
        prices.compute(
            priceRecord.asset(),
            (key, value) -> {
                if (!(value == null || priceRecord.timestamp().isAfter(value.timestamp()))) {
                    throw new PriceOlderException(
                        "Trying to update with older price for asset " + priceRecord.asset());
                }
                return priceRecord;
            }
        );
    }
}
