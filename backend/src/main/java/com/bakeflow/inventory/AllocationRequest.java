package com.bakeflow.inventory;

import java.util.List;
import java.util.Objects;

/**
 * A request to take stock at one branch (ADR-065). Lines are processed in variant ID order (ADR-064); several lines
 * may name the same variant.
 */
public record AllocationRequest(
        long organizationId, long branchId, AllocationPurpose purpose, StockReference reference, List<Line> lines) {

    public static final int MAX_LINES = 100;
    public static final int MAX_LINE_QUANTITY = 10_000;

    /** One requested variant and quantity (whole units, AS-39). */
    public record Line(long variantId, int quantity) {
        public Line {
            if (variantId <= 0) {
                throw new IllegalArgumentException("variantId must be positive");
            }
            if (quantity < 1 || quantity > MAX_LINE_QUANTITY) {
                throw new IllegalArgumentException("quantity must be 1-" + MAX_LINE_QUANTITY);
            }
        }
    }

    public AllocationRequest {
        Objects.requireNonNull(purpose, "purpose");
        Objects.requireNonNull(reference, "reference");
        lines = List.copyOf(Objects.requireNonNull(lines, "lines"));
        if (lines.isEmpty() || lines.size() > MAX_LINES) {
            throw new IllegalArgumentException("an allocation needs 1-" + MAX_LINES + " lines");
        }
    }
}
