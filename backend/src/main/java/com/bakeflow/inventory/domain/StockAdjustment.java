package com.bakeflow.inventory.domain;

import com.bakeflow.shared.domain.BaseEntity;
import com.bakeflow.shared.domain.OrganizationOwned;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A requested correction of one batch's quantity (FR-BR-11, ADR-066). The stock changes only when the adjustment is
 * applied (immediately or at approval); the caller holds the batch lock and writes the ledger row.
 */
@Entity
@Table(name = "stock_adjustment")
public class StockAdjustment extends BaseEntity implements OrganizationOwned {

    public static final int MAX_QUANTITY = 10_000;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private Long organizationId;

    @Column(name = "branch_id", nullable = false, updatable = false)
    private Long branchId;

    @Column(name = "batch_id", nullable = false, updatable = false)
    private Long batchId;

    @Column(name = "variant_id", nullable = false, updatable = false)
    private Long variantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "direction", nullable = false, updatable = false, length = 10)
    private AdjustmentDirection direction;

    @Column(name = "quantity", nullable = false, updatable = false)
    private int quantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false, updatable = false, length = 30)
    private AdjustmentReason reason;

    @Column(name = "comment", nullable = false, updatable = false, length = 500)
    private String comment;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private AdjustmentStatus status;

    @Column(name = "requires_approval", nullable = false, updatable = false)
    private boolean requiresApproval;

    @Enumerated(EnumType.STRING)
    @Column(name = "approval_reason", updatable = false, length = 10)
    private @Nullable ApprovalReason approvalReason;

    @Column(name = "unit_cost", updatable = false, precision = 12, scale = 2)
    private @Nullable BigDecimal unitCost;

    @Column(name = "value_at_cost", updatable = false, precision = 12, scale = 2)
    private @Nullable BigDecimal valueAtCost;

    @Column(name = "expires_at", updatable = false)
    private @Nullable Instant expiresAt;

    @Column(name = "decided_by", length = 64)
    private @Nullable String decidedBy;

    @Column(name = "decided_at")
    private @Nullable Instant decidedAt;

    @Column(name = "decision_comment", length = 500)
    private @Nullable String decisionComment;

    @Column(name = "applied_at")
    private @Nullable Instant appliedAt;

    protected StockAdjustment() {
        this.organizationId = 0L;
        this.branchId = 0L;
        this.batchId = 0L;
        this.variantId = 0L;
        this.direction = AdjustmentDirection.INCREASE;
        this.reason = AdjustmentReason.OTHER;
        this.comment = "";
        this.status = AdjustmentStatus.PENDING;
    }

    /** Request details; the approval decision and cost are worked out by the application service. */
    public record Request(AdjustmentDirection direction, int quantity, AdjustmentReason reason, String comment) {
        public Request {
            Objects.requireNonNull(direction, "direction");
            Objects.requireNonNull(reason, "reason");
            Objects.requireNonNull(comment, "comment");
            if (quantity < 1 || quantity > MAX_QUANTITY) {
                throw new IllegalArgumentException("quantity must be 1-" + MAX_QUANTITY);
            }
            if (!reason.allows(direction)) {
                throw new IllegalArgumentException(reason + " does not allow " + direction);
            }
        }
    }

    /**
     * A new adjustment of {@code batch}: {@code PENDING} until {@code expiresAt} when {@code approvalReason} is set,
     * otherwise to be applied at once ({@link #markApplied}).
     */
    public static StockAdjustment request(
            InventoryBatch batch,
            Request request,
            @Nullable ApprovalReason approvalReason,
            @Nullable BigDecimal unitCost,
            @Nullable Instant expiresAt) {
        StockAdjustment a = new StockAdjustment();
        a.organizationId = batch.getOrganizationId();
        a.branchId = batch.getBranchId();
        a.batchId = Objects.requireNonNull(batch.getId(), "batch id");
        a.variantId = batch.getVariantId();
        a.direction = request.direction();
        a.quantity = request.quantity();
        a.reason = request.reason();
        a.comment = request.comment().trim();
        a.requiresApproval = approvalReason != null;
        a.approvalReason = approvalReason;
        a.unitCost = unitCost;
        a.valueAtCost = unitCost == null ? null : unitCost.multiply(BigDecimal.valueOf(request.quantity()));
        // PENDING; an adjustment within the thresholds becomes APPLIED (markApplied) before its row is saved
        a.status = AdjustmentStatus.PENDING;
        if (a.requiresApproval) {
            a.expiresAt = Objects.requireNonNull(expiresAt, "a pending adjustment needs an expiry");
        }
        return a;
    }

    /** The stock was changed now; {@code decidedBy} is the approver, or {@code null} for an immediate adjustment. */
    public void markApplied(Instant now, @Nullable String decidedBy, @Nullable String decisionComment) {
        requireStatus(AdjustmentStatus.PENDING);
        this.status = AdjustmentStatus.APPLIED;
        this.appliedAt = now;
        if (decidedBy != null) {
            this.decidedBy = decidedBy;
            this.decidedAt = now;
            this.decisionComment = decisionComment;
        }
    }

    public void reject(String decidedBy, String decisionComment, Instant now) {
        close(AdjustmentStatus.REJECTED, decidedBy, decisionComment, now);
    }

    public void cancel(String decidedBy, Instant now) {
        close(AdjustmentStatus.CANCELLED, decidedBy, null, now);
    }

    /** By the expiry job (ADR-066, OQ-62). */
    public void expire(Instant now) {
        close(AdjustmentStatus.EXPIRED, "SYSTEM", "Not decided within 48 hours", now);
    }

    public boolean isPendingPast(Instant now) {
        return status == AdjustmentStatus.PENDING && expiresAt != null && !expiresAt.isAfter(now);
    }

    private void close(AdjustmentStatus target, String by, @Nullable String why, Instant now) {
        requireStatus(AdjustmentStatus.PENDING);
        this.status = target;
        this.decidedBy = by;
        this.decidedAt = now;
        this.decisionComment = why;
    }

    private void requireStatus(AdjustmentStatus expected) {
        if (status != expected) {
            throw new IllegalStateException("adjustment " + getId() + " is " + status + ", not " + expected);
        }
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

    public AdjustmentDirection getDirection() {
        return direction;
    }

    public int getQuantity() {
        return quantity;
    }

    public AdjustmentReason getReason() {
        return reason;
    }

    public String getComment() {
        return comment;
    }

    public AdjustmentStatus getStatus() {
        return status;
    }

    public boolean isRequiresApproval() {
        return requiresApproval;
    }

    public @Nullable ApprovalReason getApprovalReason() {
        return approvalReason;
    }

    public @Nullable BigDecimal getUnitCost() {
        return unitCost;
    }

    public @Nullable BigDecimal getValueAtCost() {
        return valueAtCost;
    }

    public @Nullable Instant getExpiresAt() {
        return expiresAt;
    }

    public @Nullable String getDecidedBy() {
        return decidedBy;
    }

    public @Nullable Instant getDecidedAt() {
        return decidedAt;
    }

    public @Nullable String getDecisionComment() {
        return decisionComment;
    }

    public @Nullable Instant getAppliedAt() {
        return appliedAt;
    }
}
