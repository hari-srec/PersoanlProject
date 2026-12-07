package com.bakeflow.auth.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.auth.TestStaff;
import com.bakeflow.auth.domain.SessionRevocationReason;
import com.bakeflow.auth.domain.StaffRefreshToken;
import com.bakeflow.auth.domain.StaffSession;
import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.auth.infrastructure.persistence.RoleRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffRefreshTokenRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffSessionRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import com.bakeflow.support.IntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

@IntegrationTest
class StaffRepositoriesIT {

    @Autowired
    StaffUserRepository staffUsers;

    @Autowired
    RoleRepository roles;

    @Autowired
    StaffSessionRepository sessions;

    @Autowired
    StaffRefreshTokenRepository tokens;

    @Autowired
    TransactionTemplate tx;

    @Test
    void savesStaffWithAuditColumnsAndFindsByNormalisedUsername() {
        StaffUser saved = TestStaff.create(staffUsers, roles, "BRANCH_MANAGER", "karthik");

        StaffUser found = tx.execute(status -> {
            StaffUser s = staffUsers
                    .findByUsernameWithRole(StaffUser.normaliseUsername(
                            "  " + saved.getUsername().toUpperCase()))
                    .orElseThrow();
            s.getRole().getCode(); // initialise inside the transaction
            return s;
        });

        assertThat(found).isNotNull();
        assertThat(found.getId()).isEqualTo(saved.getId());
        assertThat(found.getRole().getCode()).isEqualTo("BRANCH_MANAGER");
        assertThat(found.getCreatedBy()).isEqualTo("SYSTEM");
        assertThat(found.getVersion()).isZero();
        assertThat(found.isActive()).isTrue();
    }

    @Test
    void loginBookkeepingDoesNotChangeVersionOrUpdatedColumns() {
        StaffUser saved = TestStaff.create(staffUsers, roles, "BRANCH_STAFF", "priya");
        long id = saved.getId();
        Instant failedAt = TestStaff.now();
        Instant lockedUntil = failedAt.plus(Duration.ofMinutes(15));

        tx.executeWithoutResult(status -> staffUsers.recordFailedLogin(id, 5, failedAt, lockedUntil));
        StaffUser afterFailure = staffUsers.findById(id).orElseThrow();

        assertThat(afterFailure.getFailedLoginCount()).isEqualTo(5);
        assertThat(afterFailure.getLastFailedLoginAt()).isEqualTo(failedAt);
        assertThat(afterFailure.getLockedUntil()).isEqualTo(lockedUntil);
        assertThat(afterFailure.isLockedAt(failedAt.plusSeconds(60))).isTrue();
        assertThat(afterFailure.getVersion()).isEqualTo(saved.getVersion());
        assertThat(afterFailure.getUpdatedAt()).isEqualTo(saved.getUpdatedAt());
        assertThat(afterFailure.getUpdatedBy()).isEqualTo(saved.getUpdatedBy());

        Instant loginAt = failedAt.plus(Duration.ofMinutes(20));
        tx.executeWithoutResult(status -> staffUsers.recordSuccessfulLogin(id, loginAt));
        StaffUser afterLogin = staffUsers.findById(id).orElseThrow();

        assertThat(afterLogin.getFailedLoginCount()).isZero();
        assertThat(afterLogin.getLastFailedLoginAt()).isNull();
        assertThat(afterLogin.getLockedUntil()).isNull();
        assertThat(afterLogin.getLastLoginAt()).isEqualTo(loginAt);
        assertThat(afterLogin.getVersion()).isEqualTo(saved.getVersion());
    }

    @Test
    void entityUpdatesNeverOverwriteLoginBookkeeping() {
        StaffUser saved = TestStaff.create(staffUsers, roles, "BRANCH_STAFF", "arun");
        long id = saved.getId();
        Instant failedAt = TestStaff.now();
        tx.executeWithoutResult(status -> staffUsers.recordFailedLogin(id, 3, failedAt, null));

        tx.executeWithoutResult(status -> {
            StaffUser s = staffUsers.findById(id).orElseThrow();
            s.changePassword("{bcrypt}changed", failedAt.plusSeconds(5));
        });

        StaffUser reloaded = staffUsers.findById(id).orElseThrow();
        assertThat(reloaded.getPasswordHash()).isEqualTo("{bcrypt}changed");
        assertThat(reloaded.getFailedLoginCount()).isEqualTo(3);
        assertThat(reloaded.getVersion()).isEqualTo(saved.getVersion() + 1);
    }

    @Test
    void sessionsAndTokensRoundTripAndRevokeAllActiveSkipsRevokedOnes() {
        StaffUser staff = TestStaff.create(staffUsers, roles, "BRANCH_STAFF", "meena");
        long staffId = staff.getId();
        Instant now = TestStaff.now();
        String hash = sha256Like();

        StaffSession first = sessions.save(StaffSession.start(staff, now, Duration.ofHours(12), "UA", "198.51.100.4"));
        StaffSession second = sessions.save(StaffSession.start(staff, now, Duration.ofHours(12), null, null));
        tokens.save(StaffRefreshToken.issue(first, hash, now));
        tx.executeWithoutResult(status -> {
            StaffSession s = sessions.findById(second.getId()).orElseThrow();
            s.revoke(SessionRevocationReason.LOGOUT, now.plusSeconds(1));
        });

        tx.executeWithoutResult(status -> {
            StaffRefreshToken token = tokens.findByTokenHashForUpdate(hash).orElseThrow();
            assertThat(token.getSession().getId()).isEqualTo(first.getId());
            assertThat(token.getSession().getStaffUser().getId()).isEqualTo(staffId);
            token.markUsed(now.plusSeconds(2));
        });
        Instant usedAt = tx.execute(
                status -> tokens.findByTokenHashForUpdate(hash).orElseThrow().getUsedAt());
        assertThat(usedAt).isEqualTo(now.plusSeconds(2));

        assertThat(sessions.countActive(staffId, now)).isEqualTo(1);
        Integer revoked = tx.execute(status ->
                sessions.revokeAllActive(staffId, SessionRevocationReason.PASSWORD_CHANGED, now.plusSeconds(3)));
        assertThat(revoked).isEqualTo(1);
        assertThat(sessions.countActive(staffId, now)).isZero();

        StaffSession reloadedSecond = sessions.findById(second.getId()).orElseThrow();
        assertThat(reloadedSecond.getRevokedReason()).isEqualTo(SessionRevocationReason.LOGOUT);
        StaffSession reloadedFirst = sessions.findById(first.getId()).orElseThrow();
        assertThat(reloadedFirst.getRevokedReason()).isEqualTo(SessionRevocationReason.PASSWORD_CHANGED);
        assertThat(reloadedFirst.getUserAgent()).isEqualTo("UA");
        assertThat(reloadedFirst.getCreatedBy()).isEqualTo("STAFF:" + staffId);

        Integer again = tx.execute(status ->
                sessions.revokeAllActive(staffId, SessionRevocationReason.PASSWORD_CHANGED, now.plusSeconds(4)));
        assertThat(again).isZero();
    }

    private static String sha256Like() {
        return (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "");
    }
}
