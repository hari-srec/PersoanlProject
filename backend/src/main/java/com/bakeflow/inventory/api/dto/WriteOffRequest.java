package com.bakeflow.inventory.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Write off the available units of these expired batches (inventory-api.md §10). */
public record WriteOffRequest(
        @NotNull @Size(min = 1, max = 100) List<@NotNull @Positive Long> batchIds) {}
