package com.bakeflow.inventory;

import com.bakeflow.catalog.CatalogItSupport;
import com.bakeflow.catalog.TestCatalog;
import com.bakeflow.organization.BranchWorld;
import org.springframework.beans.factory.annotation.Autowired;

/** Shared wiring for inventory integration tests (subclasses add {@link InventoryIntegrationTest}). */
public abstract class InventoryItSupport extends CatalogItSupport {

    @Autowired
    protected TestStock stock;

    @Autowired
    protected InventoryApi inventory;

    /** A priced, taxed variant switched on at T. Nagar (and Anna Nagar) of the world. */
    protected TestCatalog.Item stockedItem(BranchWorld world, String name) {
        TestCatalog.Item item = catalog.item(world.organizationId, name, true);
        stock.stockAt(world.organizationId, world.tng.getId(), item.variant().getId());
        stock.stockAt(world.organizationId, world.ann.getId(), item.variant().getId());
        return item;
    }
}
