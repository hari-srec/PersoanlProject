package com.bakeflow.inventory.domain;

/** Lifecycle of a stock adjustment (ADR-066). */
public enum AdjustmentStatus {
    APPLIED,
    PENDING,
    REJECTED,
    CANCELLED,
    EXPIRED
}
