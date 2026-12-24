package com.tradebrim.portfolio.dto;

import com.tradebrim.portfolio.domain.Portfolio;

import java.math.BigDecimal;
import java.util.UUID;

public record PortfolioResponse(
    UUID id,
    UUID userId,
    String name,
    BigDecimal cash,
    BigDecimal reservedCash
) {
    public static PortfolioResponse of(Portfolio portfolio) {
        return new PortfolioResponse(
            portfolio.getId(),
            portfolio.getUserId(),
            portfolio.getName(),
            portfolio.getCash(),
            portfolio.getReservedCash()
        );
    }
}
