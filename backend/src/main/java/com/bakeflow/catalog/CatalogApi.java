package com.bakeflow.catalog;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Published read API of the catalog (ADR-060, catalog-api.md §9). Every method is scoped by organization: IDs of
 * another organization behave like unknown IDs. Never exposes costs except through {@link #standardCostAt}, which
 * is server-side only (ADR-057).
 */
public interface CatalogApi {

    /** Price at {@code at} and GST rate on the IST business date of {@code at}; empty for an unknown variant. */
    Optional<VariantPricing> pricingAt(long organizationId, long variantId, Instant at);

    /**
     * Whether the branch sells the variant through the channel at {@code at}: active product and variant, availability
     * switched on for the channel, a price and a GST rate in force (ADR-058).
     */
    boolean isSoldAt(long organizationId, long branchId, long variantId, SalesChannel channel, Instant at);

    Optional<VariantInfo> variantInfo(long organizationId, long variantId);

    /** {@link #variantInfo} for several variants in one look-up; unknown IDs are left out of the map. */
    Map<Long, VariantInfo> variantInfos(long organizationId, Collection<Long> variantIds);

    /** IDs of the variants switched on at the branch for POS or online (availability flags only), ascending. */
    List<Long> availableVariantIds(long organizationId, long branchId);

    /** Low-stock thresholds (> 0) of the variants switched on at the branch (FR-BR-12), by variant ID. */
    Map<Long, Integer> lowStockThresholds(long organizationId, long branchId);

    /** Standard unit cost in force at {@code at} (wastage, margins); never sent to clients without the permission. */
    Optional<BigDecimal> standardCostAt(long organizationId, long variantId, Instant at);
}
