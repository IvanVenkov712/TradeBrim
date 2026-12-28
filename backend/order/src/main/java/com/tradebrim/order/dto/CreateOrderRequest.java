package com.tradebrim.order.dto;

import com.tradebrim.order.domain.Order;
import com.tradebrim.order.enums.OrderSide;
import com.tradebrim.order.enums.OrderState;
import com.tradebrim.order.enums.OrderType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigInteger;
import java.util.UUID;

public record CreateOrderRequest(
    @NotNull
    UUID portfolioId,

    @Positive
    @NotNull
    BigInteger quantity,

    @NotNull
    @Size(min = 1, max = 255)
    @NotBlank
    String asset,

    @NotNull
    OrderSide side,

    @NotNull
    OrderType type

) {
    public Order toOrder(UUID userId) {
        return new Order(
            userId,
            portfolioId,
            quantity,
            asset,
            side,
            type,
            OrderState.PENDING_APPROVAL
        );
    }
}
