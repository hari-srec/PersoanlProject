package com.bakeflow.organization;

import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/**
 * An organization's settings as other modules see them (ADR-044), read through {@link OrganizationSettingsApi}.
 * Money and percentages are {@link BigDecimal} with scale 2.
 *
 * @param adjustmentApprovalQtyThreshold stock adjustments above this many units need approval (3.6)
 * @param adjustmentApprovalValueThreshold … or above this value in ₹ (3.6)
 * @param checkoutReservationMinutes how long checkout holds stock before payment (3.10)
 * @param onlineSaleCutoffMinutes batches expiring within this many minutes are not sold online (3.9)
 * @param nearExpiryHours batches expiring within this many hours are "near expiry" in inventory alerts (3.6)
 * @param noShowRefundPolicy refund for uncollected pickup orders (3.11)
 * @param noShowRefundPercent set only for {@link NoShowRefundPolicy#PARTIAL_REFUND}
 */
public record OrganizationSettings(
        int adjustmentApprovalQtyThreshold,
        BigDecimal adjustmentApprovalValueThreshold,
        int checkoutReservationMinutes,
        int onlineSaleCutoffMinutes,
        int nearExpiryHours,
        NoShowRefundPolicy noShowRefundPolicy,
        @Nullable BigDecimal noShowRefundPercent) {}
