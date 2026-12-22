package ivan.tradebrim.portfolio.dto;

import ivan.tradebrim.portfolio.enums.OrderSide;
import ivan.tradebrim.portfolio.enums.OrderType;
import ivan.tradebrim.portfolio.messaging.event.OrderExecutedEvent;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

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
    @PositiveOrZero
    BigInteger executionQuantity,

    @NotNull
    @PositiveOrZero
    BigDecimal executionPrice
) {
}
