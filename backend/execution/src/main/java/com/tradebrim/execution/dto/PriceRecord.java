package com.tradebrim.execution.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.time.Instant;

public record PriceRecord(
    @NotNull
    String asset,

    @NotNull
    @PositiveOrZero
    BigDecimal price,

    @NotNull
    Instant timestamp
){}
