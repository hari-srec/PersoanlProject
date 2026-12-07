package com.bakeflow.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bakeflow.audit.domain.AuditLogEntry;
import com.bakeflow.audit.infrastructure.persistence.AuditLogRepository;
import com.bakeflow.auth.application.BootstrapAdminService;
import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import com.bakeflow.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

/**
 * ADR-041 against the real database. Each test runs in a transaction that empties the staff tables first and is
 * rolled back afterwards, so other tests' data is untouched.
 */
@IntegrationTest
@Transactional
class BootstrapAdminIT {

    private static final String PASSWORD = "warm bread at dawn";

    @Autowired
    BootstrapAdminService service;

    @Autowired
    StaffUserRepository staffUsers;

    @Autowired
    AuditLogRepository auditLog;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void emptyStaffTables() {
        jdbc.update("DELETE FROM staff_branch_assignment");
        jdbc.update("DELETE FROM staff_refresh_token");
        jdbc.update("DELETE FROM staff_session");
        jdbc.update("DELETE FROM staff_user");
    }

    @Test
    void createsTheFirstSuperAdminWhoMustChangeThePassword() {
        assertThat(service.bootstrapIfNoStaff("Vikram", PASSWORD, "Vikram S"))
                .isEqualTo(BootstrapAdminService.Outcome.CREATED);

        StaffUser admin = staffUsers.findByUsernameWithRole("vikram").orElseThrow();
        assertThat(admin.getRole().getCode()).isEqualTo("SUPER_ADMIN");
        assertThat(admin.getOrganizationId()).isNull();
        assertThat(admin.isPasswordChangeRequired()).isTrue();
        assertThat(admin.isActive()).isTrue();
        assertThat(admin.getPasswordHash()).startsWith("{bcrypt}$2a$12$");
        assertThat(passwordEncoder.matches(PASSWORD, admin.getPasswordHash())).isTrue();
        assertThat(admin.getCreatedBy()).isEqualTo("SYSTEM");

        AuditLogEntry entry = auditLog.findByEntityTypeAndEntityIdOrderByIdAsc(
                        "STAFF_USER", String.valueOf(admin.getId()))
                .getFirst();
        assertThat(entry.getAction()).isEqualTo("STAFF_USER_BOOTSTRAPPED");
        assertThat(entry.getCreatedBy()).isEqualTo("SYSTEM");
        assertThat(entry.getActorRole()).isNull();
        assertThat(entry.getAfterState())
                .contains("\"username\"")
                .contains("vikram")
                .contains("SUPER_ADMIN");
        assertThat(entry.getAfterState()).doesNotContain(PASSWORD).doesNotContain("bcrypt");
    }

    @Test
    void secondRunDoesNothing() {
        service.bootstrapIfNoStaff("vikram", PASSWORD, "Vikram S");

        assertThat(service.bootstrapIfNoStaff("someone.else", "another long passphrase", "X"))
                .isEqualTo(BootstrapAdminService.Outcome.SKIPPED_STAFF_EXISTS);
        assertThat(staffUsers.count()).isEqualTo(1);
    }

    @Test
    void emptyTableWithoutSettingsFails() {
        assertThatThrownBy(() -> service.bootstrapIfNoStaff(null, null, "Platform administrator"))
                .isInstanceOf(IllegalStateException.class);
        assertThat(staffUsers.count()).isZero();
    }
}
