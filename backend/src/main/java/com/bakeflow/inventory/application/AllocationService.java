package com.bakeflow.inventory.application;

import com.bakeflow.inventory.AllocationPurpose;
import com.bakeflow.inventory.AllocationRequest;
import com.bakeflow.inventory.AllocationResult;
import com.bakeflow.inventory.AllocationStatus;
import com.bakeflow.inventory.InsufficientStockException;
import com.bakeflow.inventory.InventoryApi;
import com.bakeflow.inventory.ReleaseReason;
import com.bakeflow.inventory.StockReference;
import com.bakeflow.inventory.domain.BatchStatus;
import com.bakeflow.inventory.domain.InventoryBatch;
import com.bakeflow.inventory.domain.InventoryErrorCode;
import com.bakeflow.inventory.domain.MovementKind;
import com.bakeflow.inventory.domain.StockAllocation;
import com.bakeflow.inventory.domain.StockAllocationItem;
import com.bakeflow.inventory.domain.StockMovement;
import com.bakeflow.inventory.infrastructure.persistence.InventoryBatchRepository;
import com.bakeflow.inventory.infrastructure.persistence.StockAllocationItemRepository;
import com.bakeflow.inventory.infrastructure.persistence.StockAllocationRepository;
import com.bakeflow.inventory.infrastructure.persistence.StockMovementRepository;
import com.bakeflow.organization.OrganizationAccessApi;
import com.bakeflow.organization.OrganizationSettings;
import com.bakeflow.organization.OrganizationSettingsApi;
import com.bakeflow.shared.error.BusinessRuleException;
import com.bakeflow.shared.error.ResourceNotFoundException;
import com.bakeflow.shared.security.CurrentActor;
import com.bakeflow.shared.security.CurrentActorProvider;
import com.bakeflow.shared.transaction.TransactionRetry;
import com.bakeflow.shared.web.CorrelationId;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FEFO allocation and reservations (ADR-002, ADR-008, ADR-013, ADR-064, ADR-065), published as {@link InventoryApi}.
 *
 * <p>Locking (ADR-064): every quantity change locks its batches <b>by primary key in ascending batch ID order</b>
 * and re-validates them after locking; FEFO decides which batches to take, never the locking order. All inserts
 * (ledger rows, allocation header and items) happen after every batch lock is held. Each write runs through
 * {@link TransactionRetry}: a new transaction with deadlock retry, or the caller's transaction (no retry there).
 */
@Service
public class AllocationService implements InventoryApi {

    /** Longest a reservation may be extended into the future (AS-38: until the pickup deadline the same day). */
    static final Duration MAX_EXTENSION = Duration.ofDays(2);

    private final InventoryBatchRepository batches;
    private final StockMovementRepository movements;
    private final StockAllocationRepository allocations;
    private final StockAllocationItemRepository items;
    private final InventoryScope scope;
    private final OrganizationAccessApi organizationAccess;
    private final OrganizationSettingsApi settings;
    private final CurrentActorProvider actors;
    private final TransactionRetry retry;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public AllocationService(
            InventoryBatchRepository batches,
            StockMovementRepository movements,
            StockAllocationRepository allocations,
            StockAllocationItemRepository items,
            InventoryScope scope,
            OrganizationAccessApi organizationAccess,
            OrganizationSettingsApi settings,
            CurrentActorProvider actors,
            TransactionRetry retry,
            Clock clock) {
        this.batches = batches;
        this.movements = movements;
        this.allocations = allocations;
        this.items = items;
        this.scope = scope;
        this.organizationAccess = organizationAccess;
        this.settings = settings;
        this.actors = actors;
        this.retry = retry;
        this.clock = clock;
    }

    @Override
    public AllocationResult allocate(AllocationRequest request) {
        return retry.inTransaction("inventory.allocate", () -> doAllocate(request));
    }

