package com.tradebrim.order.dto;

import com.tradebrim.order.domain.Order;
import com.tradebrim.order.enums.OrderRejectionReason;
import com.tradebrim.order.enums.OrderSide;
import com.tradebrim.order.enums.OrderState;
import com.tradebrim.order.enums.OrderType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigInteger;
import java.time.Instant;
import java.util.UUID;

public record OrderResponse (
    UUID id,
    UUID userId,
    UUID portfolioId,
    BigInteger quantity,
    String asset,
    OrderSide side,
    OrderType type,
    OrderState state,
    OrderRejectionReason rejectionReason,
    Instant createdAt,
    Instant updatedAt
) {
    public static OrderResponse of(Order order) {
        return new OrderResponse(
            order.getId(),
            order.getUserId(),
            order.getPortfolioId(),
            order.getQuantity(),
            order.getAsset(),
            order.getSide(),
            order.getType(),
            order.getState(),
            order.getRejectionReason(),
            order.getCreatedAt(),
            order.getUpdatedAt()
        );
    }
}
