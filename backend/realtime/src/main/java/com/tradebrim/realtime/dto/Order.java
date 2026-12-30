package com.tradebrim.realtime.dto;

import com.tradebrim.realtime.enums.OrderSide;
import com.tradebrim.realtime.enums.OrderState;
import com.tradebrim.realtime.enums.OrderType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigInteger;
import java.util.UUID;

public record Order(
    @NotNull
    UUID id,

    @NotNull
    UUID userId,

    @NotNull
    UUID portfolioId,

    @Positive
    @NotNull
    BigInteger quantity,

    @NotNull
    String asset,

    @NotNull
    OrderSide side,

    @NotNull
    OrderType type,

    @NotNull
    OrderState state
) {
}
