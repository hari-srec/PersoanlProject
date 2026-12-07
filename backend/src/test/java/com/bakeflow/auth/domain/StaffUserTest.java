package com.bakeflow.auth.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class StaffUserTest {

    private static final Instant NOW = Instant.parse("2026-12-07T05:00:00Z");
    private static final String HASH = "{bcrypt}$2a$12$abcdefghijklmnopqrstuuabcdefghijklmnopqrstuvwxyz0123456";

    @Test
    void createNormalisesUsernameAndEmail() {
        StaffUser staff = StaffUser.create(
                1L, TestRoles.branchStaff(), "  Priya.AN ", " Priya Kumar ", " Priya@Example.IN ", HASH, NOW, false);

        assertThat(staff.getUsername()).isEqualTo("priya.an");
        assertThat(staff.getFullName()).isEqualTo("Priya Kumar");
        assertThat(staff.getEmail()).isEqualTo("priya@example.in");
        assertThat(staff.isActive()).isTrue();
        assertThat(staff.getFailedLoginCount()).isZero();
        assertThat(staff.getPasswordChangedAt()).isEqualTo(NOW);
    }

    @Test
    void blankEmailIsStoredAsNull() {
        StaffUser staff = StaffUser.create(1L, TestRoles.branchStaff(), "arun", "Arun", "  ", HASH, NOW, false);
        assertThat(staff.getEmail()).isNull();
    }

    @Test
    void rejectsInvalidUsernames() {
        for (String bad : new String[] {"ab", "-start", "has space", "a".repeat(51), "émile", "x@y"}) {
            assertThatThrownBy(() -> StaffUser.create(1L, TestRoles.branchStaff(), bad, "N", null, HASH, NOW, false))
                    .as(bad)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("username");
        }
    }

    @Test
    void superAdminHasNoOrganizationAndOtherRolesNeedOne() {
        assertThat(StaffUser.create(null, TestRoles.superAdmin(), "vikram", "Vikram", null, HASH, NOW, true)
                        .getOrganizationId())
                .isNull();
        assertThatThrownBy(() -> StaffUser.create(1L, TestRoles.superAdmin(), "vikram", "V", null, HASH, NOW, true))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> StaffUser.create(null, TestRoles.branchStaff(), "priya", "P", null, HASH, NOW, false))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void lockedOnlyBeforeLockedUntil() {
        StaffUser staff = StaffUser.create(1L, TestRoles.branchStaff(), "priya", "Priya", null, HASH, NOW, false);
        assertThat(staff.isLockedAt(NOW)).isFalse();

        ReflectionTestUtils.setField(staff, "lockedUntil", NOW.plus(Duration.ofMinutes(15)));
        assertThat(staff.isLockedAt(NOW.plus(Duration.ofMinutes(14)))).isTrue();
        assertThat(staff.isLockedAt(NOW.plus(Duration.ofMinutes(15)))).isFalse();
    }

    @Test
    void changePasswordClearsTheChangeRequiredFlag() {
        StaffUser staff = StaffUser.create(null, TestRoles.superAdmin(), "vikram", "Vikram", null, HASH, NOW, true);
        Instant later = NOW.plusSeconds(60);

        staff.changePassword("{bcrypt}new", later);

        assertThat(staff.getPasswordHash()).isEqualTo("{bcrypt}new");
        assertThat(staff.getPasswordChangedAt()).isEqualTo(later);
        assertThat(staff.isPasswordChangeRequired()).isFalse();
    }

    @org.junit.jupiter.api.Test
    void temporaryPasswordExpiresAndIsClearedByAChange() {
        java.time.Instant now = java.time.Instant.parse("2026-12-08T05:00:00Z");
        StaffUser staff =
                StaffUser.create(1L, TestRoles.branchStaff(), "meena.v", "Meena", null, "{bcrypt}x", now, false);

        staff.issueTemporaryPassword("{bcrypt}temp", now, now.plusSeconds(72 * 3600));

        org.assertj.core.api.Assertions.assertThat(staff.isPasswordChangeRequired())
                .isTrue();
        org.assertj.core.api.Assertions.assertThat(staff.isTemporaryPasswordExpiredAt(now.plusSeconds(72 * 3600 - 1)))
                .isFalse();
        org.assertj.core.api.Assertions.assertThat(staff.isTemporaryPasswordExpiredAt(now.plusSeconds(72 * 3600)))
                .isTrue();
        staff.changePassword("{bcrypt}own", now.plusSeconds(60));
        org.assertj.core.api.Assertions.assertThat(staff.getTemporaryPasswordExpiresAt())
                .isNull();
        org.assertj.core.api.Assertions.assertThat(staff.isTemporaryPasswordExpiredAt(now.plusSeconds(999_999)))
                .isFalse();
    }

    @org.junit.jupiter.api.Test
    void profileRoleAndStatusChanges() {
        StaffUser staff = StaffUser.create(
                1L, TestRoles.branchStaff(), "meena.v", "Meena", null, "{bcrypt}x", java.time.Instant.EPOCH, false);

        staff.updateProfile(" Meena V ", " Meena@Example.IN ");
        staff.deactivate();

        org.assertj.core.api.Assertions.assertThat(staff.getFullName()).isEqualTo("Meena V");
        org.assertj.core.api.Assertions.assertThat(staff.getEmail()).isEqualTo("meena@example.in");
        org.assertj.core.api.Assertions.assertThat(staff.isActive()).isFalse();
        staff.reactivate();
        org.assertj.core.api.Assertions.assertThat(staff.isActive()).isTrue();
        org.assertj.core.api.Assertions.assertThatIllegalArgumentException()
                .isThrownBy(() -> staff.changeRole(TestRoles.superAdmin()))
                .withMessageContaining("platform and organization");
        org.assertj.core.api.Assertions.assertThatIllegalArgumentException()
                .isThrownBy(() -> staff.updateProfile(" ", null));
    }
}
