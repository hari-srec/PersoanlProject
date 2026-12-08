package com.bakeflow.inventory.api.dto;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** Stock of one variant at a branch, totalled over its open batches (inventory-api.md §4). */
public record StockSummaryResponse(
        long variantId,
        String sku,
        String productName,
        String variantName,
        int sellableQuantity,
        int onlineSellableQuantity,
        int reservedQuantity,
        int expiredQuantity,
        int activeBatchCount,
        @Nullable Instant nextExpiresAt) {}
