package com.bakeflow.inventory;

import java.time.Instant;
import java.util.Optional;

/**
 * Published stock API for billing (3.8) and online orders (3.10), inventory-api.md §6, ADR-065. Every method joins
 * the caller's transaction; the caller owns deadlock retries (ADR-064) and checks sellability and pricing through
 * {@code CatalogApi}. IDs of another organization behave like unknown IDs.
 */
public interface InventoryApi {

    /**
     * Takes stock FEFO from sellable batches, all-or-nothing and idempotent per reference: COUNTER sells now, ONLINE
     * reserves until the organization's checkout reservation time has passed.
     *
     * @throws InsufficientStockException if any line cannot be filled (nothing changes)
     * @throws com.bakeflow.shared.error.BusinessRuleException {@code INVENTORY_REFERENCE_REUSED} for the same
     *     reference with a different request, {@code INVENTORY_BRANCH_INACTIVE} for an inactive branch
     */
    AllocationResult allocate(AllocationRequest request);

    /** Returns a reservation's units to available (BR-10). Releasing a released reservation changes nothing. */
    AllocationResult release(long organizationId, StockReference reference, ReleaseReason reason);

    /** Turns an unexpired reservation into a sale (AS-14); every reserved batch must still be unexpired (BR-05). */
    AllocationResult consumeReservation(long organizationId, StockReference reference);

    /** Moves an unexpired reservation's expiry later (after payment, AS-38). */
    AllocationResult extendReservation(long organizationId, StockReference reference, Instant until);

    Optional<AllocationResult> findAllocation(long organizationId, StockReference reference);

    /** Units that {@link #allocate} could take right now for the purpose (POS display, "only N left" online). */
    int sellableQuantity(long organizationId, long branchId, long variantId, AllocationPurpose purpose);
}
