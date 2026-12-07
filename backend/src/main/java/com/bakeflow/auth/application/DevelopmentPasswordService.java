package com.bakeflow.auth.application;

import com.bakeflow.auth.DevelopmentPasswords;
import com.bakeflow.auth.PasswordBlockedWordsProvider;
import com.bakeflow.auth.domain.PasswordPolicy;
import com.bakeflow.auth.domain.PasswordPolicyViolation;
import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import java.time.Clock;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** {@link DevelopmentPasswords} for the {@code dev} profile only (ADR-052). */
@Service
@Profile("dev")
public class DevelopmentPasswordService implements DevelopmentPasswords {

    private final StaffUserRepository staffUsers;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final List<PasswordBlockedWordsProvider> blockedWordsProviders;
    private final Clock clock;

    public DevelopmentPasswordService(
            StaffUserRepository staffUsers,
            PasswordEncoder passwordEncoder,
            PasswordPolicy passwordPolicy,
            List<PasswordBlockedWordsProvider> blockedWordsProviders,
            Clock clock) {
        this.staffUsers = staffUsers;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.blockedWordsProviders = List.copyOf(blockedWordsProviders);
        this.clock = clock;
    }

    @Override
    @Transactional
    public void setKnownPassword(long staffId, String rawPassword) {
        StaffUser staff = staffUsers.findByIdWithRole(staffId).orElseThrow();
        Long organizationId = staff.getOrganizationId();
        List<String> words = organizationId == null
                ? List.of()
                : blockedWordsProviders.stream()
                        .flatMap(p -> p.blockedWords(organizationId).stream())
                        .toList();
        List<PasswordPolicyViolation> violations = passwordPolicy.check(rawPassword, staff.getUsername(), null, words);
        if (!violations.isEmpty()) {
            throw new IllegalStateException("Dev password violates the policy: " + passwordPolicy.messages(violations));
        }
        staff.changePassword(passwordEncoder.encode(rawPassword), clock.instant());
        staffUsers.save(staff);
    }
}
