package com.bakeflow.catalog.api.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Null;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/** Name and order; the SKU is immutable. */
public record VariantUpdateRequest(
        @Null(message = "cannot be changed") @Nullable String sku,
        @NotBlank @Size(max = 100) String name,
        @NotNull @Min(0) Integer displayOrder,
        @NotNull @PositiveOrZero Long version) {}
