package com.bakeflow.auth.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class LockoutPolicyTest {

    private static final Instant NOW = Instant.parse("2026-12-07T09:00:00Z");
    private final LockoutPolicy policy = new LockoutPolicy(5, Duration.ofMinutes(15), Duration.ofMinutes(15));

    @Test
    void firstFailureCountsOne() {
        assertThat(policy.onFailure(0, null, NOW)).isEqualTo(new LockoutPolicy.FailureResult(1, null, false));
    }

    @Test
    void failureWithinTheWindowIncrements() {
        assertThat(policy.onFailure(2, NOW.minus(Duration.ofMinutes(15)), NOW).failedLoginCount())
                .isEqualTo(3);
    }

    @Test
    void failureAfterTheWindowStartsAgainAtOne() {
        assertThat(policy.onFailure(4, NOW.minus(Duration.ofMinutes(15)).minusSeconds(1), NOW))
                .isEqualTo(new LockoutPolicy.FailureResult(1, null, false));
    }

    @Test
    void fifthFailureLocksForFifteenMinutes() {
        assertThat(policy.onFailure(4, NOW.minusSeconds(30), NOW))
                .isEqualTo(new LockoutPolicy.FailureResult(5, NOW.plus(Duration.ofMinutes(15)), true));
    }

    @Test
    void customLimitsAreHonouredAndInvalidOnesRejected() {
        LockoutPolicy strict = new LockoutPolicy(3, Duration.ofMinutes(5), Duration.ofHours(1));
        assertThat(strict.onFailure(2, NOW.minusSeconds(10), NOW).lockedUntil())
                .isEqualTo(NOW.plus(Duration.ofHours(1)));
        assertThatThrownBy(() -> new LockoutPolicy(0, Duration.ofMinutes(1), Duration.ofMinutes(1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
