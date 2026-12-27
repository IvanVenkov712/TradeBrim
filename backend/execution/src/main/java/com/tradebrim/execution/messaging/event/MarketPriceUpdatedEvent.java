package com.tradebrim.execution.messaging.event;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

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
    @NotNull Instant timestamp
) {
    private static final DateTimeFormatter TIMESTAMP_FORMAT =
        DateTimeFormatter.ISO_DATE_TIME.withZone(ZoneOffset.UTC);

    @JsonCreator
    public static MarketPriceUpdatedEvent fromJson(
        @JsonProperty("asset") String asset,
        @JsonProperty("price") BigDecimal price,
        @JsonProperty("timestamp") String timestamp
    ) {
        return new MarketPriceUpdatedEvent(
            asset, price, timestamp == null ? null : TIMESTAMP_FORMAT.parse(timestamp, Instant::from)
        );
    }
}
