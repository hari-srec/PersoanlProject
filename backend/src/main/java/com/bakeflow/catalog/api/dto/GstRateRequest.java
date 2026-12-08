package com.bakeflow.catalog.api.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

/** A new GST rate from an IST date (today or later, ADR-056). */
public record GstRateRequest(
        @NotNull @DecimalMin("0.00") @DecimalMax(value = "100", inclusive = false) @Digits(integer = 2, fraction = 2)
        BigDecimal rate,

        @NotNull LocalDate effectiveFrom) {}