    @Override
    public AllocationResult release(long organizationId, StockReference reference, ReleaseReason reason) {
        return retry.inTransaction("inventory.release", () -> {
            organizationAccess.requireActive(organizationId);
            StockAllocation allocation = lockReservation(organizationId, reference);
            if (allocation.getStatus() == AllocationStatus.RELEASED) {
                return result(allocation, itemsOf(allocation), false);
            }
            requireReserved(allocation);
            return doRelease(allocation, reason, actors.currentActor(), now());
        });
    }

    @Override
    public AllocationResult consumeReservation(long organizationId, StockReference reference) {
        return retry.inTransaction("inventory.consume", () -> {
            organizationAccess.requireActive(organizationId);
            Instant now = now();
            StockAllocation allocation = lockReservation(organizationId, reference);
            requireActiveReservation(allocation, now);
            List<StockAllocationItem> taken = itemsOf(allocation);
            List<InventoryBatch> locked = lockBatchesOf(allocation, taken);
            for (InventoryBatch batch : locked) {
                if (batch.getStatus() == BatchStatus.BLOCKED) {
                    throw new BusinessRuleException(
                            InventoryErrorCode.BATCH_BLOCKED,
                            "Batch " + batch.getBatchNumber()
                                    + " is blocked (quality hold); it cannot be handed over.");
                }
                if (batch.isExpiredAt(now)) {
                    throw new BusinessRuleException(
                            InventoryErrorCode.BATCH_EXPIRED,
                            "Batch " + batch.getBatchNumber()
                                    + " has expired since it was reserved; it cannot be sold.");
                }
            }
            applyPerBatch(locked, taken, MovementKind.RESERVED_SALE_OUT, reference, actors.currentActor(), now);
            allocation.consume(now);
            return result(allocations.save(allocation), taken, false);
        });
    }

