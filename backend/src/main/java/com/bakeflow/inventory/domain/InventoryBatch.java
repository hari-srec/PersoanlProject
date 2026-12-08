package com.bakeflow.inventory.domain;

import com.bakeflow.shared.domain.BaseEntity;
import com.bakeflow.shared.domain.OrganizationOwned;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Stock of one batch at one branch (BR-01 – BR-03, ADR-062). Quantities change only through {@link #apply}, which
 * the application layer calls under a row lock and pairs with exactly one ledger row (ADR-063). Dates and the batch
 * number are immutable.
 */
@Entity
@Table(name = "inventory_batch")
public class InventoryBatch extends BaseEntity implements OrganizationOwned {

    public static final int MAX_RECEIVED = 100_000;
    private static final Pattern SUPPLIER_LOT = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9 ./_-]{0,59}$");

    @Column(name = "organization_id", nullable = false, updatable = false)
    private Long organizationId;

    @Column(name = "branch_id", nullable = false, updatable = false)
    private Long branchId;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private Long variantId;

    @Column(name = "batch_number", nullable = false, updatable = false, length = 16)
    private String batchNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, updatable = false, length = 20)
    private BatchSource source;

    @Column(name = "supplier_lot", updatable = false, length = 60)
    private @Nullable String supplierLot;

    @Column(name = "manufactured_at", nullable = false, updatable = false)
    private Instant manufacturedAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "qty_received", nullable = false)
    private int received;

    @Column(name = "qty_available", nullable = false)
    private int available;

    @Column(name = "qty_reserved", nullable = false)
    private int reserved;

    @Column(name = "qty_sold", nullable = false)
    private int sold;

    @Column(name = "qty_wasted", nullable = false)
    private int wasted;

    @Column(name = "qty_adjusted", nullable = false)
    private int adjusted;

    @Column(name = "qty_transferred_out", nullable = false)
    private int transferredOut;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private BatchStatus status;

    protected InventoryBatch() {
        this.organizationId = 0L;
        this.branchId = 0L;
        this.variantId = 0L;
        this.batchNumber = "";
        this.source = BatchSource.RECEIPT;
        this.manufacturedAt = Instant.EPOCH;
        this.expiresAt = Instant.EPOCH;
        this.status = BatchStatus.ACTIVE;
    }

    @SuppressWarnings("java:S107")
    private InventoryBatch(
            Long organizationId,
            Long branchId,
            Long variantId,
            String batchNumber,
            BatchSource source,
            @Nullable String supplierLot,
            Instant manufacturedAt,
            Instant expiresAt,
            int quantity) {
        this.organizationId = Objects.requireNonNull(organizationId, "organizationId");
        this.branchId = Objects.requireNonNull(branchId, "branchId");
        this.variantId = Objects.requireNonNull(variantId, "variantId");
        this.batchNumber = Objects.requireNonNull(batchNumber, "batchNumber");
        this.source = Objects.requireNonNull(source, "source");
        this.manufacturedAt = Objects.requireNonNull(manufacturedAt, "manufacturedAt");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
        if (!expiresAt.isAfter(manufacturedAt)) {
            throw new IllegalArgumentException("expiresAt must be after manufacturedAt");
        }
        if (quantity < 1 || quantity > MAX_RECEIVED) {
            throw new IllegalArgumentException("quantity must be 1-" + MAX_RECEIVED);
        }
        if (supplierLot != null && !SUPPLIER_LOT.matcher(supplierLot).matches()) {
            throw new IllegalArgumentException("invalid supplier lot");
        }
        this.supplierLot = supplierLot;
        this.received = quantity;
        this.available = quantity;
        this.status = BatchStatus.ACTIVE;
    }

    /**
     * A new batch holding {@code quantity} available units; the caller records the matching inbound movement
     * ({@code RECEIPT_IN}, {@code PRODUCTION_IN} or {@code TRANSFER_IN}) once the batch has an ID.
     */
    @SuppressWarnings("java:S107")
    public static InventoryBatch create(
            Long organizationId,
            Long branchId,
            Long variantId,
            String batchNumber,
            BatchSource source,
            @Nullable String supplierLot,
            Instant manufacturedAt,
            Instant expiresAt,
            int quantity) {
        return new InventoryBatch(
                organizationId,
                branchId,
                variantId,
                batchNumber,
                source,
                supplierLot,
                manufacturedAt,
                expiresAt,
                quantity);
    }

    /**
     * Applies a non-inbound movement to the quantities and updates the DEPLETED/ACTIVE status. The caller holds the
     * row lock, has checked the quantities, and writes the returned kind's ledger row (ADR-063). A result below zero
     * is a programming error (BR-13); the database CHECKs are the final backstop.
     */
    public void apply(MovementKind kind, int quantity) {
        Objects.requireNonNull(kind, "kind");
        if (kind.isInbound()) {
            throw new IllegalArgumentException(kind + " creates a batch; it cannot be applied to one");
        }
        if (quantity < 1) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        int newAvailable = available + kind.available() * quantity;
        int newReserved = reserved + kind.reserved() * quantity;
        if (newAvailable < 0 || newReserved < 0) {
            throw new IllegalStateException("batch " + batchNumber + " would go negative (" + kind + " " + quantity
                    + ", available " + available + ", reserved " + reserved + ")");
        }
        available = newAvailable;
        reserved = newReserved;
        sold += kind.sold() * quantity;
        wasted += kind.wasted() * quantity;
        adjusted += kind.adjusted() * quantity;
        transferredOut += kind.transferredOut() * quantity;
        if (available == 0 && reserved == 0) {
            status = BatchStatus.DEPLETED;
        } else if (status == BatchStatus.DEPLETED) {
            status = BatchStatus.ACTIVE;
        }
    }

    /** Expiry job (ADR-067): {@code ACTIVE} and past its expiry → {@code EXPIRED}. Returns whether it changed. */
    public boolean markExpiredIfDue(Instant now) {
        if (status == BatchStatus.ACTIVE && isExpiredAt(now)) {
            status = BatchStatus.EXPIRED;
            return true;
        }
        return false;
    }

    /** FR-BR-34: a batch with stock is put on hold; never allocated while blocked. */
    public void block() {
        if (available + reserved == 0) {
            throw new IllegalStateException("batch " + batchNumber + " has no stock to block");
        }
        if (status == BatchStatus.BLOCKED) {
            throw new IllegalStateException("batch " + batchNumber + " is already blocked");
        }
        status = BatchStatus.BLOCKED;
    }

    /** Back to {@code ACTIVE} (or {@code DEPLETED} if empty); the expiry job may mark it expired afterwards. */
    public void unblock() {
        if (status != BatchStatus.BLOCKED) {
            throw new IllegalStateException("batch " + batchNumber + " is not blocked");
        }
        status = available == 0 && reserved == 0 ? BatchStatus.DEPLETED : BatchStatus.ACTIVE;
    }

    /** Expired at {@code now}: {@code expires_at <= now} (ADR-013), whatever the stored status says. */
    public boolean isExpiredAt(Instant now) {
        return !expiresAt.isAfter(now);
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

    public String getBatchNumber() {
        return batchNumber;
    }

    public BatchSource getSource() {
        return source;
    }

    public @Nullable String getSupplierLot() {
        return supplierLot;
    }

    public Instant getManufacturedAt() {
        return manufacturedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public int getReceived() {
        return received;
    }

    public int getAvailable() {
        return available;
    }

    public int getReserved() {
        return reserved;
    }

    public int getSold() {
        return sold;
    }

    public int getWasted() {
        return wasted;
    }

    public int getAdjusted() {
        return adjusted;
    }

    public int getTransferredOut() {
        return transferredOut;
    }

    public BatchStatus getStatus() {
        return status;
    }
}
