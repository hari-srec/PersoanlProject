package com.bakeflow.inventory.application;

import com.bakeflow.audit.AuditEntryRequest;
import com.bakeflow.audit.AuditRecorder;
import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.catalog.CatalogApi;
import com.bakeflow.catalog.SalesChannel;
import com.bakeflow.catalog.VariantInfo;
import com.bakeflow.inventory.StockReference;
import com.bakeflow.inventory.api.dto.BatchResponse;
import com.bakeflow.inventory.api.dto.ReceiptRequest;
import com.bakeflow.inventory.domain.BatchNumber;
import com.bakeflow.inventory.domain.BatchSource;
import com.bakeflow.inventory.domain.InventoryBatch;
import com.bakeflow.inventory.domain.InventoryErrorCode;
import com.bakeflow.inventory.domain.MovementKind;
import com.bakeflow.inventory.domain.StockMovement;
import com.bakeflow.inventory.infrastructure.persistence.BatchNumberSequence;
import com.bakeflow.inventory.infrastructure.persistence.InventoryBatchRepository;
import com.bakeflow.inventory.infrastructure.persistence.StockMovementRepository;
import com.bakeflow.organization.OrganizationDirectoryApi.BranchRef;
import com.bakeflow.organization.OrganizationSettingsApi;
import com.bakeflow.shared.error.BusinessRuleException;
import com.bakeflow.shared.error.ResourceNotFoundException;
import com.bakeflow.shared.security.CurrentActorProvider;
import com.bakeflow.shared.time.BusinessTime;
import com.bakeflow.shared.transaction.TransactionRetry;
import com.bakeflow.shared.web.CorrelationId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

/**
 * Stock receipt (FR-BR-05, inventory-api.md §3): a new batch with a server batch number, one {@code RECEIPT_IN}
 * ledger row and an audit entry in one transaction. Branch scope and the active-branch rule are enforced before this
 * runs (ADR-048); dates follow the owner decision OQ-57.
 */
@Service
public class StockReceiptService {

    /** Clock skew allowed for a manufactured time typed on a branch device (ADR-062). */
    static final Duration FUTURE_TOLERANCE = Duration.ofMinutes(5);

    /** Oldest manufactured time a receipt may record (OQ-57). */
    static final Duration MAX_AGE = Duration.ofDays(180);

    /** Longest shelf life a receipt may record (catches typing mistakes such as year 2062, ADR-062). */
    static final Duration MAX_SHELF_LIFE = Duration.ofDays(730);

    public static final String REFERENCE_TYPE = "STOCK_RECEIPT";

    private final InventoryBatchRepository batches;
    private final StockMovementRepository movements;
    private final BatchNumberSequence sequence;
    private final InventoryScope scope;
    private final CatalogApi catalog;
    private final OrganizationSettingsApi settings;
    private final CurrentActorProvider actors;
    private final AuditRecorder audit;
    private final TransactionRetry retry;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public StockReceiptService(
            InventoryBatchRepository batches,
            StockMovementRepository movements,
            BatchNumberSequence sequence,
            InventoryScope scope,
            CatalogApi catalog,
            OrganizationSettingsApi settings,
            CurrentActorProvider actors,
            AuditRecorder audit,
            TransactionRetry retry,
            Clock clock) {
        this.batches = batches;
        this.movements = movements;
        this.sequence = sequence;
        this.scope = scope;
        this.catalog = catalog;
        this.settings = settings;
        this.actors = actors;
        this.audit = audit;
        this.retry = retry;
        this.clock = clock;
    }

    /** One transaction with deadlock retry (ADR-064): a failed attempt is rolled back, so a retry is safe. */
    public BatchResponse receive(AuthenticatedStaff caller, long branchId, ReceiptRequest request) {
        return retry.inTransaction("inventory.receive", () -> doReceive(caller, branchId, request));
    }

