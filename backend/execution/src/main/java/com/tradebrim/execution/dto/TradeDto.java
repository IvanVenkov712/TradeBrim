package com.tradebrim.execution.dto;

import com.tradebrim.execution.domain.ApprovedOrder;
import com.tradebrim.execution.domain.Trade;
import com.tradebrim.execution.enums.OrderSide;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.UUID;

public record TradeDto(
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
    public static TradeDto of(Trade trade) {
        ApprovedOrder order = trade.getOrder();

        return new TradeDto(
            trade.getId(),
            order.getId(),
            order.getUserId(),
            order.getPortfolioId(),
            order.getAsset(),
            order.getSide(),
            order.getQuantity(),
            trade.getExecutionQuantity(),
            trade.getExecutionPrice()
        );
    }
}
