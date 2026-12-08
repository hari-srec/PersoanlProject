package com.bakeflow.inventory.application;

import com.bakeflow.audit.AuditEntryRequest;
import com.bakeflow.audit.AuditRecorder;
import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.catalog.CatalogApi;
import com.bakeflow.catalog.CatalogPermissions;
import com.bakeflow.catalog.VariantInfo;
import com.bakeflow.inventory.InventoryPermissions;
import com.bakeflow.inventory.StockReference;
import com.bakeflow.inventory.api.dto.AdjustmentDecisionRequest;
import com.bakeflow.inventory.api.dto.AdjustmentRejectRequest;
import com.bakeflow.inventory.api.dto.AdjustmentRequest;
import com.bakeflow.inventory.api.dto.AdjustmentResponse;
import com.bakeflow.inventory.domain.AdjustmentDirection;
import com.bakeflow.inventory.domain.AdjustmentStatus;
import com.bakeflow.inventory.domain.ApprovalReason;
import com.bakeflow.inventory.domain.InventoryBatch;
import com.bakeflow.inventory.domain.InventoryErrorCode;
import com.bakeflow.inventory.domain.StockAdjustment;
import com.bakeflow.inventory.domain.StockMovement;
import com.bakeflow.inventory.infrastructure.persistence.InventoryBatchRepository;
import com.bakeflow.inventory.infrastructure.persistence.StockAdjustmentRepository;
import com.bakeflow.inventory.infrastructure.persistence.StockMovementRepository;
import com.bakeflow.organization.OrganizationSettings;
import com.bakeflow.organization.OrganizationSettingsApi;
import com.bakeflow.shared.error.BusinessRuleException;
import com.bakeflow.shared.error.ForbiddenException;
import com.bakeflow.shared.error.ResourceNotFoundException;
import com.bakeflow.shared.error.StaleVersionException;
import com.bakeflow.shared.error.ValidationException;
import com.bakeflow.shared.security.CurrentActor;
import com.bakeflow.shared.security.CurrentActorProvider;
import com.bakeflow.shared.security.CurrentPermissions;
import com.bakeflow.shared.transaction.TransactionRetry;
import com.bakeflow.shared.web.CorrelationId;
import com.bakeflow.shared.web.PageResponse;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stock adjustments (FR-BR-11, AS-54, ADR-066). Branch scope and permissions are enforced before these methods run
 * (ADR-048); every write runs through {@link TransactionRetry} and locks the adjustment row first, then the batch by
 * primary key (ADR-064). Costs are never shown without {@code CATALOG_COST_VIEW} (ADR-057).
 */
@Service
public class StockAdjustmentService {

    /** Pending adjustments expire after this long (owner decision OQ-62). */
    static final Duration PENDING_LIFETIME = Duration.ofHours(48);

    public static final String REFERENCE_TYPE = "STOCK_ADJUSTMENT";

    private final StockAdjustmentRepository adjustments;
    private final InventoryBatchRepository batches;
    private final StockMovementRepository movements;
    private final InventoryScope scope;
    private final InventoryViews views;
    private final CatalogApi catalog;
    private final OrganizationSettingsApi settings;
    private final CurrentActorProvider actors;
    private final CurrentPermissions permissions;
    private final AuditRecorder audit;
    private final TransactionRetry retry;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public StockAdjustmentService(
            StockAdjustmentRepository adjustments,
            InventoryBatchRepository batches,
            StockMovementRepository movements,
            InventoryScope scope,
            InventoryViews views,
            CatalogApi catalog,
            OrganizationSettingsApi settings,
            CurrentActorProvider actors,
            CurrentPermissions permissions,
            AuditRecorder audit,
            TransactionRetry retry,
            Clock clock) {
        this.adjustments = adjustments;
        this.batches = batches;
        this.movements = movements;
        this.scope = scope;
        this.views = views;
        this.catalog = catalog;
        this.settings = settings;
        this.actors = actors;
        this.permissions = permissions;
        this.audit = audit;
        this.retry = retry;
        this.clock = clock;
    }

