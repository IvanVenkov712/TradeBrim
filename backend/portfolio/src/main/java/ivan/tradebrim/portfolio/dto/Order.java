package ivan.tradebrim.portfolio.dto;

import ivan.tradebrim.portfolio.enums.OrderSide;
import ivan.tradebrim.portfolio.enums.OrderState;
import ivan.tradebrim.portfolio.enums.OrderType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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
