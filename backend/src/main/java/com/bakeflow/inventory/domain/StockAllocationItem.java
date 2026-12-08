package com.bakeflow.inventory.domain;

import com.bakeflow.shared.domain.OrganizationOwned;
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

/** Units one request line took from one batch (OQ-15). Insert-only. */
@Entity
@Immutable
@Table(name = "stock_allocation_item")
public class StockAllocationItem implements OrganizationOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "allocation_id", nullable = false)
    private Long allocationId;

    @Column(name = "line_no", nullable = false)
    private int lineNo;

    @Column(name = "variant_id", nullable = false)
    private Long variantId;

    @Column(name = "batch_id", nullable = false)
    private Long batchId;

    @Column(name = "batch_number", nullable = false, length = 16)
    private String batchNumber;

    @Column(name = "batch_expires_at", nullable = false)
    private Instant batchExpiresAt;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    protected StockAllocationItem() {
        this.organizationId = 0L;
        this.allocationId = 0L;
        this.variantId = 0L;
        this.batchId = 0L;
        this.batchNumber = "";
        this.batchExpiresAt = Instant.EPOCH;
    }

    private StockAllocationItem(Long allocationId, int lineNo, InventoryBatch batch, int quantity) {
        if (lineNo < 0 || quantity < 1) {
            throw new IllegalArgumentException("lineNo must be >= 0 and quantity > 0");
        }
        this.organizationId = batch.getOrganizationId();
        this.allocationId = Objects.requireNonNull(allocationId, "allocationId");
        this.lineNo = lineNo;
        this.variantId = batch.getVariantId();
        this.batchId = Objects.requireNonNull(batch.getId(), "batch id");
        this.batchNumber = batch.getBatchNumber();
        this.batchExpiresAt = batch.getExpiresAt();
        this.quantity = quantity;
    }

    /** Units of {@code batch} taken by request line {@code lineNo} of allocation {@code allocationId}. */
    public static StockAllocationItem of(Long allocationId, int lineNo, InventoryBatch batch, int quantity) {
        return new StockAllocationItem(allocationId, lineNo, batch, quantity);
    }

    public @Nullable Long getId() {
        return id;
    }

    @Override
    public Long getOrganizationId() {
        return organizationId;
    }

    public Long getAllocationId() {
        return allocationId;
    }

    public int getLineNo() {
        return lineNo;
    }

    public Long getVariantId() {
        return variantId;
    }

    public Long getBatchId() {
        return batchId;
    }

    public String getBatchNumber() {
        return batchNumber;
    }

    public Instant getBatchExpiresAt() {
        return batchExpiresAt;
    }

    public int getQuantity() {
        return quantity;
    }
}
