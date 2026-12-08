package com.bakeflow.catalog.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** A new variant: SKU (upper case, immutable) and name, for example {@code CAKE-BF-500} "500 g". */
public record VariantCreateRequest(
        @NotBlank
        @Pattern(regexp = "^[A-Z0-9][A-Z0-9-]{1,39}$", message = "must be 2-40 upper-case letters, digits or '-'")
        String sku,

        @NotBlank @Size(max = 100) String name) {}
