package com.bakeflow.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bakeflow.audit.AuditRecorder;
import com.bakeflow.auth.domain.PasswordPolicy;
import com.bakeflow.auth.domain.TestRoles;
import com.bakeflow.auth.infrastructure.persistence.RoleRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class BootstrapAdminServiceTest {

    private static final String GOOD_PASSWORD = "warm bread at dawn";

    private StaffUserRepository staffUsers;
    private RoleRepository roles;
    private PasswordEncoder encoder;
    private AuditRecorder audit;
    private BootstrapAdminService service;

    @BeforeEach
    void setUp() {
        staffUsers = mock(StaffUserRepository.class);
        roles = mock(RoleRepository.class);
        encoder = mock(PasswordEncoder.class);
        audit = mock(AuditRecorder.class);
        when(roles.findByCode("SUPER_ADMIN")).thenReturn(Optional.of(TestRoles.superAdmin()));
        when(encoder.encode(any())).thenReturn("{bcrypt}hash");
        when(staffUsers.save(any())).thenAnswer(inv -> inv.getArgument(0));
        service = new BootstrapAdminService(
                staffUsers,
                roles,
                encoder,
                new PasswordPolicy(12, Set.of("unbelievable"), List.of("admin", "bakery")),
                audit,
                Clock.fixed(Instant.parse("2026-12-07T05:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void skipsWhenStaffAlreadyExistsEvenWithoutSettings() {
        when(staffUsers.count()).thenReturn(3L);

        assertThat(service.bootstrapIfNoStaff(null, null, "Platform administrator"))
                .isEqualTo(BootstrapAdminService.Outcome.SKIPPED_STAFF_EXISTS);
        verify(staffUsers, never()).save(any());
        verify(audit, never()).record(any());
    }

    @Test
    void missingSettingsOnAnEmptyTableStopStartUp() {
        when(staffUsers.count()).thenReturn(0L);

        assertThatThrownBy(() -> service.bootstrapIfNoStaff(null, GOOD_PASSWORD, "Admin"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BAKEFLOW_BOOTSTRAP_ADMIN_USERNAME");
        assertThatThrownBy(() -> service.bootstrapIfNoStaff("vikram", "", "Admin"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BAKEFLOW_BOOTSTRAP_ADMIN_PASSWORD");
    }

    @Test
    void weakPasswordStopsStartUpWithoutRevealingThePassword() {
        when(staffUsers.count()).thenReturn(0L);

        assertThatThrownBy(() -> service.bootstrapIfNoStaff("vikram", "Unbelievable", "Admin"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("too common")
                .hasMessageNotContaining("Unbelievable");
        assertThatThrownBy(() -> service.bootstrapIfNoStaff("vikram", "vikram is admin!", "Admin"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("username");
        assertThatThrownBy(() -> service.bootstrapIfNoStaff("vikram", "Bakery@2026!!", "Admin"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("easy-to-guess word");
        verify(staffUsers, never()).save(any());
    }

    @Test
    void invalidUsernameStopsStartUp() {
        when(staffUsers.count()).thenReturn(0L);

        assertThatThrownBy(() -> service.bootstrapIfNoStaff("v", GOOD_PASSWORD, "Admin"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("username");
    }

    @Test
    void createsSuperAdminWithNormalisedUsernameAndAudits() {
        when(staffUsers.count()).thenReturn(0L);

        assertThat(service.bootstrapIfNoStaff("  Vikram ", GOOD_PASSWORD, "Vikram S"))
                .isEqualTo(BootstrapAdminService.Outcome.CREATED);
        verify(encoder).encode(GOOD_PASSWORD);
        verify(staffUsers)
                .save(org.mockito.ArgumentMatchers.argThat(s -> s.getUsername().equals("vikram")
                        && s.isPasswordChangeRequired()
                        && s.getOrganizationId() == null
                        && s.getPasswordHash().equals("{bcrypt}hash")));
        verify(audit).record(any());
    }
}
