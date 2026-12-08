package com.bakeflow.inventory.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Reject a pending adjustment; the reason is required. */
public record AdjustmentRejectRequest(
        @NotBlank @Size(min = 3, max = 500) String comment,
        @NotNull Long version) {}
