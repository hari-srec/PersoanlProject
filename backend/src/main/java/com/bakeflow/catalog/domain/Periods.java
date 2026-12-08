package com.bakeflow.catalog.domain;

import com.bakeflow.shared.error.BusinessRuleException;
import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * Rules for contiguous, append-only effective-dated timelines (ADR-056): periods are half-open {@code [from, to)};
 * a new period starts no earlier than allowed (now / today) and strictly after the latest period's start; only the
 * last period can be cancelled, and only before it starts.
 */
public final class Periods {

    /** Clock tolerance for "effective now" instants sent by clients. */
    public static final Duration CLOCK_TOLERANCE = Duration.ofSeconds(5);

    private Periods() {}

    /** Validates the start of a new period. {@code latestStart} is the start of the newest existing period. */
    public static <T extends Comparable<? super T>> void requireNewStart(
            T newStart, T earliestAllowed, @Nullable T latestStart) {
        if (newStart.compareTo(earliestAllowed) < 0) {
            throw new BusinessRuleException(
                    CatalogErrorCode.EFFECTIVE_DATE_IN_PAST,
                    "The change cannot take effect in the past; choose now or a later time.");
        }
        if (latestStart != null && newStart.compareTo(latestStart) <= 0) {
            throw new BusinessRuleException(
                    CatalogErrorCode.PERIOD_CONFLICT,
                    "A change must start after the latest existing one (" + latestStart
                            + "). Cancel a scheduled change first to replace it.");
        }
    }

    /** Validates cancelling a period: it must be the latest one and not have started yet. */
    public static <T extends Comparable<? super T>> void requireCancellable(boolean latest, T start, T now) {
        if (!latest || start.compareTo(now) <= 0) {
            throw new BusinessRuleException(
                    CatalogErrorCode.PERIOD_NOT_CANCELLABLE,
                    "Only the latest change can be cancelled, and only before it takes effect.");
        }
    }

    /** {@code [from, to)} contains {@code at}. */
    public static <T extends Comparable<? super T>> boolean contains(T from, @Nullable T to, T at) {
        return from.compareTo(at) <= 0 && (to == null || at.compareTo(to) < 0);
    }

    public static <T extends Comparable<? super T>> PeriodStatus status(T from, @Nullable T to, T now) {
        if (from.compareTo(now) > 0) {
            return PeriodStatus.SCHEDULED;
        }
        return to == null || now.compareTo(to) < 0 ? PeriodStatus.CURRENT : PeriodStatus.PAST;
    }

    /** The start of a new instant period: {@code requested} or now; "now" minus the tolerance is the earliest. */
    public static Instant startOrNow(@Nullable Instant requested, Instant now) {
        return requested == null ? now : requested;
    }
}
