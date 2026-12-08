package com.bakeflow.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * GST-inclusive selling price of a variant for a period (FR-ADM-06, OQ-01); never changed by discounts (ADR-014).
 * {@code branchId} is reserved for branch overrides (OQ-07) and always {@code null} for now (ADR-061).
 */
@Entity
@Table(name = "variant_price")
public class VariantPrice extends InstantPeriod {

    @Column(name = "branch_id", updatable = false)
    private @Nullable Long branchId;

    protected VariantPrice() {
        // for JPA
    }

    private VariantPrice(Long organizationId, Long variantId, BigDecimal amount, Instant effectiveFrom) {
        super(organizationId, variantId, amount, effectiveFrom);
        if (getAmount().signum() <= 0) {
            throw new IllegalArgumentException("a selling price must be greater than 0");
        }
    }

    public static VariantPrice open(Long organizationId, Long variantId, BigDecimal amount, Instant effectiveFrom) {
        return new VariantPrice(organizationId, variantId, amount, effectiveFrom);
    }

    public @Nullable Long getBranchId() {
        return branchId;
    }
}
