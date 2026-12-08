package com.bakeflow.inventory.api.dto;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** One ledger row (inventory-api.md §5). */
public record MovementResponse(
        long id,
        Instant createdAt,
        String type,
        long batchId,
        String batchNumber,
        long variantId,
        String sku,
        String productName,
        String variantName,
        int quantity,
        int availableDelta,
        int reservedDelta,
        int availableAfter,
        int reservedAfter,
        String referenceType,
        String referenceId,
        String actor,
        @Nullable String actorRole) {}
