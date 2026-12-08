package com.bakeflow.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bakeflow.shared.error.BakeFlowException;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** ADR-056 timeline rules. */
class PeriodsTest {

    private static final Instant NOW = Instant.parse("2026-12-08T05:30:00Z");

    @Test
    void newStartMustNotBeInThePastAndMustFollowTheLatestStart() {
        assertThatNoException().isThrownBy(() -> Periods.requireNewStart(NOW, NOW, null));
        assertThatNoException().isThrownBy(() -> Periods.requireNewStart(NOW, NOW, NOW.minusSeconds(3600)));
        assertThatThrownBy(() -> Periods.requireNewStart(NOW.minusSeconds(1), NOW, null))
                .isInstanceOf(BakeFlowException.class)
                .extracting(e -> ((BakeFlowException) e).getErrorCode())
                .isEqualTo(CatalogErrorCode.EFFECTIVE_DATE_IN_PAST);
        assertThatThrownBy(() -> Periods.requireNewStart(NOW, NOW, NOW))
                .extracting(e -> ((BakeFlowException) e).getErrorCode())
                .isEqualTo(CatalogErrorCode.PERIOD_CONFLICT);
        assertThatThrownBy(() -> Periods.requireNewStart(NOW, NOW, NOW.plusSeconds(60)))
                .as("a scheduled change must be cancelled before an earlier one can be added")
                .extracting(e -> ((BakeFlowException) e).getErrorCode())
                .isEqualTo(CatalogErrorCode.PERIOD_CONFLICT);
    }

    @Test
    void worksWithIstDatesForGstRates() {
        LocalDate today = LocalDate.of(2026, 12, 8);
        assertThatNoException().isThrownBy(() -> Periods.requireNewStart(today, today, today.minusDays(30)));
        assertThatThrownBy(() -> Periods.requireNewStart(today.minusDays(1), today, null))
                .extracting(e -> ((BakeFlowException) e).getErrorCode())
                .isEqualTo(CatalogErrorCode.EFFECTIVE_DATE_IN_PAST);
    }

    @Test
    void onlyTheLatestNotYetStartedPeriodCanBeCancelled() {
        assertThatNoException().isThrownBy(() -> Periods.requireCancellable(true, NOW.plusSeconds(1), NOW));
        for (Runnable bad : new Runnable[] {
            () -> Periods.requireCancellable(false, NOW.plusSeconds(60), NOW),
            () -> Periods.requireCancellable(true, NOW, NOW),
            () -> Periods.requireCancellable(true, NOW.minusSeconds(1), NOW)
        }) {
            assertThatThrownBy(bad::run)
                    .extracting(e -> ((BakeFlowException) e).getErrorCode())
                    .isEqualTo(CatalogErrorCode.PERIOD_NOT_CANCELLABLE);
        }
    }

    @Test
    void halfOpenContainmentAndStatus() {
        Instant from = NOW;
        Instant to = NOW.plusSeconds(3600);
        assertThat(Periods.contains(from, to, from)).as("start included").isTrue();
        assertThat(Periods.contains(from, to, to)).as("end excluded").isFalse();
        assertThat(Periods.contains(from, to, from.minusNanos(1000))).isFalse();
        assertThat(Periods.contains(from, null, NOW.plusSeconds(999_999)))
                .as("open-ended")
                .isTrue();

        assertThat(Periods.status(from, to, NOW.minusSeconds(1))).isEqualTo(PeriodStatus.SCHEDULED);
        assertThat(Periods.status(from, to, NOW)).isEqualTo(PeriodStatus.CURRENT);
        assertThat(Periods.status(from, to, to)).isEqualTo(PeriodStatus.PAST);
        assertThat(Periods.status(from, null, to)).isEqualTo(PeriodStatus.CURRENT);
        assertThat(Periods.startOrNow(null, NOW)).isEqualTo(NOW);
        assertThat(Periods.startOrNow(to, NOW)).isEqualTo(to);
    }
}
