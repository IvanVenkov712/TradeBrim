package com.tradebrim.order.dto;

import com.tradebrim.order.domain.Order;
import com.tradebrim.order.enums.OrderSide;
import com.tradebrim.order.enums.OrderState;
import com.tradebrim.order.enums.OrderType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigInteger;
import java.util.UUID;

public record OrderDto(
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
    public static OrderDto of(Order order) {
        return new OrderDto(
            order.getId(),
            order.getUserId(),
            order.getPortfolioId(),
            order.getQuantity(),
            order.getAsset(),
            order.getSide(),
            order.getType(),
            order.getState()
        );
    }
}
