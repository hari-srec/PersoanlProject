package com.bakeflow.inventory.application;

import com.bakeflow.audit.AuditEntryRequest;
import com.bakeflow.audit.AuditRecorder;
import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.catalog.CatalogApi;
import com.bakeflow.catalog.VariantInfo;
import com.bakeflow.inventory.StockReference;
import com.bakeflow.inventory.api.dto.BatchResponse;
import com.bakeflow.inventory.api.dto.BatchStatusRequest;
import com.bakeflow.inventory.api.dto.WriteOffResponse;
import com.bakeflow.inventory.domain.BatchStatus;
import com.bakeflow.inventory.domain.ExpiryWriteOff;
import com.bakeflow.inventory.domain.InventoryBatch;
import com.bakeflow.inventory.domain.InventoryErrorCode;
import com.bakeflow.inventory.domain.MovementKind;
import com.bakeflow.inventory.domain.StockMovement;
import com.bakeflow.inventory.infrastructure.persistence.ExpiryWriteOffRepository;
import com.bakeflow.inventory.infrastructure.persistence.InventoryBatchRepository;
import com.bakeflow.inventory.infrastructure.persistence.StockMovementRepository;
import com.bakeflow.organization.OrganizationSettingsApi;
import com.bakeflow.shared.error.BusinessRuleException;
import com.bakeflow.shared.error.ResourceNotFoundException;
import com.bakeflow.shared.error.StaleVersionException;
import com.bakeflow.shared.security.CurrentActor;
import com.bakeflow.shared.security.CurrentActorProvider;
import com.bakeflow.shared.transaction.TransactionRetry;
import com.bakeflow.shared.web.CorrelationId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;

/**
 * Expiry handling and batch blocking (FR-BR-13, FR-BR-34, ADR-067). Batches are locked by primary key in ascending
 * ID order and every insert happens after all locks are held (ADR-064); writes run through {@link TransactionRetry}.
 */
@Service
public class ExpiryService {

    /** Batches marked per transaction by the expiry job. */
    static final int CHUNK = 100;

    /** IDs read per round, and the round limit per run (100,000 batches; the next run continues). */
    static final int ROUND = 1_000;

    static final int MAX_ROUNDS = 100;

    public static final String REFERENCE_TYPE = "EXPIRY_WRITE_OFF";

    private final InventoryBatchRepository batches;
    private final StockMovementRepository movements;
    private final ExpiryWriteOffRepository writeOffs;
    private final InventoryScope scope;
    private final CatalogApi catalog;
    private final OrganizationSettingsApi settings;
    private final CurrentActorProvider actors;
    private final AuditRecorder audit;
    private final TransactionRetry retry;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public ExpiryService(
            InventoryBatchRepository batches,
            StockMovementRepository movements,
            ExpiryWriteOffRepository writeOffs,
            InventoryScope scope,
            CatalogApi catalog,
            OrganizationSettingsApi settings,
            CurrentActorProvider actors,
            AuditRecorder audit,
            TransactionRetry retry,
            Clock clock) {
        this.batches = batches;
        this.movements = movements;
        this.writeOffs = writeOffs;
        this.scope = scope;
        this.catalog = catalog;
        this.settings = settings;
        this.actors = actors;
        this.audit = audit;
        this.retry = retry;
        this.clock = clock;
    }

    /**
     * Expiry status job (ADR-067): marks every ACTIVE batch past its expiry as EXPIRED, reading 1,000 IDs per round
     * until none are left and marking them in chunks of {@value #CHUNK} per transaction. Idempotent; status only (no
     * ledger row). Returns the number marked.
     */
    public int markExpiredBatches() {
        int marked = 0;
        for (int round = 0; round < MAX_ROUNDS; round++) {
            int done = markRound();
            marked += done;
            if (done == 0) {
                break;
            }
        }
        return marked;
    }

    private int markRound() {
        List<Long> due = batches.findDueForExpiryIds(now(), Limit.of(ROUND));
        int marked = 0;
        for (int from = 0; from < due.size(); from += CHUNK) {
            List<Long> chunk = due.subList(from, Math.min(due.size(), from + CHUNK));
            Integer done = retry.inTransaction("inventory.batch-expiry", () -> {
                Instant now = now();
                int count = 0;
                for (long id : chunk) { // ascending IDs (ADR-064)
                    InventoryBatch batch = batches.lockForExpiryJob(id).orElse(null);
                    if (batch != null && batch.markExpiredIfDue(now)) {
                        count++;
                    }
                }
                return count;
            });
            marked += done == null ? 0 : done;
        }
        return marked;
    }

