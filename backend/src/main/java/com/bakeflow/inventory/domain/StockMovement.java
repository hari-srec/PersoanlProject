package com.bakeflow.inventory.domain;

import com.bakeflow.inventory.StockReference;
import com.bakeflow.shared.domain.OrganizationOwned;
import com.bakeflow.shared.security.CurrentActor;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import org.hibernate.annotations.Immutable;
import org.jspecify.annotations.Nullable;

/**
 * One row of the append-only stock movement ledger (ADR-015, ADR-063). {@link Immutable} and without setters; the
 * repository offers no update or delete (checked by ArchUnit). Deltas follow the {@link MovementKind} pattern; the
 * {@code *_after} values are the batch's quantities after the change.
 */
@Entity
@Immutable
@Table(name = "stock_movement")
public class StockMovement implements OrganizationOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @Column(name = "variant_id", nullable = false)
    private Long variantId;

    @Column(name = "batch_id", nullable = false)
    private Long batchId;

    @Enumerated(EnumType.STRING)
    @Column(name = "movement_type", nullable = false, length = 30)
    private MovementKind type;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "received_delta", nullable = false)
    private int receivedDelta;

    @Column(name = "available_delta", nullable = false)
    private int availableDelta;

    @Column(name = "reserved_delta", nullable = false)
    private int reservedDelta;

    @Column(name = "sold_delta", nullable = false)
    private int soldDelta;

    @Column(name = "wasted_delta", nullable = false)
    private int wastedDelta;

    @Column(name = "adjusted_delta", nullable = false)
    private int adjustedDelta;

    @Column(name = "transferred_out_delta", nullable = false)
    private int transferredOutDelta;

    @Column(name = "available_after", nullable = false)
    private int availableAfter;

    @Column(name = "reserved_after", nullable = false)
    private int reservedAfter;

    @Column(name = "reference_type", nullable = false, length = 30)
    private String referenceType;

    @Column(name = "reference_id", nullable = false, length = 64)
    private String referenceId;

    @Column(name = "correlation_id", length = 64)
    private @Nullable String correlationId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "created_by", nullable = false, length = 64)
    private String createdBy;

    @Column(name = "actor_role", length = 30)
    private @Nullable String actorRole;

    protected StockMovement() {
        this.organizationId = 0L;
        this.branchId = 0L;
        this.variantId = 0L;
        this.batchId = 0L;
        this.type = MovementKind.RECEIPT_IN;
        this.referenceType = "";
        this.referenceId = "";
        this.createdAt = Instant.EPOCH;
        this.createdBy = "";
    }

    private StockMovement(
            InventoryBatch batch,
            MovementKind type,
            int quantity,
            StockReference reference,
            CurrentActor actor,
            @Nullable String correlationId,
            Instant at) {
        if (quantity < 1) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        this.organizationId = batch.getOrganizationId();
        this.branchId = batch.getBranchId();
        this.variantId = batch.getVariantId();
        this.batchId = Objects.requireNonNull(batch.getId(), "batch must be saved first");
        this.type = type;
        this.quantity = quantity;
        this.receivedDelta = type.received() * quantity;
        this.availableDelta = type.available() * quantity;
        this.reservedDelta = type.reserved() * quantity;
        this.soldDelta = type.sold() * quantity;
        this.wastedDelta = type.wasted() * quantity;
        this.adjustedDelta = type.adjusted() * quantity;
        this.transferredOutDelta = type.transferredOut() * quantity;
        this.availableAfter = batch.getAvailable();
        this.reservedAfter = batch.getReserved();
        this.referenceType = reference.type();
        this.referenceId = reference.id();
        this.correlationId = correlationId;
        this.createdAt = Objects.requireNonNull(at, "at");
        this.createdBy = actor.key();
        this.actorRole = actor.role();
    }

    /** The ledger row for a change just applied to {@code batch} (or for its creation, for inbound kinds). */
    public static StockMovement of(
            InventoryBatch batch,
            MovementKind type,
            int quantity,
            StockReference reference,
            CurrentActor actor,
            @Nullable String correlationId,
            Instant at) {
        return new StockMovement(batch, type, quantity, reference, actor, correlationId, at);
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

    public Long getVariantId() {
        return variantId;
    }

    public Long getBatchId() {
        return batchId;
    }

    public MovementKind getType() {
        return type;
    }

    public int getQuantity() {
        return quantity;
    }

    public int getReceivedDelta() {
        return receivedDelta;
    }

    public int getAvailableDelta() {
        return availableDelta;
    }

    public int getReservedDelta() {
        return reservedDelta;
    }

    public int getSoldDelta() {
        return soldDelta;
    }

    public int getWastedDelta() {
        return wastedDelta;
    }

    public int getAdjustedDelta() {
        return adjustedDelta;
    }

    public int getTransferredOutDelta() {
        return transferredOutDelta;
    }

    public int getAvailableAfter() {
        return availableAfter;
    }

    public int getReservedAfter() {
        return reservedAfter;
    }

    public String getReferenceType() {
        return referenceType;
    }

    public String getReferenceId() {
        return referenceId;
    }

    public @Nullable String getCorrelationId() {
        return correlationId;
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
