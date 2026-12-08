package com.bakeflow.catalog.api.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/** A new HSN code with its first GST rate (catalog-api.md §4). */
public record HsnCodeCreateRequest(
        @NotBlank @Pattern(regexp = "^([0-9]{4}|[0-9]{6}|[0-9]{8})$", message = "must be 4, 6 or 8 digits")
        String code,

        @NotBlank @Size(max = 200) String description,

        @NotNull @DecimalMin("0.00") @DecimalMax(value = "100", inclusive = false) @Digits(integer = 2, fraction = 2)
        BigDecimal rate,

        @NotNull LocalDate effectiveFrom) {}