    /** Applies at once within the thresholds; otherwise PENDING for 48 hours. */
    public AdjustmentResponse request(AuthenticatedStaff caller, long branchId, AdjustmentRequest request) {
        if (!request.reason().allows(request.direction())) {
            throw ValidationException.of(
                    "reason",
                    request.reason() + " cannot be used for a "
                            + request.direction().name().toLowerCase());
        }
        return retry.inTransaction("inventory.adjustment.request", () -> {
            long organizationId = scope.organizationOf(caller);
            scope.activeBranchOf(organizationId, branchId);
            Instant now = now();
            InventoryBatch batch = batches.lockById(organizationId, request.batchId())
                    .filter(b -> b.getBranchId() == branchId)
                    .orElseThrow(() -> new ResourceNotFoundException("Batch", request.batchId()));
            requireUnexpired(batch, now);
            OrganizationSettings org = settings.settingsOf(organizationId);
            Optional<BigDecimal> unitCost = catalog.standardCostAt(organizationId, batch.getVariantId(), now);
            ApprovalReason approval = approvalReason(org, request.quantity(), unitCost);
            StockAdjustment adjustment = StockAdjustment.request(
                    batch,
                    new StockAdjustment.Request(
                            request.direction(), request.quantity(), request.reason(), request.comment()),
                    approval,
                    unitCost.orElse(null),
                    approval == null ? null : now.plus(PENDING_LIFETIME));
            if (approval == null) {
                StockAdjustment saved = apply(adjustment, batch, null, null, now);
                record("STOCK_ADJUSTMENT_APPLIED", saved, batch, "Stock adjusted");
                return view(saved, batch);
            }
            StockAdjustment saved = adjustments.saveAndFlush(adjustment);
            record("STOCK_ADJUSTMENT_REQUESTED", saved, batch, "Stock adjustment awaiting approval");
            return view(saved, batch);
        });
    }

    /** Applies a pending adjustment after re-checking it against current stock (not one's own, ADR-066). */
    public AdjustmentResponse approve(
            AuthenticatedStaff caller, long branchId, long adjustmentId, AdjustmentDecisionRequest request) {
        return retry.inTransaction("inventory.adjustment.approve", () -> {
            long organizationId = scope.organizationOf(caller);
            scope.activeBranchOf(organizationId, branchId);
            Instant now = now();
            StockAdjustment adjustment = lockPending(organizationId, branchId, adjustmentId, request.version());
            if (adjustment.isPendingPast(now)) {
                throw new BusinessRuleException(
                        InventoryErrorCode.ADJUSTMENT_EXPIRED,
                        "This adjustment waited more than 48 hours and has expired; record it again if still needed.");
            }
            requireNotOwn(adjustment, "approve");
            InventoryBatch batch = batches.lockById(organizationId, adjustment.getBatchId())
                    .orElseThrow(() -> new IllegalStateException("batch of adjustment " + adjustmentId + " missing"));
            requireUnexpired(batch, now);
            StockAdjustment saved =
                    apply(adjustment, batch, actors.currentActor().key(), request.comment(), now);
            record("STOCK_ADJUSTMENT_APPROVED", saved, batch, "Stock adjustment approved and applied");
            return view(saved, batch);
        });
    }

    public AdjustmentResponse reject(
            AuthenticatedStaff caller, long branchId, long adjustmentId, AdjustmentRejectRequest request) {
        return retry.inTransaction("inventory.adjustment.reject", () -> {
            long organizationId = scope.organizationOf(caller);
            StockAdjustment adjustment = lockPending(organizationId, branchId, adjustmentId, request.version());
            requireNotOwn(adjustment, "reject");
            adjustment.reject(actors.currentActor().key(), request.comment().trim(), now());
            StockAdjustment saved = adjustments.saveAndFlush(adjustment);
            InventoryBatch batch = batchOf(saved);
            record("STOCK_ADJUSTMENT_REJECTED", saved, batch, "Stock adjustment rejected");
            return view(saved, batch);
        });
    }

    /** The creator withdraws a pending adjustment. */
    public AdjustmentResponse cancel(
            AuthenticatedStaff caller, long branchId, long adjustmentId, AdjustmentDecisionRequest request) {
        return retry.inTransaction("inventory.adjustment.cancel", () -> {
            long organizationId = scope.organizationOf(caller);
            StockAdjustment adjustment = lockPending(organizationId, branchId, adjustmentId, request.version());
            String me = actors.currentActor().key();
            if (!me.equals(adjustment.getCreatedBy())) {
                throw new ForbiddenException(
                        InventoryErrorCode.NOT_CREATOR, "Only the person who recorded an adjustment can cancel it.");
            }
            adjustment.cancel(me, now());
            StockAdjustment saved = adjustments.saveAndFlush(adjustment);
            InventoryBatch batch = batchOf(saved);
            record("STOCK_ADJUSTMENT_CANCELLED", saved, batch, "Stock adjustment cancelled");
            return view(saved, batch);
        });
    }

