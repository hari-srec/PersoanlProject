package com.bakeflow.organization.domain;

import com.bakeflow.organization.NoShowRefundPolicy;
import com.bakeflow.shared.domain.BaseEntity;
import com.bakeflow.shared.domain.OrganizationOwned;
import com.bakeflow.shared.money.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Typed organization settings, exactly one row per organization (FR-ADM-16, ADR-044). The ranges mirror the
 * database checks of {@code organization_setting}.
 */
@Entity
@Table(name = "organization_setting")
public class OrganizationSetting extends BaseEntity implements OrganizationOwned {

    public static final int DEFAULT_ADJUSTMENT_QTY_THRESHOLD = 5;
    public static final BigDecimal DEFAULT_ADJUSTMENT_VALUE_THRESHOLD = Money.of("500.00");
    public static final int DEFAULT_CHECKOUT_RESERVATION_MINUTES = 15;
    public static final int DEFAULT_ONLINE_SALE_CUTOFF_MINUTES = 120;
    public static final int DEFAULT_NEAR_EXPIRY_HOURS = 4;

    private static final BigDecimal MAX_VALUE_THRESHOLD = Money.of("1000000");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    @Column(name = "organization_id", nullable = false, updatable = false)
    private Long organizationId;

    @Column(name = "adjustment_approval_qty_threshold", nullable = false)
    private int adjustmentApprovalQtyThreshold;

    @Column(name = "adjustment_approval_value_threshold", nullable = false, precision = 12, scale = 2)
    private BigDecimal adjustmentApprovalValueThreshold;

    @Column(name = "checkout_reservation_minutes", nullable = false)
    private int checkoutReservationMinutes;

    @Column(name = "online_sale_cutoff_minutes", nullable = false)
    private int onlineSaleCutoffMinutes;

    @Column(name = "near_expiry_hours", nullable = false)
    private int nearExpiryHours;

    @Enumerated(EnumType.STRING)
    @Column(name = "no_show_refund_policy", nullable = false, length = 30)
    private NoShowRefundPolicy noShowRefundPolicy;

    @Column(name = "no_show_refund_percent", precision = 5, scale = 2)
    private @Nullable BigDecimal noShowRefundPercent;

    protected OrganizationSetting() {
        // for JPA
        this.organizationId = 0L;
        this.adjustmentApprovalValueThreshold = DEFAULT_ADJUSTMENT_VALUE_THRESHOLD;
        this.noShowRefundPolicy = NoShowRefundPolicy.FULL_REFUND;
    }

    private OrganizationSetting(Long organizationId) {
        this.organizationId = Objects.requireNonNull(organizationId, "organizationId");
        this.adjustmentApprovalQtyThreshold = DEFAULT_ADJUSTMENT_QTY_THRESHOLD;
        this.adjustmentApprovalValueThreshold = DEFAULT_ADJUSTMENT_VALUE_THRESHOLD;
        this.checkoutReservationMinutes = DEFAULT_CHECKOUT_RESERVATION_MINUTES;
        this.onlineSaleCutoffMinutes = DEFAULT_ONLINE_SALE_CUTOFF_MINUTES;
        this.nearExpiryHours = DEFAULT_NEAR_EXPIRY_HOURS;
        this.noShowRefundPolicy = NoShowRefundPolicy.FULL_REFUND;
        this.noShowRefundPercent = null;
    }

    /** The default settings of a new organization (data-dictionary §5). */
    public static OrganizationSetting defaultsFor(Long organizationId) {
        return new OrganizationSetting(organizationId);
    }

    /** Replaces all settings after validating every range; nothing changes when a value is invalid. */
    public void update(
            int adjustmentApprovalQtyThreshold,
            BigDecimal adjustmentApprovalValueThreshold,
            int checkoutReservationMinutes,
            int onlineSaleCutoffMinutes,
            int nearExpiryHours,
            NoShowRefundPolicy noShowRefundPolicy,
            @Nullable BigDecimal noShowRefundPercent) {
        requireBetween(adjustmentApprovalQtyThreshold, 0, 10_000, "adjustmentApprovalQtyThreshold");
        BigDecimal value = Money.round(adjustmentApprovalValueThreshold);
        if (value.signum() < 0 || value.compareTo(MAX_VALUE_THRESHOLD) > 0) {
            throw new IllegalArgumentException("adjustmentApprovalValueThreshold must be between 0 and 1000000");
        }
        requireBetween(checkoutReservationMinutes, 5, 60, "checkoutReservationMinutes");
        requireBetween(onlineSaleCutoffMinutes, 0, 1440, "onlineSaleCutoffMinutes");
        requireBetween(nearExpiryHours, 1, 72, "nearExpiryHours");
        Objects.requireNonNull(noShowRefundPolicy, "noShowRefundPolicy");
        BigDecimal percent = validatePercent(noShowRefundPolicy, noShowRefundPercent);

        this.adjustmentApprovalQtyThreshold = adjustmentApprovalQtyThreshold;
        this.adjustmentApprovalValueThreshold = value;
        this.checkoutReservationMinutes = checkoutReservationMinutes;
        this.onlineSaleCutoffMinutes = onlineSaleCutoffMinutes;
        this.nearExpiryHours = nearExpiryHours;
        this.noShowRefundPolicy = noShowRefundPolicy;
        this.noShowRefundPercent = percent;
    }

    private static @Nullable BigDecimal validatePercent(NoShowRefundPolicy policy, @Nullable BigDecimal percent) {
        if (policy != NoShowRefundPolicy.PARTIAL_REFUND) {
            if (percent != null) {
                throw new IllegalArgumentException("noShowRefundPercent is allowed only for PARTIAL_REFUND");
            }
            return null;
        }
        if (percent == null) {
            throw new IllegalArgumentException("noShowRefundPercent is required for PARTIAL_REFUND");
        }
        BigDecimal rounded = Money.round(percent);
        if (rounded.signum() <= 0 || rounded.compareTo(HUNDRED) >= 0) {
            throw new IllegalArgumentException("noShowRefundPercent must be greater than 0 and less than 100");
        }
        return rounded;
    }

    private static void requireBetween(int value, int min, int max, String field) {
        if (value < min || value > max) {
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
        }
    }

    @Override
    public Long getOrganizationId() {
        return organizationId;
    }

    public int getAdjustmentApprovalQtyThreshold() {
        return adjustmentApprovalQtyThreshold;
    }

    public BigDecimal getAdjustmentApprovalValueThreshold() {
        return adjustmentApprovalValueThreshold;
    }

    public int getCheckoutReservationMinutes() {
        return checkoutReservationMinutes;
    }

    public int getOnlineSaleCutoffMinutes() {
        return onlineSaleCutoffMinutes;
    }

    public int getNearExpiryHours() {
        return nearExpiryHours;
    }

    public NoShowRefundPolicy getNoShowRefundPolicy() {
        return noShowRefundPolicy;
    }

    public @Nullable BigDecimal getNoShowRefundPercent() {
        return noShowRefundPercent;
    }
}
