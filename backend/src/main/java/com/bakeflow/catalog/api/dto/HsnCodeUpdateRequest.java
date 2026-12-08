package com.bakeflow.catalog.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Null;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/** Description only; HSN codes are immutable. */
public record HsnCodeUpdateRequest(
        @Null(message = "cannot be changed") @Nullable String code,
        @NotBlank @Size(max = 200) String description,
        @NotNull @PositiveOrZero Long version) {}