    /** Newest first; approvers see the branch's adjustments, everyone else only their own. */
    @Transactional(readOnly = true)
    public PageResponse<AdjustmentResponse> list(
            AuthenticatedStaff caller, long branchId, @Nullable AdjustmentStatus status, int page, int size) {
        long organizationId = scope.organizationOf(caller);
        String requestedBy = permissions.has(InventoryPermissions.INVENTORY_ADJUSTMENT_APPROVE)
                ? null
                : actors.currentActor().key();
        Page<StockAdjustment> result =
                adjustments.search(organizationId, branchId, status, requestedBy, PageRequest.of(page, size));
        return PageResponse.of(result, viewsOf(organizationId, result.getContent())::get);
    }

    /** Pending adjustments for the alerts screen (all for approvers, own for others). */
    @Transactional(readOnly = true)
    public List<AdjustmentResponse> pending(AuthenticatedStaff caller, long branchId) {
        long organizationId = scope.organizationOf(caller);
        String me = actors.currentActor().key();
        boolean approver = permissions.has(InventoryPermissions.INVENTORY_ADJUSTMENT_APPROVE);
        List<StockAdjustment> found = adjustments
                .findAllByOrganizationIdAndBranchIdAndStatusOrderByIdDesc(
                        organizationId, branchId, AdjustmentStatus.PENDING)
                .stream()
                .filter(a -> approver || me.equals(a.getCreatedBy()))
                .toList();
        Map<StockAdjustment, AdjustmentResponse> byAdjustment = viewsOf(organizationId, found);
        return found.stream().map(byAdjustment::get).toList();
    }

    /** Adjustment expiry job (ADR-069): pending adjustments older than 48 hours become EXPIRED. */
    public int expirePending() {
        int expired = 0;
        for (long id : adjustments.findExpiredPendingIds(now(), Limit.of(200))) {
            Boolean done = retry.inTransaction("inventory.adjustment.expire", () -> {
                StockAdjustment adjustment = adjustments.lockForExpiryJob(id).orElse(null);
                Instant now = now();
                if (adjustment == null || !adjustment.isPendingPast(now)) {
                    return false;
                }
                adjustment.expire(now);
                StockAdjustment saved = adjustments.saveAndFlush(adjustment);
                record("STOCK_ADJUSTMENT_EXPIRED", saved, batchOf(saved), "Stock adjustment expired after 48 hours");
                return true;
            });
            if (Boolean.TRUE.equals(done)) {
                expired++;
            }
        }
        return expired;
    }

    private StockAdjustment apply(
            StockAdjustment adjustment,
            InventoryBatch batch,
            @Nullable String decidedBy,
            @Nullable String comment,
            Instant now) {
        if (adjustment.getDirection() == AdjustmentDirection.DECREASE
                && adjustment.getQuantity() > batch.getAvailable()) {
            throw new BusinessRuleException(
                    InventoryErrorCode.ADJUSTMENT_EXCEEDS_STOCK,
                    "Batch " + batch.getBatchNumber() + " has only " + batch.getAvailable()
                            + " unit(s) available now; the decrease of " + adjustment.getQuantity()
                            + " cannot be applied.");
        }
        batch.apply(adjustment.getDirection().movement(), adjustment.getQuantity());
        adjustment.markApplied(now, decidedBy, comment == null || comment.isBlank() ? null : comment.trim());
        StockAdjustment saved = adjustments.saveAndFlush(adjustment);
        CurrentActor actor = actors.currentActor();
        movements.save(StockMovement.of(
                batch,
                saved.getDirection().movement(),
                saved.getQuantity(),
                new StockReference(REFERENCE_TYPE, String.valueOf(saved.getId())),
                actor,
                CorrelationId.current(),
                now));
        return saved;
    }

