package com.bakeflow.inventory.api.dto;

import java.time.Instant;

/** One expired batch written off (no values, ADR-067). */
public record WriteOffResponse(
        long id,
        long batchId,
        String batchNumber,
        long variantId,
        String sku,
        String productName,
        String variantName,
        int quantity,
        Instant createdAt) {}
