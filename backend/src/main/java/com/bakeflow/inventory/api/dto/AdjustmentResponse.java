package com.bakeflow.inventory.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * One adjustment (inventory-api.md §9). {@code approvalReason}, {@code unitCost} and {@code valueAtCost} are filled
 * only for callers with {@code CATALOG_COST_VIEW} (ADR-057, ADR-066); otherwise always {@code null}.
 */
public record AdjustmentResponse(
        long id,
        long batchId,
        String batchNumber,
        long variantId,
        String sku,
        String productName,
        String variantName,
        String direction,
        int quantity,
        String reason,
        String comment,
        String status,
        boolean requiresApproval,
        @Nullable String requestedBy,
        @Nullable Instant createdAt,
        @Nullable Instant expiresAt,
        @Nullable String decidedBy,
        @Nullable Instant decidedAt,
        @Nullable String decisionComment,
        @Nullable Instant appliedAt,
        long version,
        @Nullable String approvalReason,
        @Nullable BigDecimal unitCost,
        @Nullable BigDecimal valueAtCost) {}
