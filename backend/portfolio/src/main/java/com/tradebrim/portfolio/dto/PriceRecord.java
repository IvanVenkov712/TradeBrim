package com.tradebrim.portfolio.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.Instant;

public record PriceRecord(
    @NotNull
    String asset,

    @NotNull
    @Positive
    BigDecimal price,

    @NotNull
    Instant timestamp
){}
