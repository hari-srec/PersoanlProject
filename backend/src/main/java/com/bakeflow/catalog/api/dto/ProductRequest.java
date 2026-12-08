package com.bakeflow.catalog.api.dto;

import com.bakeflow.catalog.FoodType;
import com.bakeflow.catalog.StorageType;
import com.bakeflow.catalog.domain.Allergen;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Create (with {@code variants}, at least one; {@code version} absent) or update ({@code version} required,
 * {@code variants} absent) a product (catalog-api.md §5).
 */
public record ProductRequest(
        @NotBlank @Size(max = 150) String name,
        @Size(max = 2000) @Nullable String description,
        @NotNull Long categoryId,
        @NotNull Long hsnCodeId,
        @NotNull FoodType foodType,
        @NotNull StorageType storageType,
        @NotNull @Min(1) @Max(8760) Integer defaultShelfLifeHours,
        @Nullable List<@NotNull Allergen> allergens,
        @Size(max = 20) @Nullable List<@NotNull @Valid VariantCreateRequest> variants,
        @PositiveOrZero @Nullable Long version) {}
