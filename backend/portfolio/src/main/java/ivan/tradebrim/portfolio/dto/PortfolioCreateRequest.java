package ivan.tradebrim.portfolio.dto;

import java.math.BigDecimal;

public record PortfolioCreateRequest (
    String name,
    BigDecimal initialCash
){
}
