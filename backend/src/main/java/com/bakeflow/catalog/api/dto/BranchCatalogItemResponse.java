package com.bakeflow.catalog.api.dto;

import com.bakeflow.catalog.FoodType;
import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/**
 * One active variant in a branch's catalog with its availability (catalog-api.md §7). {@code sellable}: current price
 * and current GST rate exist (ADR-058). {@code version} is {@code null} while the branch has never set it. No costs. {@code defaultShelfLifeHours} lets the stock receipt form suggest an expiry (3.4).
 */
public record BranchCatalogItemResponse(
        long variantId,
        String sku,
        long productId,
        String productName,
        String variantName,
        long categoryId,
        String categoryName,
        FoodType foodType,
        int defaultShelfLifeHours,
        @Nullable BigDecimal currentPrice,
        boolean sellable,
        boolean availablePos,
        boolean availableOnline,
        int lowStockThreshold,
        @Nullable Long version) {}
