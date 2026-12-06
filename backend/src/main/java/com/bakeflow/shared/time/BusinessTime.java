package com.bakeflow.shared.time;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Business-calendar helpers (ADR-005, AS-21). Instants are stored in UTC; the bakery's "business day" is the
 * calendar day in India Standard Time.
 */
public final class BusinessTime {

    /** Display and business-day time zone. */
    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Kolkata");

    private BusinessTime() {}

    /** The IST calendar date on which the instant falls, for example 2026-12-05T19:00Z → 2026-12-06. */
    public static LocalDate businessDate(Instant instant) {
        return instant.atZone(BUSINESS_ZONE).toLocalDate();
    }

    /** Today's business date according to the given clock. */
    public static LocalDate today(Clock clock) {
        return businessDate(clock.instant());
    }
}
