package com.bakeflow.inventory;

/** Why a reservation was released (BR-10). */
public enum ReleaseReason {
    CANCELLED,
    PAYMENT_FAILED,
    EXPIRED,
    NO_SHOW,
    OTHER
}
