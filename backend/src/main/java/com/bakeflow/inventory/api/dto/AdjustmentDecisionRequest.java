package com.bakeflow.inventory.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/** Approve or cancel a pending adjustment; {@code version} guards against a concurrent change. */
public record AdjustmentDecisionRequest(
        @Nullable @Size(max = 500) String comment, @NotNull Long version) {}
