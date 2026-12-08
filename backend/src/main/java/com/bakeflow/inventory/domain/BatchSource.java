package com.bakeflow.inventory.domain;

/** How a batch came into the branch (ADR-062). */
public enum BatchSource {
    /** Bought-in goods received from outside (3.4). */
    RECEIPT,
    /** Baked at the branch (3.7). */
    PRODUCTION,
    /** Arrived from another branch, keeping identity and expiry (3.14, BR-11). */
    TRANSFER_IN
}
