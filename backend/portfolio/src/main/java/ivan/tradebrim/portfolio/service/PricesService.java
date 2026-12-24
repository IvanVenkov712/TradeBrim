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

/**
 * Maintains the latest market price per asset for portfolio order approval.
 */
@Service
@RequiredArgsConstructor
public class PricesService {
    private final MarketPriceRepository marketPriceRepository;

    /**
     * Looks up a positive stored price for BUY approval. Price age is unrestricted.
     *
     * @param asset the asset identifier
     * @return the stored price if positive, or an empty result if absent or non-positive
     */
    public Optional<BigDecimal> findUsablePrice(String asset) {
        return marketPriceRepository.findPrice(asset).filter(price -> price.signum() > 0);
    }

    /**
     * Stores an asset's first price or replaces it only when the event timestamp is strictly
     * newer. Timestamp comparisons retain nanosecond precision.
     *
     * @param priceRecord the price and its source timestamp
     * @throws IllegalArgumentException if the price is negative
     */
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
