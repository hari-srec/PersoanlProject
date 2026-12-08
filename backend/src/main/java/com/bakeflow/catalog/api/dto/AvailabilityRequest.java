package com.bakeflow.catalog.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import org.jspecify.annotations.Nullable;

/**
 * Branch availability of a variant (catalog-api.md §7). {@code version} is {@code null} for the first setting and the
 * row's version afterwards.
 */
public record AvailabilityRequest(
        @NotNull Boolean availablePos,
        @NotNull Boolean availableOnline,
        @NotNull @Min(0) @Max(100_000) Integer lowStockThreshold,
        @PositiveOrZero @Nullable Long version) {}
