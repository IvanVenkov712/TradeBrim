package ivan.tradebrim.portfolio.service;

import ivan.tradebrim.portfolio.dto.PriceRecord;
import ivan.tradebrim.portfolio.repository.MarketPriceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PricesService {
    private final MarketPriceRepository marketPriceRepository;

    public Optional<BigDecimal> findUsablePrice(String asset) {
        return marketPriceRepository.findPrice(asset).filter(price -> price.signum() > 0);
    }

    @Transactional
    public void updatePrice(PriceRecord priceRecord) {
        if (priceRecord.price().signum() < 0) {
            throw new IllegalArgumentException("Price cannot be negative");
        }
        LocalDateTime timestamp = priceRecord.timestamp();
        // Encode the event's local timestamp with a fixed offset to preserve its nanosecond order.
        BigDecimal eventTime = BigDecimal.valueOf(timestamp.toEpochSecond(ZoneOffset.UTC))
            .add(BigDecimal.valueOf(timestamp.getNano(), 9));
        marketPriceRepository.upsertIfNewer(priceRecord.asset(), priceRecord.price(), eventTime);
    }
}
