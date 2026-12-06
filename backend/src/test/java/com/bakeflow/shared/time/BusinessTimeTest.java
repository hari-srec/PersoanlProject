package com.bakeflow.shared.time;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class BusinessTimeTest {

    @Test
    void utcEveningIsNextBusinessDayInIndia() {
        // 18:30 UTC = 00:00 IST next day
        assertThat(BusinessTime.businessDate(Instant.parse("2026-12-05T18:30:00Z")))
                .isEqualTo(LocalDate.of(2026, 12, 6));
        assertThat(BusinessTime.businessDate(Instant.parse("2026-12-05T18:29:59Z")))
                .isEqualTo(LocalDate.of(2026, 12, 5));
    }

    @Test
    void todayUsesTheGivenClock() {
        Clock clock = Clock.fixed(Instant.parse("2026-03-31T19:00:00Z"), ZoneOffset.UTC);
        assertThat(BusinessTime.today(clock)).isEqualTo(LocalDate.of(2026, 4, 1));
    }
}