    private BatchResponse doReceive(AuthenticatedStaff caller, long branchId, ReceiptRequest request) {
        long organizationId = scope.organizationOf(caller);
        BranchRef branch = scope.activeBranchOf(organizationId, branchId);
        Instant now = clock.instant();
        VariantInfo variant = catalog.variantInfo(organizationId, request.variantId())
                .orElseThrow(() -> new ResourceNotFoundException("Variant", request.variantId()));
        if (!variant.active()
                || !(catalog.isSoldAt(organizationId, branchId, variant.variantId(), SalesChannel.POS, now)
                        || catalog.isSoldAt(organizationId, branchId, variant.variantId(), SalesChannel.ONLINE, now))) {
            throw new BusinessRuleException(
                    InventoryErrorCode.VARIANT_NOT_STOCKED,
                    "Variant " + variant.sku() + " is not available at branch " + branch.code()
                            + ". Switch it on in the branch catalog first.");
        }
        Instant manufacturedAt = request.manufacturedAt().truncatedTo(ChronoUnit.MICROS);
        if (manufacturedAt.isAfter(now.plus(FUTURE_TOLERANCE)) || manufacturedAt.isBefore(now.minus(MAX_AGE))) {
            throw new BusinessRuleException(
                    InventoryErrorCode.MANUFACTURED_AT_OUT_OF_RANGE,
                    "The manufactured time must not be in the future or more than 180 days ago.");
        }
        Instant expiresAt = request.expiresAt() == null
                ? manufacturedAt.plus(Duration.ofHours(variant.defaultShelfLifeHours()))
                : request.expiresAt().truncatedTo(ChronoUnit.MICROS);
        if (!expiresAt.isAfter(manufacturedAt)
                || !expiresAt.isAfter(now)
                || expiresAt.isAfter(manufacturedAt.plus(MAX_SHELF_LIFE))) {
            throw new BusinessRuleException(
                    InventoryErrorCode.EXPIRY_INVALID,
                    "The expiry must be after the manufactured time, in the future and at most 2 years after"
                            + " manufacture. Expired goods cannot be received.");
        }
        LocalDate businessDate = BusinessTime.businessDate(now);
        String batchNumber =
                BatchNumber.format(branch.code(), businessDate, sequence.next(organizationId, branchId, businessDate));
        InventoryBatch batch = batches.saveAndFlush(InventoryBatch.create(
                organizationId,
                branchId,
                variant.variantId(),
                batchNumber,
                BatchSource.RECEIPT,
                request.supplierLot(),
                manufacturedAt,
                expiresAt,
                request.quantity()));
        movements.save(StockMovement.of(
                batch,
                MovementKind.RECEIPT_IN,
                request.quantity(),
                new StockReference(REFERENCE_TYPE, batchNumber),
                actors.currentActor(),
                CorrelationId.current(),
                now));
        audit.record(AuditEntryRequest.of("STOCK_RECEIVED", "INVENTORY_BATCH", batch.getId())
                .withScope(organizationId, branchId)
                .withChange(null, snapshot(batch, variant))
                .withSummary("Received " + request.quantity() + " × " + variant.sku() + " as batch " + batchNumber));
        int cutoff = settings.settingsOf(organizationId).onlineSaleCutoffMinutes();
        return InventoryViews.batch(batch, variant, now, now.plus(Duration.ofMinutes(cutoff)));
    }

    /**
     * <b>Dev seeder only</b> (dev profile): a batch with any dates, including already expired ones that a receipt
     * refuses, so FEFO and expiry are visible in the browser. Still writes its {@code RECEIPT_IN} ledger row (the
     * ledger reconciles) and runs as the current actor ({@code SYSTEM} at start-up). Returns the batch number.
     */
    public String seedBatch(
            long organizationId,
            long branchId,
            long variantId,
            int quantity,
            Instant manufacturedAt,
            Instant expiresAt) {
        return retry.inTransaction("inventory.seed", () -> {
            BranchRef branch = scope.activeBranchOf(organizationId, branchId);
            Instant now = clock.instant();
            LocalDate businessDate = BusinessTime.businessDate(now);
            String batchNumber = BatchNumber.format(
                    branch.code(), businessDate, sequence.next(organizationId, branchId, businessDate));
            InventoryBatch batch = batches.saveAndFlush(InventoryBatch.create(
                    organizationId,
                    branchId,
                    variantId,
                    batchNumber,
                    BatchSource.RECEIPT,
                    "DEV-SEED",
                    manufacturedAt.truncatedTo(ChronoUnit.MICROS),
                    expiresAt.truncatedTo(ChronoUnit.MICROS),
                    quantity));
            movements.save(StockMovement.of(
                    batch,
                    MovementKind.RECEIPT_IN,
                    quantity,
                    new StockReference(REFERENCE_TYPE, batchNumber),
                    actors.currentActor(),
                    CorrelationId.current(),
                    now));
            return batchNumber;
        });
    }

    /** Whether the organization has any batch (keeps the dev seeder idempotent). */
    public boolean hasStock(long organizationId) {
        return batches.existsByOrganizationId(organizationId);
    }

    private static Map<String, @Nullable Object> snapshot(InventoryBatch batch, VariantInfo variant) {
        Map<String, @Nullable Object> snapshot = new LinkedHashMap<>();
        snapshot.put("batchNumber", batch.getBatchNumber());
        snapshot.put("sku", variant.sku());
        snapshot.put("quantity", batch.getReceived());
        snapshot.put("manufacturedAt", batch.getManufacturedAt().toString());
        snapshot.put("expiresAt", batch.getExpiresAt().toString());
        snapshot.put("supplierLot", batch.getSupplierLot());
        return snapshot;
    }
}
