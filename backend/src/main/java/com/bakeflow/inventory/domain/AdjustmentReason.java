package com.bakeflow.inventory.domain;

import java.util.Set;

/**
 * Why stock is corrected (owner decision OQ-61, ADR-066). Damage and spoilage are wastage (3.13), never adjustments.
 */
public enum AdjustmentReason {
    /** Shelf count differs from the system. */
    COUNT_CORRECTION(Set.of(AdjustmentDirection.INCREASE, AdjustmentDirection.DECREASE)),
    /** Units turned up that the system did not know about. */
    FOUND_STOCK(Set.of(AdjustmentDirection.INCREASE)),
    /** The quantity typed at receipt was wrong. */
    RECEIPT_CORRECTION(Set.of(AdjustmentDirection.INCREASE, AdjustmentDirection.DECREASE)),
    /** Units kept aside for inspection. */
    QUALITY_HOLD(Set.of(AdjustmentDirection.DECREASE)),
    /** Anything else; the comment must explain. */
    OTHER(Set.of(AdjustmentDirection.INCREASE, AdjustmentDirection.DECREASE));

    private final Set<AdjustmentDirection> allowed;

    AdjustmentReason(Set<AdjustmentDirection> allowed) {
        this.allowed = allowed;
    }

    public boolean allows(AdjustmentDirection direction) {
        return allowed.contains(direction);
    }
}
