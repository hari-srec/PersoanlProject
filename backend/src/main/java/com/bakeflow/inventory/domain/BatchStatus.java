package com.bakeflow.inventory.domain;

/**
 * Stored batch status (ADR-062). Only {@link #ACTIVE} batches are allocated, and expiry is always checked from
 * {@code expires_at} as well (ADR-013).
 */
public enum BatchStatus {
    /** Has stock (available or reserved). */
    ACTIVE,
    /** Available and reserved are both 0; set automatically. */
    DEPLETED,
    /** Set by the expiry job (3.6); write-off pending. */
    EXPIRED,
    /** Blocked by a manager (FR-BR-34, later). */
    BLOCKED
}
