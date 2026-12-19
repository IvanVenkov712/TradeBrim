package ivan.tradebrim.portfolio.messaging.event;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PriceUpdatedEvent (
    String asset,
    BigDecimal price,
    LocalDateTime timestamp
) {
}
