package com.bakeflow.inventory.api.dto;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * One batch (inventory-api.md §3). {@code expired} and {@code sellableOnline} are derived from {@code expiresAt} at
 * the time of the response (ADR-013), not only from {@code status}.
 */
public record BatchResponse(
        long id,
        String batchNumber,
        long variantId,
        String sku,
        String productName,
        String variantName,
        String source,
        @Nullable String supplierLot,
        Instant manufacturedAt,
        Instant expiresAt,
        Quantities quantities,
        String status,
        boolean expired,
        boolean sellableOnline,
        long version,
        @Nullable Instant createdAt) {

    /** All quantity columns of the batch (whole units). */
    public record Quantities(
            int received, int available, int reserved, int sold, int wasted, int adjusted, int transferredOut) {}
}
