/**
 * Inventory (modules 3.4 + 3.5): batches per branch and variant, the append-only stock movement ledger, stock
 * receipt, stock views and FEFO allocation with reservations. The root package is the published interface
 * ({@code InventoryPermissions}, {@code InventoryApi} and its records); sub-packages are internal.
 */
@ApplicationModule(displayName = "Inventory")
@NullMarked
package com.bakeflow.inventory;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
