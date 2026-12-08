package com.bakeflow.catalog.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

/** Standard unit cost of a variant for a period (FR-ADM-08, AS-25); confidential (ADR-057). */
@Entity
@Table(name = "variant_cost")
public class VariantCost extends InstantPeriod {

    protected VariantCost() {
        // for JPA
    }

    private VariantCost(Long organizationId, Long variantId, BigDecimal amount, Instant effectiveFrom) {
        super(organizationId, variantId, amount, effectiveFrom);
        if (getAmount().signum() < 0) {
            throw new IllegalArgumentException("a standard cost must not be negative");
        }
    }

    public static VariantCost open(Long organizationId, Long variantId, BigDecimal amount, Instant effectiveFrom) {
        return new VariantCost(organizationId, variantId, amount, effectiveFrom);
    }
}