    private StockAdjustment lockPending(long organizationId, long branchId, long adjustmentId, Long version) {
        StockAdjustment adjustment = adjustments
                .lockById(organizationId, branchId, adjustmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Adjustment", adjustmentId));
        StaleVersionException.requireVersion(adjustment.getVersion(), version);
        if (adjustment.getStatus() != AdjustmentStatus.PENDING) {
            throw new BusinessRuleException(
                    InventoryErrorCode.ADJUSTMENT_NOT_PENDING,
                    "This adjustment is " + adjustment.getStatus().name().toLowerCase() + ", not pending.");
        }
        return adjustment;
    }

    private void requireNotOwn(StockAdjustment adjustment, String action) {
        if (actors.currentActor().key().equals(adjustment.getCreatedBy())) {
            throw new ForbiddenException(
                    InventoryErrorCode.SELF_APPROVAL, "You cannot " + action + " your own adjustment.");
        }
    }

    private static void requireUnexpired(InventoryBatch batch, Instant now) {
        if (batch.isExpiredAt(now)) {
            throw new BusinessRuleException(
                    InventoryErrorCode.BATCH_EXPIRED,
                    "Batch " + batch.getBatchNumber() + " has expired; use the expiry write-off instead.");
        }
    }

    /** Quantity above the unit threshold, no standard cost (OQ-66), or value above the value threshold. */
    static @Nullable ApprovalReason approvalReason(
            OrganizationSettings org, int quantity, Optional<BigDecimal> unitCost) {
        if (quantity > org.adjustmentApprovalQtyThreshold()) {
            return ApprovalReason.QUANTITY;
        }
        if (unitCost.isEmpty()) {
            return ApprovalReason.NO_COST;
        }
        BigDecimal value = unitCost.get().multiply(BigDecimal.valueOf(quantity));
        return value.compareTo(org.adjustmentApprovalValueThreshold()) > 0 ? ApprovalReason.VALUE : null;
    }

    private InventoryBatch batchOf(StockAdjustment adjustment) {
        return batches.findByIdAndOrganizationId(adjustment.getBatchId(), adjustment.getOrganizationId())
                .orElseThrow();
    }

    private void record(String action, StockAdjustment a, InventoryBatch batch, String summary) {
        Map<String, @Nullable Object> snapshot = new LinkedHashMap<>();
        snapshot.put("batchNumber", batch.getBatchNumber());
        snapshot.put("direction", a.getDirection().name());
        snapshot.put("quantity", a.getQuantity());
        snapshot.put("reason", a.getReason().name());
        snapshot.put("status", a.getStatus().name());
        audit.record(AuditEntryRequest.of(action, "STOCK_ADJUSTMENT", a.getId())
                .withScope(a.getOrganizationId(), a.getBranchId())
                .withChange(null, snapshot)
                .withSummary(summary + ": " + a.getDirection().name().toLowerCase() + " " + a.getQuantity()
                        + " of batch " + batch.getBatchNumber()));
    }

    private AdjustmentResponse view(StockAdjustment a, InventoryBatch batch) {
        VariantInfo variant =
                catalog.variantInfo(a.getOrganizationId(), a.getVariantId()).orElseThrow();
        return response(a, batch.getBatchNumber(), variant, permissions.has(CatalogPermissions.CATALOG_COST_VIEW));
    }

    private Map<StockAdjustment, AdjustmentResponse> viewsOf(long organizationId, List<StockAdjustment> list) {
        if (list.isEmpty()) {
            return Map.of();
        }
        Set<Long> batchIds = list.stream().map(StockAdjustment::getBatchId).collect(Collectors.toSet());
        Map<Long, String> numbers = batches.findAllByOrganizationIdAndIdIn(organizationId, batchIds).stream()
                .collect(Collectors.toMap(InventoryBatch::getId, InventoryBatch::getBatchNumber));
        Map<Long, VariantInfo> labels = views.labels(
                organizationId, list.stream().map(StockAdjustment::getVariantId).collect(Collectors.toSet()));
        boolean costs = permissions.has(CatalogPermissions.CATALOG_COST_VIEW);
        Map<StockAdjustment, AdjustmentResponse> result = new LinkedHashMap<>();
        list.forEach(a -> result.put(a, response(a, numbers.get(a.getBatchId()), labels.get(a.getVariantId()), costs)));
        return result;
    }

    private static AdjustmentResponse response(
            StockAdjustment a, String batchNumber, VariantInfo variant, boolean showCosts) {
        ApprovalReason reason = a.getApprovalReason();
        return new AdjustmentResponse(
                a.getId(),
                a.getBatchId(),
                batchNumber,
                a.getVariantId(),
                variant.sku(),
                variant.productName(),
                variant.variantName(),
                a.getDirection().name(),
                a.getQuantity(),
                a.getReason().name(),
                a.getComment(),
                a.getStatus().name(),
                a.isRequiresApproval(),
                a.getCreatedBy(),
                a.getCreatedAt(),
                a.getExpiresAt(),
                a.getDecidedBy(),
                a.getDecidedAt(),
                a.getDecisionComment(),
                a.getAppliedAt(),
                a.getVersion(),
                showCosts && reason != null ? reason.name() : null,
                showCosts ? a.getUnitCost() : null,
                showCosts ? a.getValueAtCost() : null);
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
