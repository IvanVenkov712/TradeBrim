package ivan.tradebrim.portfolio.messaging.events;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PriceUpdatedEvent (
    String asset,
    BigDecimal price,
    LocalDateTime timestamp
) {
}