    @Override
    public AllocationResult extendReservation(long organizationId, StockReference reference, Instant until) {
        return retry.inTransaction("inventory.extend", () -> {
            organizationAccess.requireActive(organizationId);
            Instant now = now();
            StockAllocation allocation = lockReservation(organizationId, reference);
            requireActiveReservation(allocation, now);
            Instant target = until.truncatedTo(ChronoUnit.MICROS);
            if (target.isAfter(now.plus(MAX_EXTENSION))) {
                throw new IllegalArgumentException("a reservation can be extended at most " + MAX_EXTENSION + " ahead");
            }
            allocation.extendTo(target);
            return result(allocations.save(allocation), itemsOf(allocation), false);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AllocationResult> findAllocation(long organizationId, StockReference reference) {
        return allocations
                .findByReferenceForShare(organizationId, reference.type(), reference.id())
                .map(a -> result(a, itemsOf(a), false));
    }

    @Override
    @Transactional(readOnly = true)
    public int sellableQuantity(long organizationId, long branchId, long variantId, AllocationPurpose purpose) {
        Instant now = now();
        Instant limit = purpose == AllocationPurpose.ONLINE
                ? now.plus(
                        Duration.ofMinutes(settings.settingsOf(organizationId).onlineSaleCutoffMinutes()))
                : now;
        return Math.toIntExact(batches.sumSellable(organizationId, branchId, variantId, limit));
    }

    /**
     * Reservation expiry job (ADR-065): releases one reservation whose expiry has passed, as actor SYSTEM with reason
     * EXPIRED, in its own transaction with deadlock retry. Returns {@code false} if it was meanwhile consumed,
     * released or extended.
     */
    public boolean releaseIfExpired(long allocationId) {
        return retry.inTransaction("inventory.release-expired", () -> {
            Instant now = now();
            StockAllocation allocation =
                    allocations.lockForExpiryJob(allocationId).orElse(null);
            if (allocation == null
                    || allocation.getStatus() != AllocationStatus.RESERVED
                    || allocation.getExpiresAt() == null
                    || allocation.getExpiresAt().isAfter(now)) {
                return false;
            }
            doRelease(allocation, ReleaseReason.EXPIRED, actors.currentActor(), now);
            return true;
        });
    }

    /** IDs of reservations whose expiry has passed (all organizations), oldest first. */
    @Transactional(readOnly = true)
    public List<Long> expiredReservationIds(int max) {
        return allocations.findExpiredReservationIds(now(), Limit.of(max));
    }

    private AllocationResult doAllocate(AllocationRequest request) {
        long organizationId = request.organizationId();
        organizationAccess.requireActive(organizationId);
        scope.activeBranchOf(organizationId, request.branchId());
        Instant now = now();
        OrganizationSettings org = settings.settingsOf(organizationId);
        StockReference reference = request.reference();
        String hash = requestHash(request);

        // Replay shortcut (plain read, no lock); a row missed here is caught by the idempotent insert below.
        Optional<StockAllocation> known = allocations.findByOrganizationIdAndReferenceTypeAndReferenceId(
                organizationId, reference.type(), reference.id());
        if (known.isPresent()) {
            return replay(organizationId, reference, hash);
        }

        Instant limit = request.purpose() == AllocationPurpose.ONLINE
                ? now.plus(Duration.ofMinutes(org.onlineSaleCutoffMinutes()))
                : now;
        Set<Long> variantIds = new TreeSet<>(
                request.lines().stream().map(AllocationRequest.Line::variantId).toList());
        // (a) candidates without a lock, (b) lock by primary key in ascending ID order, (c) re-validate after locking
        List<Long> candidateIds = batches.findCandidateIds(organizationId, request.branchId(), variantIds, limit);
        Map<Long, List<InventoryBatch>> sellable = new TreeMap<>();
        for (long id : candidateIds) {
            batches.lockById(organizationId, id)
                    .filter(b -> b.getBranchId() == request.branchId()
                            && variantIds.contains(b.getVariantId())
                            && b.getStatus() == BatchStatus.ACTIVE
                            && b.getAvailable() > 0
                            && b.getExpiresAt().isAfter(limit))
                    .ifPresent(b -> sellable.computeIfAbsent(b.getVariantId(), v -> new ArrayList<>())
                            .add(b));
        }
        // (d) FEFO in memory: earliest expiry first, batch ID as tie-breaker (ADR-002)
        sellable.values()
                .forEach(list -> list.sort(
                        Comparator.comparing(InventoryBatch::getExpiresAt).thenComparing(InventoryBatch::getId)));

        Map<Long, Integer> left = new LinkedHashMap<>();
        sellable.values().forEach(list -> list.forEach(b -> left.put(b.getId(), b.getAvailable())));
        List<Pick> picks = new ArrayList<>();
        List<InsufficientStockException.Shortage> shortages = new ArrayList<>();
        for (int lineNo = 0; lineNo < request.lines().size(); lineNo++) {
            AllocationRequest.Line line = request.lines().get(lineNo);
            int needed = line.quantity();
            for (InventoryBatch batch : sellable.getOrDefault(line.variantId(), List.of())) {
                int take = Math.min(needed, left.get(batch.getId()));
                if (take > 0) {
                    picks.add(new Pick(lineNo, batch, take));
                    left.merge(batch.getId(), -take, Integer::sum);
                    needed -= take;
                }
                if (needed == 0) {
                    break;
                }
            }
            if (needed > 0) {
                shortages.add(new InsufficientStockException.Shortage(
                        lineNo, line.variantId(), line.quantity(), line.quantity() - needed));
            }
        }
        if (!shortages.isEmpty()) {
            throw new InsufficientStockException(shortages); // nothing was written: all-or-nothing
        }

        // All batch locks are held: now the inserts, starting with the idempotent header.
        CurrentActor actor = actors.currentActor();
        AllocationStatus status = StockAllocation.initialStatus(request.purpose());
        @Nullable
        Instant expiresAt = request.purpose() == AllocationPurpose.ONLINE
                ? now.plus(Duration.ofMinutes(org.checkoutReservationMinutes()))
                : null;
        int inserted = allocations.insertIfAbsent(
                organizationId,
                request.branchId(),
                request.purpose().name(),
                reference.type(),
                reference.id(),
                hash,
                request.lines().stream()
                        .mapToInt(AllocationRequest.Line::quantity)
                        .sum(),
                status.name(),
                expiresAt,
                now,
                actor.key());
        if (inserted == 0) {
            // the same reference committed by a concurrent call after the shortcut above: return its result
            return replay(organizationId, reference, hash);
        }
        StockAllocation header = allocations
                .lockByReference(organizationId, reference.type(), reference.id())
                .orElseThrow(() -> new IllegalStateException("allocation header of " + reference + " not found"));
        MovementKind kind =
                request.purpose() == AllocationPurpose.COUNTER ? MovementKind.SALE_OUT : MovementKind.RESERVE;
        Map<InventoryBatch, Integer> perBatch = new LinkedHashMap<>();
        picks.forEach(p -> perBatch.merge(p.batch(), p.quantity(), Integer::sum));
        perBatch.forEach((batch, quantity) -> {
            batch.apply(kind, quantity);
            movements.save(StockMovement.of(batch, kind, quantity, reference, actor, CorrelationId.current(), now));
        });
        List<StockAllocationItem> saved = picks.stream()
                .map(p -> items.save(StockAllocationItem.of(header.getId(), p.lineNo(), p.batch(), p.quantity())))
                .toList();
        return result(header, saved, false);
    }

    private AllocationResult doRelease(
            StockAllocation allocation, ReleaseReason reason, CurrentActor actor, Instant now) {
        List<StockAllocationItem> taken = itemsOf(allocation);
        List<InventoryBatch> locked = lockBatchesOf(allocation, taken);
        StockReference reference = new StockReference(allocation.getReferenceType(), allocation.getReferenceId());
        applyPerBatch(locked, taken, MovementKind.RESERVATION_RELEASE, reference, actor, now);
        allocation.release(reason, now);
        return result(allocations.save(allocation), taken, false);
    }

    private void applyPerBatch(
            List<InventoryBatch> locked,
            List<StockAllocationItem> taken,
            MovementKind kind,
            StockReference reference,
            CurrentActor actor,
            Instant now) {
        Map<Long, Integer> perBatch = taken.stream()
                .collect(Collectors.groupingBy(
                        StockAllocationItem::getBatchId, Collectors.summingInt(StockAllocationItem::getQuantity)));
        for (InventoryBatch batch : locked) {
            int quantity = perBatch.get(batch.getId());
            batch.apply(kind, quantity);
            movements.save(StockMovement.of(batch, kind, quantity, reference, actor, CorrelationId.current(), now));
        }
    }

    /** The allocation's batches, locked by primary key in ascending ID order (ADR-064). */
    private List<InventoryBatch> lockBatchesOf(StockAllocation allocation, List<StockAllocationItem> taken) {
        long organizationId = allocation.getOrganizationId();
        return taken.stream()
                .map(StockAllocationItem::getBatchId)
                .distinct()
                .sorted()
                .map(id -> batches.lockById(organizationId, id)
                        .orElseThrow(() -> new IllegalStateException(
                                "batch " + id + " of allocation " + allocation.getId() + " missing")))
                .toList();
    }

    /**
     * The stored result of an earlier call with this reference. Header and items are read with {@code FOR SHARE}
     * (this transaction's snapshot may predate them). Safe even while holding batch locks: every allocation holds all
     * its batch locks before it inserts, so nobody waits for this transaction's shared locks while holding something
     * it needs.
     */
    private AllocationResult replay(long organizationId, StockReference reference, String hash) {
        StockAllocation existing = allocations
                .findByReferenceForShare(organizationId, reference.type(), reference.id())
                .orElseThrow(() -> new IllegalStateException(
                        "allocation header of " + reference + " was rejected by the database"));
        if (!existing.getRequestHash().equals(hash)) {
            throw new BusinessRuleException(
                    InventoryErrorCode.REFERENCE_REUSED,
                    "Reference " + reference + " was already used for a different stock request.");
        }
        List<StockAllocationItem> taken = items.findAllForReplay(organizationId, existing.getId());
        return result(existing, checked(existing, taken), true);
    }

    private StockAllocation lockReservation(long organizationId, StockReference reference) {
        StockAllocation allocation = allocations
                .lockByReference(organizationId, reference.type(), reference.id())
                .orElseThrow(() -> new ResourceNotFoundException("Allocation", reference.toString()));
        if (allocation.getPurpose() != AllocationPurpose.ONLINE) {
            throw new BusinessRuleException(
                    InventoryErrorCode.RESERVATION_NOT_ACTIVE, "Allocation " + reference + " is a counter sale.");
        }
        return allocation;
    }

    private static void requireReserved(StockAllocation allocation) {
        if (allocation.getStatus() != AllocationStatus.RESERVED) {
            throw new BusinessRuleException(
                    InventoryErrorCode.RESERVATION_NOT_ACTIVE,
                    "The reservation is " + allocation.getStatus().name().toLowerCase() + ".");
        }
    }

    private static void requireActiveReservation(StockAllocation allocation, Instant now) {
        requireReserved(allocation);
        if (!allocation.isActiveReservationAt(now)) {
            throw new BusinessRuleException(
                    InventoryErrorCode.RESERVATION_EXPIRED,
                    "The reservation expired at " + allocation.getExpiresAt() + "; reserve the stock again.");
        }
    }

    /**
     * The allocation's items, read without a lock (a {@code FOR SHARE} range read here deadlocked with concurrent
     * allocations), checked against the header's total, which the caller read under the header's row lock: a read
     * snapshot older than the allocation must never lead to a partial release or sale.
     */
    private List<StockAllocationItem> itemsOf(StockAllocation allocation) {
        return checked(
                allocation,
                items.findAllByOrganizationIdAndAllocationIdOrderByLineNoAscIdAsc(
                        allocation.getOrganizationId(), allocation.getId()));
    }

    private static List<StockAllocationItem> checked(StockAllocation allocation, List<StockAllocationItem> found) {
        int total = found.stream().mapToInt(StockAllocationItem::getQuantity).sum();
        if (total != allocation.getTotalQuantity()) {
            throw new IllegalStateException("allocation " + allocation.getId() + " shows " + total + " of "
                    + allocation.getTotalQuantity() + " units: the transaction's read snapshot is older than the"
                    + " allocation; retry in a new transaction");
        }
        return found;
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static AllocationResult result(StockAllocation a, List<StockAllocationItem> taken, boolean replayed) {
        Map<Integer, List<StockAllocationItem>> byLine = taken.stream()
                .collect(Collectors.groupingBy(StockAllocationItem::getLineNo, TreeMap::new, Collectors.toList()));
        List<AllocationResult.LineAllocation> lines = byLine.entrySet().stream()
                .map(e -> new AllocationResult.LineAllocation(
                        e.getKey(),
                        e.getValue().getFirst().getVariantId(),
                        e.getValue().stream()
                                .mapToInt(StockAllocationItem::getQuantity)
                                .sum(),
                        e.getValue().stream()
                                .map(i -> new AllocationResult.BatchPick(
                                        i.getBatchId(), i.getBatchNumber(), i.getBatchExpiresAt(), i.getQuantity()))
                                .toList()))
                .toList();
        return new AllocationResult(
                a.getId(),
                new StockReference(a.getReferenceType(), a.getReferenceId()),
                a.getPurpose(),
                a.getStatus(),
                a.getExpiresAt(),
                replayed,
                lines);
    }

    /** SHA-256 of the canonical request: purpose, branch and the lines in order (line numbers are in the result). */
    static String requestHash(AllocationRequest request) {
        StringBuilder canonical = new StringBuilder()
                .append(request.purpose())
                .append('|')
                .append(request.branchId())
                .append('|');
        request.lines()
                .forEach(l -> canonical
                        .append(l.variantId())
                        .append(':')
                        .append(l.quantity())
                        .append(','));
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256")
                            .digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available", e);
        }
    }

    private record Pick(int lineNo, InventoryBatch batch, int quantity) {}
}
