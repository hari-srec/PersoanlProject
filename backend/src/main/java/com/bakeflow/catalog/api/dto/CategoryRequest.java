package com.bakeflow.catalog.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/** Create ({@code version} absent) or update ({@code version} required, checked by the service) a category. */
public record CategoryRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 500) @Nullable String description,
        @PositiveOrZero @Nullable Long version) {}
