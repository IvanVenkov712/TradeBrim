package ivan.tradebrim.portfolio.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PriceRecord(
    String asset,
    BigDecimal price,
    LocalDateTime timestamp
){}
