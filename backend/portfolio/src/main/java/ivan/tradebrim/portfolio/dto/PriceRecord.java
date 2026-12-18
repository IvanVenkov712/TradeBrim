package ivan.tradebrim.portfolio.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PriceRecord(
    String asset,
    BigDecimal price,
    LocalDateTime timestamp
){}
