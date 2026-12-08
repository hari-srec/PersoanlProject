package com.bakeflow.inventory.domain;

import com.bakeflow.inventory.AllocationPurpose;
import com.bakeflow.inventory.AllocationStatus;
import com.bakeflow.inventory.ReleaseReason;
import com.bakeflow.shared.domain.BaseEntity;
import com.bakeflow.shared.domain.OrganizationOwned;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * One allocation (COUNTER sale) or reservation (ONLINE) per caller reference (ADR-065). The row is inserted with
 * {@code INSERT IGNORE} (idempotency), then loaded; only reservations change state afterwards.
 */
@Entity
@Table(name = "stock_allocation")
public class StockAllocation extends BaseEntity implements OrganizationOwned {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private Long organizationId;

    @Column(name = "branch_id", nullable = false, updatable = false)
    private Long branchId;

    @Enumerated(EnumType.STRING)
    @Column(name = "purpose", nullable = false, updatable = false, length = 10)
    private AllocationPurpose purpose;

    @Column(name = "reference_type", nullable = false, updatable = false, length = 30)
    private String referenceType;

    @Column(name = "reference_id", nullable = false, updatable = false, length = 64)
    private String referenceId;

    @Column(name = "request_hash", nullable = false, updatable = false, length = 64, columnDefinition = "char(64)")
    private String requestHash;

    @Column(name = "total_quantity", nullable = false, updatable = false)
    private int totalQuantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private AllocationStatus status;

    @Column(name = "expires_at")
    private @Nullable Instant expiresAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "release_reason", length = 20)
    private @Nullable ReleaseReason releaseReason;

    @Column(name = "closed_at")
    private @Nullable Instant closedAt;

    protected StockAllocation() {
        this.organizationId = 0L;
        this.branchId = 0L;
        this.purpose = AllocationPurpose.COUNTER;
        this.referenceType = "";
        this.referenceId = "";
        this.requestHash = "";
        this.status = AllocationStatus.SOLD;
    }

    /** The initial status for a purpose: COUNTER is sold at once, ONLINE is reserved. */
    public static AllocationStatus initialStatus(AllocationPurpose purpose) {
        return purpose == AllocationPurpose.COUNTER ? AllocationStatus.SOLD : AllocationStatus.RESERVED;
    }

    /** An ONLINE reservation that is still {@code RESERVED} and not yet expired at {@code now}. */
    public boolean isActiveReservationAt(Instant now) {
        return status == AllocationStatus.RESERVED && expiresAt != null && expiresAt.isAfter(now);
    }

    /** {@code RESERVED → RELEASED}; the caller returns the units to available in the same transaction. */
    public void release(ReleaseReason reason, Instant now) {
        requireReserved();
        this.status = AllocationStatus.RELEASED;
        this.releaseReason = Objects.requireNonNull(reason, "reason");
        this.closedAt = now;
    }

    /** {@code RESERVED → CONSUMED}; the caller checked expiry and turns reserved units into sold units. */
    public void consume(Instant now) {
        requireReserved();
        this.status = AllocationStatus.CONSUMED;
        this.closedAt = now;
    }

    /** Moves the reservation expiry later (AS-38); the caller checked that the reservation is still active. */
    public void extendTo(Instant until) {
        requireReserved();
        if (expiresAt == null || !until.isAfter(expiresAt)) {
            throw new IllegalArgumentException("a reservation can only be extended to a later time");
        }
        this.expiresAt = until;
    }

    private void requireReserved() {
        if (status != AllocationStatus.RESERVED) {
            throw new IllegalStateException("allocation " + getId() + " is " + status + ", not RESERVED");
        }
    }

    @Override
    public Long getOrganizationId() {
        return organizationId;
    }

    public Long getBranchId() {
        return branchId;
    }

    public AllocationPurpose getPurpose() {
        return purpose;
    }

    public String getReferenceType() {
        return referenceType;
    }

    public String getReferenceId() {
        return referenceId;
    }

    public String getRequestHash() {
        return requestHash;
    }

    /** Units of all lines together (ADR-065): the check for the unlocked item read. */
    public int getTotalQuantity() {
        return totalQuantity;
    }

    public AllocationStatus getStatus() {
        return status;
    }

    public @Nullable Instant getExpiresAt() {
        return expiresAt;
    }

    public @Nullable ReleaseReason getReleaseReason() {
        return releaseReason;
    }

    public @Nullable Instant getClosedAt() {
        return closedAt;
    }
}
