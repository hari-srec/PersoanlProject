package com.bakeflow.inventory.api.dto;

import com.bakeflow.inventory.domain.AdjustmentDirection;
import com.bakeflow.inventory.domain.AdjustmentReason;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Request a stock adjustment of one batch (inventory-api.md §9, ADR-066). */
public record AdjustmentRequest(
        @NotNull @Positive Long batchId,
        @NotNull AdjustmentDirection direction,
        @NotNull @Min(1) @Max(10_000) Integer quantity,
        @NotNull AdjustmentReason reason,
        @NotBlank @Size(min = 3, max = 500) String comment) {}
