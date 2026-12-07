package com.bakeflow.organization;

/**
 * What a customer gets back when a pickup order is not collected (AS-32, OQ-04). Published: other modules read it
 * through {@link OrganizationSettings}.
 */
public enum NoShowRefundPolicy {
    FULL_REFUND,
    /** Requires {@code noShowRefundPercent}, strictly between 0 and 100. */
    PARTIAL_REFUND,
    NO_REFUND
}
