package com.bakeflow.catalog.api.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** A new GST-inclusive selling price: {@code > 0}, paise allowed (OQ-54); {@code effectiveFrom} null = now. */
public record PriceRequest(
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 10, fraction = 2)
        BigDecimal amount,

        @Nullable Instant effectiveFrom) {}
