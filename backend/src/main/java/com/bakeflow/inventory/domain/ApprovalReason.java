package com.bakeflow.inventory.domain;

/**
 * Why an adjustment needs approval (ADR-066). {@link #VALUE} and {@link #NO_COST} reveal cost information, so the
 * reason is shown only to callers with {@code CATALOG_COST_VIEW} (ADR-057).
 */
public enum ApprovalReason {
    QUANTITY,
    VALUE,
    NO_COST
}
