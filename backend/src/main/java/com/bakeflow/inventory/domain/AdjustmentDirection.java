package com.bakeflow.inventory.domain;

/** Whether an adjustment adds or removes units (ADR-066). */
public enum AdjustmentDirection {
    INCREASE,
    DECREASE;

    /** The ledger movement written when an adjustment in this direction is applied. */
    public MovementKind movement() {
        return this == INCREASE ? MovementKind.ADJUSTMENT_IN : MovementKind.ADJUSTMENT_OUT;
    }
}
