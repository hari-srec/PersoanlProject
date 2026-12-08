package com.bakeflow.catalog;

/**
 * Permission codes of the catalog module (ADR-036, permission-matrix.md §6, OQ-53). Seeded by
 * {@code V202612081050__catalog_seed_permissions}.
 */
public final class CatalogPermissions {

    /** Categories, HSN codes, GST rates, products, variants, prices (never costs). */
    public static final String CATALOG_VIEW = "CATALOG_VIEW";

    /** Categories, products, variants, images. */
    public static final String CATALOG_MANAGE = "CATALOG_MANAGE";

    /** HSN codes and GST rates. */
    public static final String CATALOG_TAX_MANAGE = "CATALOG_TAX_MANAGE";

    /** Selling prices. */
    public static final String CATALOG_PRICE_MANAGE = "CATALOG_PRICE_MANAGE";

    /** Read standard unit costs (confidential, ADR-057). */
    public static final String CATALOG_COST_VIEW = "CATALOG_COST_VIEW";

    /** Schedule and cancel standard unit costs. */
    public static final String CATALOG_COST_MANAGE = "CATALOG_COST_MANAGE";

    /** Branch catalog, branch-scoped read. */
    public static final String CATALOG_AVAILABILITY_VIEW = "CATALOG_AVAILABILITY_VIEW";

    /** Branch availability and thresholds, branch-scoped write. */
    public static final String CATALOG_AVAILABILITY_MANAGE = "CATALOG_AVAILABILITY_MANAGE";

    private CatalogPermissions() {}
}
