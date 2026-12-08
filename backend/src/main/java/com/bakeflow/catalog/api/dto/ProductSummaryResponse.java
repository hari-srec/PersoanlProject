package com.bakeflow.catalog.api.dto;

import com.bakeflow.catalog.FoodType;
import org.jspecify.annotations.Nullable;

/** List item of {@code GET /products}. */
public record ProductSummaryResponse(
        long id,
        String name,
        Ref category,
        FoodType foodType,
        boolean active,
        int variantCount,
        @Nullable String mainImageUrl) {}
