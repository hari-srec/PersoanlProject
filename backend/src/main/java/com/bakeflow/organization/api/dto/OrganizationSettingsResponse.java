package com.bakeflow.organization.api.dto;

import com.bakeflow.organization.NoShowRefundPolicy;
import java.math.BigDecimal;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** organization-api.md §3. Decimals are written as strings ({@code "500.00"}). */
public record OrganizationSettingsResponse(
        int adjustmentApprovalQtyThreshold,
        BigDecimal adjustmentApprovalValueThreshold,
        int checkoutReservationMinutes,
        int onlineSaleCutoffMinutes,
        int nearExpiryHours,
        NoShowRefundPolicy noShowRefundPolicy,
        @Nullable BigDecimal noShowRefundPercent,
        long version,
        Instant updatedAt) {}
