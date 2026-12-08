package com.bakeflow.catalog.api.dto;

import com.bakeflow.catalog.FoodType;
import com.bakeflow.catalog.StorageType;
import com.bakeflow.catalog.domain.Allergen;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** A product with its variants and images (catalog-api.md §5). No cost data (ADR-057). */
public record ProductResponse(
        Long id,
        String name,
        @Nullable String description,
        Ref category,
        Ref hsnCode,
        FoodType foodType,
        StorageType storageType,
        int defaultShelfLifeHours,
        List<Allergen> allergens,
        boolean active,
        List<VariantResponse> variants,
        List<ImageResponse> images,
        long version,
        Instant createdAt,
        Instant updatedAt) {}
