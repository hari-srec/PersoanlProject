package com.bakeflow.inventory.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Block or unblock a batch with a reason (FR-BR-34); {@code version} is the batch version. */
public record BatchStatusRequest(
        @NotBlank @Size(min = 3, max = 500) String reason,
        @NotNull Long version) {}
