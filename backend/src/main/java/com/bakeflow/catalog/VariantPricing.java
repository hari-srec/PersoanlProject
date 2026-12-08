package com.bakeflow.catalog;

import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/**
 * Price and tax of a variant at an instant (catalog-api.md §9): the GST-inclusive {@code unitPrice} in force at
 * that instant and the GST {@code gstRate} (total percent) of its HSN code on the IST business date of that instant.
 * Either may be {@code null} when none is defined for that moment.
 */
public record VariantPricing(
        long variantId,
        String sku,
        String productName,
        String variantName,
        @Nullable BigDecimal unitPrice,
        @Nullable BigDecimal gstRate,
        String hsnCode,
        boolean active) {

    /** Billable: active, with a price and a GST rate. */
    public boolean billable() {
        return active && unitPrice != null && gstRate != null;
    }
}