    /** Writes off all available units of the selected expired batches (all-or-nothing). */
    public List<WriteOffResponse> writeOff(AuthenticatedStaff caller, long branchId, List<Long> batchIds) {
        return retry.inTransaction("inventory.expiry-write-off", () -> {
            long organizationId = scope.organizationOf(caller);
            scope.activeBranchOf(organizationId, branchId);
            Instant now = now();
            List<InventoryBatch> locked = new ArrayList<>();
            for (long id : batchIds.stream().distinct().sorted().toList()) {
                InventoryBatch batch = batches.lockById(organizationId, id)
                        .filter(b -> b.getBranchId() == branchId)
                        .orElseThrow(() -> new ResourceNotFoundException("Batch", id));
                if (!batch.isExpiredAt(now)) {
                    throw new BusinessRuleException(
                            InventoryErrorCode.BATCH_NOT_EXPIRED,
                            "Batch " + batch.getBatchNumber() + " has not expired yet; it cannot be written off.");
                }
                if (batch.getAvailable() == 0) {
                    throw new BusinessRuleException(
                            InventoryErrorCode.NOTHING_TO_WRITE_OFF,
                            "Batch " + batch.getBatchNumber() + " has no available units to write off"
                                    + (batch.getReserved() > 0 ? " (its reserved units follow once released)." : "."));
                }
                locked.add(batch);
            }
            // all batch locks held: now the inserts (ADR-064)
            CurrentActor actor = actors.currentActor();
            List<WriteOffResponse> result = new ArrayList<>();
            for (InventoryBatch batch : locked) {
                int quantity = batch.getAvailable();
                ExpiryWriteOff writeOff = writeOffs.save(ExpiryWriteOff.of(batch, quantity, actor, now));
                batch.apply(MovementKind.EXPIRY_WRITE_OFF, quantity);
                movements.save(StockMovement.of(
                        batch,
                        MovementKind.EXPIRY_WRITE_OFF,
                        quantity,
                        new StockReference(REFERENCE_TYPE, String.valueOf(writeOff.getId())),
                        actor,
                        CorrelationId.current(),
                        now));
                VariantInfo variant = catalog.variantInfo(organizationId, batch.getVariantId())
                        .orElseThrow();
                Map<String, @Nullable Object> snapshot = new LinkedHashMap<>();
                snapshot.put("batchNumber", batch.getBatchNumber());
                snapshot.put("sku", variant.sku());
                snapshot.put("quantity", quantity);
                audit.record(AuditEntryRequest.of("EXPIRED_STOCK_WRITTEN_OFF", "INVENTORY_BATCH", batch.getId())
                        .withScope(organizationId, branchId)
                        .withChange(null, snapshot)
                        .withSummary("Wrote off " + quantity + " expired unit(s) of batch " + batch.getBatchNumber()));
                result.add(new WriteOffResponse(
                        writeOff.getId(),
                        batch.getId(),
                        batch.getBatchNumber(),
                        batch.getVariantId(),
                        variant.sku(),
                        variant.productName(),
                        variant.variantName(),
                        quantity,
                        now));
            }
            return result;
        });
    }

    /** FR-BR-34: puts a batch with stock on hold; never allocated while blocked. */
    public BatchResponse block(AuthenticatedStaff caller, long branchId, long batchId, BatchStatusRequest request) {
        return changeStatus(caller, branchId, batchId, request, true);
    }

    public BatchResponse unblock(AuthenticatedStaff caller, long branchId, long batchId, BatchStatusRequest request) {
        return changeStatus(caller, branchId, batchId, request, false);
    }

    private BatchResponse changeStatus(
            AuthenticatedStaff caller, long branchId, long batchId, BatchStatusRequest request, boolean block) {
        return retry.inTransaction(block ? "inventory.batch-block" : "inventory.batch-unblock", () -> {
            long organizationId = scope.organizationOf(caller);
            scope.activeBranchOf(organizationId, branchId);
            InventoryBatch batch = batches.lockById(organizationId, batchId)
                    .filter(b -> b.getBranchId() == branchId)
                    .orElseThrow(() -> new ResourceNotFoundException("Batch", batchId));
            StaleVersionException.requireVersion(batch.getVersion(), request.version());
            if (block) {
                if (batch.getStatus() == BatchStatus.BLOCKED) {
                    throw new BusinessRuleException(
                            InventoryErrorCode.BATCH_BLOCKED,
                            "Batch " + batch.getBatchNumber() + " is already blocked.");
                }
                if (batch.getAvailable() + batch.getReserved() == 0) {
                    throw new BusinessRuleException(
                            InventoryErrorCode.BATCH_EMPTY,
                            "Batch " + batch.getBatchNumber() + " has no stock to block.");
                }
                batch.block();
            } else {
                if (batch.getStatus() != BatchStatus.BLOCKED) {
                    throw new BusinessRuleException(
                            InventoryErrorCode.BATCH_NOT_BLOCKED,
                            "Batch " + batch.getBatchNumber() + " is not blocked.");
                }
                batch.unblock();
            }
            InventoryBatch saved = batches.saveAndFlush(batch);
            Map<String, @Nullable Object> snapshot = new LinkedHashMap<>();
            snapshot.put("batchNumber", saved.getBatchNumber());
            snapshot.put("status", saved.getStatus().name());
            snapshot.put("reason", request.reason().trim());
            audit.record(
                    AuditEntryRequest.of(block ? "BATCH_BLOCKED" : "BATCH_UNBLOCKED", "INVENTORY_BATCH", saved.getId())
                            .withScope(organizationId, branchId)
                            .withChange(null, snapshot)
                            .withSummary((block ? "Blocked" : "Unblocked") + " batch " + saved.getBatchNumber()));
            Instant now = now();
            VariantInfo variant =
                    catalog.variantInfo(organizationId, saved.getVariantId()).orElseThrow();
            int cutoff = settings.settingsOf(organizationId).onlineSaleCutoffMinutes();
            return InventoryViews.batch(saved, variant, now, now.plus(Duration.ofMinutes(cutoff)));
        });
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
