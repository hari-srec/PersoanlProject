package com.bakeflow.inventory;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What an allocation took, per request line and batch (needed to split invoice lines per batch, OQ-15).
 *
 * @param expiresAt reservation expiry (ONLINE only)
 * @param replayed {@code true} when the stored result of an earlier call with the same reference was returned
 */
public record AllocationResult(
        long allocationId,
        StockReference reference,
        AllocationPurpose purpose,
        AllocationStatus status,
        @Nullable Instant expiresAt,
        boolean replayed,
        List<LineAllocation> lines) {

    public AllocationResult {
        lines = List.copyOf(lines);
    }

    /** One request line and the batches it drew from, in FEFO order. */
    public record LineAllocation(int lineNo, long variantId, int quantity, List<BatchPick> batches) {
        public LineAllocation {
            batches = List.copyOf(batches);
        }
    }

    /** Units taken from one batch. */
    public record BatchPick(long batchId, String batchNumber, Instant expiresAt, int quantity) {}
}
