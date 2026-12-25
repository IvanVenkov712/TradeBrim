package com.tradebrim.order.dto;

import com.tradebrim.order.enums.OrderSide;
import com.tradebrim.order.enums.OrderState;
import com.tradebrim.order.enums.OrderType;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.util.UUID;

public record OrderFilter(
    UUID orderId,
    UUID userId,
    BigInteger minQuantity,
    BigInteger maxQuantity,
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
