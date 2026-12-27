package com.tradebrim.execution.dto;

import com.tradebrim.execution.enums.OrderSide;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.UUID;

public record Trade(
    @NotNull UUID tradeId,
    @NotNull UUID orderId,
    @NotNull UUID userId,
    @NotNull UUID portfolioId,
    @NotNull String asset,
    @NotNull OrderSide side,

    @NotNull
    @Positive
    BigInteger orderQuantity,

    @NotNull
    @Positive
    BigInteger executionQuantity,

    @NotNull
    @Positive
    BigDecimal executionPrice
) {
}
