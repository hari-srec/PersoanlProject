package com.bakeflow.catalog.domain;

import com.bakeflow.shared.domain.BaseEntity;
import com.bakeflow.shared.domain.OrganizationOwned;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Objects;

/** Whether a branch sells a variant at the counter and online, and its low-stock threshold (FR-BR-02, ADR-058). */
@Entity
@Table(name = "branch_variant_availability")
public class BranchVariantAvailability extends BaseEntity implements OrganizationOwned {

    public static final int MAX_THRESHOLD = 100_000;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private Long organizationId;

    @Column(name = "branch_id", nullable = false, updatable = false)
    private Long branchId;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private Long variantId;

    @Column(name = "available_pos", nullable = false)
    private boolean availablePos;

    @Column(name = "available_online", nullable = false)
    private boolean availableOnline;

    @Column(name = "low_stock_threshold", nullable = false)
    private int lowStockThreshold;

    protected BranchVariantAvailability() {
        this.organizationId = 0L;
        this.branchId = 0L;
        this.variantId = 0L;
    }

    private BranchVariantAvailability(Long organizationId, Long branchId, Long variantId) {
        this.organizationId = Objects.requireNonNull(organizationId, "organizationId");
        this.branchId = Objects.requireNonNull(branchId, "branchId");
        this.variantId = Objects.requireNonNull(variantId, "variantId");
    }

    public static BranchVariantAvailability of(Long organizationId, Long branchId, Long variantId) {
        return new BranchVariantAvailability(organizationId, branchId, variantId);
    }

    /** Sets the flags; the caller has checked sellability when switching a channel on (ADR-058). */
    public void set(boolean availablePos, boolean availableOnline, int lowStockThreshold) {
        if (lowStockThreshold < 0 || lowStockThreshold > MAX_THRESHOLD) {
            throw new IllegalArgumentException("lowStockThreshold must be 0-" + MAX_THRESHOLD);
        }
        this.availablePos = availablePos;
        this.availableOnline = availableOnline;
        this.lowStockThreshold = lowStockThreshold;
    }

    @Override
    public Long getOrganizationId() {
        return organizationId;
    }

    public Long getBranchId() {
        return branchId;
    }

    public Long getVariantId() {
        return variantId;
    }

    public boolean isAvailablePos() {
        return availablePos;
    }

    public boolean isAvailableOnline() {
        return availableOnline;
    }

    public int getLowStockThreshold() {
        return lowStockThreshold;
    }
}
