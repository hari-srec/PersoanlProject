package com.bakeflow.organization.domain;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Opening hours of one weekday in local IST time (ADR-046): either closed all day (no times) or open from
 * {@code opensAt} to a later {@code closesAt} on the same day (no overnight opening).
 */
public record DailyHours(
        DayOfWeek day,
        boolean closed,
        @Nullable LocalTime opensAt,
        @Nullable LocalTime closesAt) {

    public DailyHours {
        Objects.requireNonNull(day, "day");
        if (closed && (opensAt != null || closesAt != null)) {
            throw new IllegalArgumentException(day + ": a closed day has no opening times");
        }
        if (!closed && (opensAt == null || closesAt == null)) {
            throw new IllegalArgumentException(day + ": opensAt and closesAt are required on an open day");
        }
        if (!closed && !opensAt.isBefore(closesAt)) {
            throw new IllegalArgumentException(day + ": opensAt must be before closesAt");
        }
    }

    public static DailyHours open(DayOfWeek day, LocalTime opensAt, LocalTime closesAt) {
        return new DailyHours(day, false, opensAt, closesAt);
    }

    public static DailyHours closedOn(DayOfWeek day) {
        return new DailyHours(day, true, null, null);
    }
}
