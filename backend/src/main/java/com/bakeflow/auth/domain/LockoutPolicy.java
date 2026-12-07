package com.bakeflow.auth.domain;

import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * Account lockout rule (ADR-040, NFR-19): {@code maxFailures} failures, each within {@code window} of the previous
 * one, lock the account for {@code duration}. A failure after a longer pause starts counting at 1 again.
 */
public final class LockoutPolicy {

    private final int maxFailures;
    private final Duration window;
    private final Duration duration;

    public LockoutPolicy(int maxFailures, Duration window, Duration duration) {
        if (maxFailures < 1 || window.isNegative() || window.isZero() || duration.isNegative() || duration.isZero()) {
            throw new IllegalArgumentException("Invalid lockout settings");
        }
        this.maxFailures = maxFailures;
        this.window = window;
        this.duration = duration;
    }

    /** The state to store after one more failed attempt. */
    public record FailureResult(
            int failedLoginCount, @Nullable Instant lockedUntil, boolean lockedNow) {}

    public FailureResult onFailure(int currentCount, @Nullable Instant lastFailedAt, Instant now) {
        boolean withinWindow =
                lastFailedAt != null && !lastFailedAt.plus(window).isBefore(now);
        int count = withinWindow ? currentCount + 1 : 1;
        if (count >= maxFailures) {
            return new FailureResult(count, now.plus(duration), true);
        }
        return new FailureResult(count, null, false);
    }
}
