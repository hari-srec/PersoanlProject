package com.bakeflow.inventory;

/** State of an allocation (ADR-065). COUNTER allocations are always {@link #SOLD}. */
public enum AllocationStatus {
    SOLD,
    RESERVED,
    RELEASED,
    CONSUMED
}
