package ivan.tradebrim.portfolio.messaging.event;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * A market data update ordered by its source timestamp for the given asset.
 *
 * @param asset the asset identifier
 * @param price the reported price per unit
 * @param timestamp the source timestamp used to order updates for the asset
 */
public record PriceUpdatedEvent (
    String asset,
    BigDecimal price,
    LocalDateTime timestamp
) {
}
