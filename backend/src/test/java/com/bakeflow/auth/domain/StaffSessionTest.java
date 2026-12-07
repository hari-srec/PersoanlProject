package com.bakeflow.auth.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class StaffSessionTest {

    private static final Instant NOW = Instant.parse("2026-12-07T05:00:00Z");
    private static final Duration TWELVE_HOURS = Duration.ofHours(12);
    private static final String HASH = "a".repeat(64);

    private static StaffUser savedStaff() {
        StaffUser staff =
                StaffUser.create(1L, TestRoles.branchStaff(), "priya", "Priya", null, "{bcrypt}x", NOW, false);
        ReflectionTestUtils.setField(staff, "id", 21L);
        return staff;
    }

    @Test
    void startSetsAbsoluteExpiryAndCreator() {
        StaffSession session = StaffSession.start(savedStaff(), NOW, TWELVE_HOURS, "Mozilla/5.0", "203.0.113.7");

        assertThat(session.getExpiresAt()).isEqualTo(NOW.plus(TWELVE_HOURS));
        assertThat(session.getCreatedAt()).isEqualTo(NOW);
        assertThat(session.getCreatedBy()).isEqualTo("STAFF:21");
        assertThat(session.getUserAgent()).isEqualTo("Mozilla/5.0");
        assertThat(session.getClientIp()).isEqualTo("203.0.113.7");
    }

    @Test
    void truncatesLongUserAgentAndDropsOverlongIp() {
        StaffSession session = StaffSession.start(savedStaff(), NOW, TWELVE_HOURS, "x".repeat(400), "1".repeat(46));

        assertThat(session.getUserAgent()).hasSize(255);
        assertThat(session.getClientIp()).isNull();
    }

    @Test
    void requiresASavedStaffUserAndPositiveLifetime() {
        StaffUser unsaved =
                StaffUser.create(1L, TestRoles.branchStaff(), "priya", "Priya", null, "{bcrypt}x", NOW, false);
        assertThatThrownBy(() -> StaffSession.start(unsaved, NOW, TWELVE_HOURS, null, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> StaffSession.start(savedStaff(), NOW, Duration.ZERO, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void activeUntilExpiryOrRevocation() {
        StaffSession session = StaffSession.start(savedStaff(), NOW, TWELVE_HOURS, null, null);

        assertThat(session.isActiveAt(NOW.plus(TWELVE_HOURS).minusMillis(1))).isTrue();
        assertThat(session.isActiveAt(NOW.plus(TWELVE_HOURS))).isFalse();

        assertThat(session.revoke(SessionRevocationReason.LOGOUT, NOW.plusSeconds(10)))
                .isTrue();
        assertThat(session.isActiveAt(NOW.plusSeconds(11))).isFalse();
    }

    @Test
    void revokedOnlyOnceAndKeepsTheFirstReason() {
        StaffSession session = StaffSession.start(savedStaff(), NOW, TWELVE_HOURS, null, null);
        session.revoke(SessionRevocationReason.REUSE_DETECTED, NOW.plusSeconds(1));

        assertThat(session.revoke(SessionRevocationReason.LOGOUT, NOW.plusSeconds(2)))
                .isFalse();
        assertThat(session.getRevokedReason()).isEqualTo(SessionRevocationReason.REUSE_DETECTED);
        assertThat(session.getRevokedAt()).isEqualTo(NOW.plusSeconds(1));
    }

    @Test
    void refreshTokenExpiresWithItsSessionAndIsUsedOnce() {
        StaffSession session = StaffSession.start(savedStaff(), NOW, TWELVE_HOURS, null, null);
        StaffRefreshToken token = StaffRefreshToken.issue(session, HASH, NOW.plusSeconds(5));

        assertThat(token.getExpiresAt()).isEqualTo(session.getExpiresAt());
        assertThat(token.getCreatedBy()).isEqualTo("STAFF:21");
        assertThat(token.isExpiredAt(session.getExpiresAt())).isTrue();
        assertThat(token.isUsed()).isFalse();

        token.markUsed(NOW.plusSeconds(60));
        assertThat(token.isUsed()).isTrue();
        assertThatThrownBy(() -> token.markUsed(NOW.plusSeconds(61))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void refreshTokenHashMustBeLowerCaseHex() {
        StaffSession session = StaffSession.start(savedStaff(), NOW, TWELVE_HOURS, null, null);
        assertThatThrownBy(() -> StaffRefreshToken.issue(session, "A".repeat(64), NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> StaffRefreshToken.issue(session, "a".repeat(63), NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
