package com.tradebrim.execution.messaging.event;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * A market data update ordered by its source timestamp for the given asset.
 *
 * @param asset the asset identifier
 * @param price the reported price per unit
 * @param timestamp the source timestamp used to order updates for the asset
 */
public record MarketPriceUpdatedEvent(
    @NotBlank String asset,
    @NotNull @PositiveOrZero BigDecimal price,
    @NotNull LocalDateTime timestamp
) {
}
