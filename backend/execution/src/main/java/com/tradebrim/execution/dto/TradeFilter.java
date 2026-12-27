package com.tradebrim.execution.dto;

import com.tradebrim.execution.enums.OrderSide;
import com.tradebrim.execution.enums.OrderState;
import com.tradebrim.execution.enums.OrderType;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.util.UUID;

public record TradeFilter(
    UUID tradeId,
    UUID orderId,
    UUID portfolioId,
    BigInteger minQuantity,
    BigInteger maxQuantity,
    BigDecimal minPrice,
    BigDecimal maxPrice,
    String asset,
    OrderSide side,
    OrderType type,
    OrderState state,
    Instant createdAfter,
    Instant createdBefore,
    Instant updatedAfter,
    Instant updatedBefore
) {
}
