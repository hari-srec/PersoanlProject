package com.bakeflow.auth.application;

import com.bakeflow.audit.AuditEntryRequest;
import com.bakeflow.audit.AuditRecorder;
import com.bakeflow.auth.domain.PasswordPolicy;
import com.bakeflow.auth.domain.PasswordPolicyViolation;
import com.bakeflow.auth.domain.Role;
import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.auth.infrastructure.persistence.RoleRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import com.bakeflow.shared.security.CurrentActor;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the first SUPER_ADMIN when no staff account exists (ADR-041). The account must change its password at
 * first login. The password is never logged or audited.
 */
@Service
public class BootstrapAdminService {

    static final String MISSING_SETTINGS = "No staff account exists and no bootstrap administrator is configured."
            + " Set BAKEFLOW_BOOTSTRAP_ADMIN_USERNAME and BAKEFLOW_BOOTSTRAP_ADMIN_PASSWORD"
            + " (optionally BAKEFLOW_BOOTSTRAP_ADMIN_FULL_NAME) for the first start (ADR-041).";

    private static final Logger log = LoggerFactory.getLogger(BootstrapAdminService.class);
    private static final String SUPER_ADMIN = "SUPER_ADMIN";

    private final StaffUserRepository staffUsers;
    private final RoleRepository roles;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final AuditRecorder auditRecorder;
    private final Clock clock;

    public BootstrapAdminService(
            StaffUserRepository staffUsers,
            RoleRepository roles,
            PasswordEncoder passwordEncoder,
            PasswordPolicy passwordPolicy,
            AuditRecorder auditRecorder,
            Clock clock) {
        this.staffUsers = staffUsers;
        this.roles = roles;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.auditRecorder = auditRecorder;
        this.clock = clock;
    }

    public enum Outcome {
        CREATED,
        SKIPPED_STAFF_EXISTS
    }

    /**
     * @throws IllegalStateException when no staff exists and the settings are missing or invalid; start-up must fail
     */
    @Transactional
    public Outcome bootstrapIfNoStaff(@Nullable String username, @Nullable String password, String fullName) {
        if (staffUsers.count() > 0) {
            log.debug("Staff accounts exist; bootstrap administrator not needed");
            return Outcome.SKIPPED_STAFF_EXISTS;
        }
        if (username == null || username.isBlank() || password == null || password.isEmpty()) {
            throw new IllegalStateException(MISSING_SETTINGS);
        }
        String normalisedUsername = StaffUser.normaliseUsername(username);
        List<PasswordPolicyViolation> violations = passwordPolicy.check(password, normalisedUsername, null);
        if (!violations.isEmpty()) {
            throw new IllegalStateException("BAKEFLOW_BOOTSTRAP_ADMIN_PASSWORD does not meet the password policy: "
                    + String.join("; ", passwordPolicy.messages(violations)));
        }
        Role superAdmin = roles.findByCode(SUPER_ADMIN)
                .orElseThrow(() -> new IllegalStateException("Role SUPER_ADMIN is missing; check the migrations"));

        Instant now = clock.instant();
        StaffUser admin;
        try {
            admin = StaffUser.create(
                    null, superAdmin, normalisedUsername, fullName, null, passwordEncoder.encode(password), now, true);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Invalid bootstrap administrator settings: " + e.getMessage(), e);
        }
        StaffUser saved = staffUsers.save(admin);

        auditRecorder.record(AuditEntryRequest.of("STAFF_USER_BOOTSTRAPPED", "STAFF_USER", saved.getId())
                .withActor(CurrentActor.SYSTEM)
                .withChange(
                        null,
                        Map.of("username", saved.getUsername(), "role", SUPER_ADMIN, "passwordChangeRequired", true))
                .withSummary("First SUPER_ADMIN created at start-up"));

        log.info("Bootstrap SUPER_ADMIN '{}' created (password change required at first login)", saved.getUsername());
        return Outcome.CREATED;
    }
}
