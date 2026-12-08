package com.bakeflow.inventory.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * Receive stock into a new batch (inventory-api.md §3). {@code expiresAt} {@code null} = manufactured time + the
 * variant's default shelf life.
 */
public record ReceiptRequest(
        @NotNull @Positive Long variantId,
        @NotNull @Min(1) @Max(100_000) Integer quantity,
        @NotNull Instant manufacturedAt,
        @Nullable Instant expiresAt,

        @Nullable
        @Pattern(
                regexp = "^[A-Za-z0-9][A-Za-z0-9 ./_-]{0,59}$",
                message = "must be 1-60 letters, digits, spaces or . / _ -")
        String supplierLot) {}
