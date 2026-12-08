package com.bakeflow.organization.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.bakeflow.organization.NoShowRefundPolicy;
import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class OrganizationSettingTest {

    private final OrganizationSetting setting = OrganizationSetting.defaultsFor(7L);

    @Test
    void defaults() {
        assertThat(setting.getOrganizationId()).isEqualTo(7L);
        assertThat(setting.getAdjustmentApprovalQtyThreshold()).isEqualTo(5);
        assertThat(setting.getAdjustmentApprovalValueThreshold()).isEqualByComparingTo("500.00");
        assertThat(setting.getAdjustmentApprovalValueThreshold().scale()).isEqualTo(2);
        assertThat(setting.getCheckoutReservationMinutes()).isEqualTo(15);
        assertThat(setting.getOnlineSaleCutoffMinutes()).isEqualTo(120);
        assertThat(setting.getNoShowRefundPolicy()).isEqualTo(NoShowRefundPolicy.FULL_REFUND);
        assertThat(setting.getNoShowRefundPercent()).isNull();
    }

    @ParameterizedTest(name = "qty {0}, value {1}, reservation {2}, cutoff {3}")
    @CsvSource({"0, 0, 5, 0", "10000, 1000000, 60, 1440", "5, 500.005, 15, 120"})
    void acceptsRangeBoundaries(int qty, String value, int reservation, int cutoff) {
        setting.update(qty, new BigDecimal(value), reservation, cutoff, 4, NoShowRefundPolicy.NO_REFUND, null);

        assertThat(setting.getAdjustmentApprovalQtyThreshold()).isEqualTo(qty);
        assertThat(setting.getAdjustmentApprovalValueThreshold().scale()).isEqualTo(2);
        assertThat(setting.getCheckoutReservationMinutes()).isEqualTo(reservation);
        assertThat(setting.getOnlineSaleCutoffMinutes()).isEqualTo(cutoff);
        assertThat(setting.getNoShowRefundPolicy()).isEqualTo(NoShowRefundPolicy.NO_REFUND);
    }

    @ParameterizedTest(name = "qty {0}, value {1}, reservation {2}, cutoff {3} -> {4}")
    @CsvSource({
        "-1, 0, 15, 120, adjustmentApprovalQtyThreshold",
        "10001, 0, 15, 120, adjustmentApprovalQtyThreshold",
        "5, -0.01, 15, 120, adjustmentApprovalValueThreshold",
        "5, 1000000.01, 15, 120, adjustmentApprovalValueThreshold",
        "5, 500, 4, 120, checkoutReservationMinutes",
        "5, 500, 61, 120, checkoutReservationMinutes",
        "5, 500, 15, -1, onlineSaleCutoffMinutes",
        "5, 500, 15, 1441, onlineSaleCutoffMinutes"
    })
    void rejectsValuesOutsideTheRangesAndChangesNothing(
            int qty, String value, int reservation, int cutoff, String field) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> setting.update(
                        qty, new BigDecimal(value), reservation, cutoff, 4, NoShowRefundPolicy.FULL_REFUND, null))
                .withMessageStartingWith(field);
        defaults();
    }

    @ParameterizedTest(name = "near-expiry hours {0}")
    @CsvSource({"0", "73"})
    void nearExpiryHoursMustBeOneToSeventyTwo(int hours) {
        assertThatIllegalArgumentException()
                .isThrownBy(() ->
                        setting.update(5, new BigDecimal("500"), 15, 120, hours, NoShowRefundPolicy.FULL_REFUND, null))
                .withMessageStartingWith("nearExpiryHours");
        setting.update(5, new BigDecimal("500"), 15, 120, 72, NoShowRefundPolicy.FULL_REFUND, null);
        assertThat(setting.getNearExpiryHours()).isEqualTo(72);
    }

    @Test
    void partialRefundRequiresAPercentBetweenZeroAndHundredExclusive() {
        setting.update(5, new BigDecimal("500"), 15, 120, 4, NoShowRefundPolicy.PARTIAL_REFUND, new BigDecimal("50"));
        assertThat(setting.getNoShowRefundPercent()).isEqualByComparingTo("50.00");

        assertPercentRejected(NoShowRefundPolicy.PARTIAL_REFUND, null, "required");
        assertPercentRejected(NoShowRefundPolicy.PARTIAL_REFUND, new BigDecimal("0"), "greater than 0");
        assertPercentRejected(NoShowRefundPolicy.PARTIAL_REFUND, new BigDecimal("100"), "less than 100");
        assertPercentRejected(NoShowRefundPolicy.PARTIAL_REFUND, new BigDecimal("0.001"), "greater than 0");
        setting.update(
                5, new BigDecimal("500"), 15, 120, 4, NoShowRefundPolicy.PARTIAL_REFUND, new BigDecimal("99.99"));
        assertThat(setting.getNoShowRefundPercent()).isEqualByComparingTo("99.99");
    }

    @Test
    void otherPoliciesForbidAPercent() {
        assertPercentRejected(NoShowRefundPolicy.FULL_REFUND, new BigDecimal("50"), "only for PARTIAL_REFUND");
        assertPercentRejected(NoShowRefundPolicy.NO_REFUND, new BigDecimal("50"), "only for PARTIAL_REFUND");
    }

    private void assertPercentRejected(NoShowRefundPolicy policy, @Nullable BigDecimal percent, String message) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> setting.update(5, new BigDecimal("500"), 15, 120, 4, policy, percent))
                .withMessageContaining(message);
    }
}
