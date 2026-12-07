package com.bakeflow.auth;

import com.bakeflow.auth.domain.Role;
import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.auth.infrastructure.persistence.RoleRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/** Creates staff accounts for integration tests (unique usernames, placeholder password hash). */
public final class TestStaff {

    public static final String PLACEHOLDER_HASH =
            "{bcrypt}$2a$12$placeholderplaceholderplaceholderplaceholderplaceholde";

    private TestStaff() {}

    public static String uniqueUsername(String prefix) {
        return prefix + "." + UUID.randomUUID().toString().substring(0, 8);
    }

    public static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public static StaffUser create(
            StaffUserRepository staffUsers, RoleRepository roles, String roleCode, String usernamePrefix) {
        Role role = roles.findByCode(roleCode).orElseThrow();
        Long organizationId = "SUPER_ADMIN".equals(roleCode) ? null : 1L;
        return staffUsers.save(StaffUser.create(
                organizationId,
                role,
                uniqueUsername(usernamePrefix),
                "Test " + usernamePrefix,
                null,
                PLACEHOLDER_HASH,
                now(),
                false));
    }
}
