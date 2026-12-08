package com.bakeflow.inventory.api.dto;

/** A variant whose sellable quantity is below the branch's low-stock threshold (FR-BR-12). */
public record LowStockAlert(
        long variantId, String sku, String productName, String variantName, int sellableQuantity, int threshold) {}
