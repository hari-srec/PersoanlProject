package com.bakeflow.catalog.api.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** A new standard unit cost: {@code >= 0}; {@code effectiveFrom} null = now. */
public record CostRequest(
        @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2)
        BigDecimal amount,

        @Nullable Instant effectiveFrom) {}
