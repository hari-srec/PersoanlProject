package com.bakeflow.inventory.api.dto;

import java.util.List;

/** Inventory alerts of a branch, computed on read (inventory-api.md §12, ADR-068). No costs or values. */
public record AlertsResponse(
        List<BatchResponse> nearExpiry,
        List<BatchResponse> expired,
        List<LowStockAlert> lowStock,
        List<BatchResponse> blocked,
        List<AdjustmentResponse> pendingAdjustments,
        int nearExpiryHours) {}
