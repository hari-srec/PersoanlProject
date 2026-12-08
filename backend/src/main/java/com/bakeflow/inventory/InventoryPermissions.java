package com.bakeflow.inventory;

/**
 * Permission codes of the inventory module (ADR-036, permission-matrix.md §7, OQ-60). Seeded by
 * {@code V202612081125__inventory_seed_permissions} (3.4) and {@code V202612081225__inventory_seed_36_permissions} (3.6).
 * All are branch-scoped.
 */
public final class InventoryPermissions {

    /** Branch stock totals, batches, expiring list, movement history. */
    public static final String INVENTORY_BATCH_VIEW = "INVENTORY_BATCH_VIEW";

    /** Receive stock into a new batch (FR-BR-05). */
    public static final String INVENTORY_STOCK_RECEIVE = "INVENTORY_STOCK_RECEIVE";

    /** Request stock adjustments and see own (3.6). */
    public static final String INVENTORY_ADJUSTMENT_RECORD = "INVENTORY_ADJUSTMENT_RECORD";

    /** Approve or reject others' pending adjustments; see all of the branch (3.6). */
    public static final String INVENTORY_ADJUSTMENT_APPROVE = "INVENTORY_ADJUSTMENT_APPROVE";

    /** Write off expired stock (3.6, OQ-64). */
    public static final String INVENTORY_EXPIRY_WRITE_OFF = "INVENTORY_EXPIRY_WRITE_OFF";

    /** Block and unblock batches (3.6, FR-BR-34). */
    public static final String INVENTORY_BATCH_BLOCK = "INVENTORY_BATCH_BLOCK";

    private InventoryPermissions() {}
}
