package com.bakeflow.catalog;

/** Product facts of a variant used by inventory and production (catalog-api.md §9). */
public record VariantInfo(
        long variantId,
        long productId,
        String sku,
        String productName,
        String variantName,
        int defaultShelfLifeHours,
        StorageType storageType,
        FoodType foodType,
        boolean active) {}
