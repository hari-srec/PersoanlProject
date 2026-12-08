package com.bakeflow.inventory;

/**
 * Permission codes of the inventory module (ADR-036, permission-matrix.md §7, OQ-60). Seeded by
 * {@code V202612081125__inventory_seed_permissions}. Both are branch-scoped.
 */
public final class InventoryPermissions {

    /** Branch stock totals, batches, expiring list, movement history. */
    public static final String INVENTORY_BATCH_VIEW = "INVENTORY_BATCH_VIEW";

    /** Receive stock into a new batch (FR-BR-05). */
    public static final String INVENTORY_STOCK_RECEIVE = "INVENTORY_STOCK_RECEIVE";

    private InventoryPermissions() {}
}
