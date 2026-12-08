package com.bakeflow.inventory.domain;

import com.bakeflow.shared.domain.OrganizationOwned;
import com.bakeflow.shared.security.CurrentActor;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import org.hibernate.annotations.Immutable;
import org.jspecify.annotations.Nullable;

/**
 * One expired batch written off (ADR-067). Insert-only: the {@code EXPIRY_WRITE_OFF} ledger row references it, and
 * wastage reporting (3.13) attaches reasons and costs to it without changing it.
 */
@Entity
@Immutable
@Table(name = "expiry_write_off")
public class ExpiryWriteOff implements OrganizationOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @Column(name = "batch_id", nullable = false)
    private Long batchId;

    @Column(name = "variant_id", nullable = false)
    private Long variantId;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "created_by", nullable = false, length = 64)
    private String createdBy;

    @Column(name = "actor_role", length = 30)
    private @Nullable String actorRole;

    protected ExpiryWriteOff() {
        this.organizationId = 0L;
        this.branchId = 0L;
        this.batchId = 0L;
        this.variantId = 0L;
        this.createdAt = Instant.EPOCH;
        this.createdBy = "";
    }

    /** The write-off of {@code quantity} units of {@code batch} (before the batch change is applied). */
    public static ExpiryWriteOff of(InventoryBatch batch, int quantity, CurrentActor actor, Instant at) {
        if (quantity < 1) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        ExpiryWriteOff w = new ExpiryWriteOff();
        w.organizationId = batch.getOrganizationId();
        w.branchId = batch.getBranchId();
        w.batchId = Objects.requireNonNull(batch.getId(), "batch id");
        w.variantId = batch.getVariantId();
        w.quantity = quantity;
        w.createdAt = at;
        w.createdBy = actor.key();
        w.actorRole = actor.role();
        return w;
    }

    public @Nullable Long getId() {
        return id;
    }

    @Override
    public Long getOrganizationId() {
        return organizationId;
    }

    public Long getBranchId() {
        return branchId;
    }

    public Long getBatchId() {
        return batchId;
    }

    public Long getVariantId() {
        return variantId;
    }

    public int getQuantity() {
        return quantity;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public @Nullable String getActorRole() {
        return actorRole;
    }
}
