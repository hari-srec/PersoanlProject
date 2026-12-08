package com.bakeflow.organization.api.dto;

import com.bakeflow.organization.NoShowRefundPolicy;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/**
 * Body of {@code PUT /api/v1/organization/settings}; ranges equal the database checks (data-dictionary §5). The
 * percent rule (required for and only for {@code PARTIAL_REFUND}) is checked by the service.
 */
public record OrganizationSettingsUpdateRequest(
        @NotNull @Min(0) @Max(10_000) Integer adjustmentApprovalQtyThreshold,

        @NotNull @DecimalMin("0.00") @DecimalMax("1000000.00") @Digits(integer = 7, fraction = 2)
        BigDecimal adjustmentApprovalValueThreshold,

        @NotNull @Min(5) @Max(60) Integer checkoutReservationMinutes,
        @NotNull @Min(0) @Max(1440) Integer onlineSaleCutoffMinutes,
        @NotNull @Min(1) @Max(72) Integer nearExpiryHours,
        @NotNull NoShowRefundPolicy noShowRefundPolicy,

        @DecimalMin(value = "0", inclusive = false)
        @DecimalMax(value = "100", inclusive = false)
        @Digits(integer = 2, fraction = 2)
        @Nullable
        BigDecimal noShowRefundPercent,

        @NotNull @PositiveOrZero Long version) {}
