package com.bakeflow.auth.application;

import com.bakeflow.auth.IssuedTemporaryPassword;
import com.bakeflow.auth.NewStaffAccount;
import com.bakeflow.auth.PasswordBlockedWordsProvider;
import com.bakeflow.auth.RoleView;
import com.bakeflow.auth.SessionView;
import com.bakeflow.auth.StaffAccountApi;
import com.bakeflow.auth.StaffAccountChange;
import com.bakeflow.auth.StaffAccountView;
import com.bakeflow.auth.domain.PasswordPolicy;
import com.bakeflow.auth.domain.Role;
import com.bakeflow.auth.domain.SessionRevocationReason;
import com.bakeflow.auth.domain.StaffSession;
import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.auth.infrastructure.persistence.RoleRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffSessionRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import com.bakeflow.auth.infrastructure.security.TemporaryPasswordGenerator;
import com.bakeflow.shared.error.ResourceNotFoundException;
import com.bakeflow.shared.error.StaleVersionException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Implementation of {@link StaffAccountApi}; joins the caller's transaction (auditing is the caller's job). */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class StaffAccountService implements StaffAccountApi {

    /** ADR-051 / OQ-41. */
    public static final Duration TEMPORARY_PASSWORD_VALIDITY = Duration.ofHours(72);

    private final StaffUserRepository staffUsers;
    private final StaffSessionRepository sessions;
    private final RoleRepository roles;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final TemporaryPasswordGenerator generator;
    private final List<PasswordBlockedWordsProvider> blockedWordsProviders;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public StaffAccountService(
            StaffUserRepository staffUsers,
            StaffSessionRepository sessions,
            RoleRepository roles,
            PasswordEncoder passwordEncoder,
            PasswordPolicy passwordPolicy,
            TemporaryPasswordGenerator generator,
            List<PasswordBlockedWordsProvider> blockedWordsProviders,
            Clock clock) {
        this.staffUsers = staffUsers;
        this.sessions = sessions;
        this.roles = roles;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.generator = generator;
        this.blockedWordsProviders = List.copyOf(blockedWordsProviders);
        this.clock = clock;
    }

    // ---------- reads ----------

    @Override
    public List<RoleView> roles() {
        return roles.findAllWithPermissions().stream()
                .map(StaffAccountService::view)
                .toList();
    }

    @Override
    public Optional<RoleView> role(String code) {
        return roles.findByCode(code).map(StaffAccountService::view);
    }

    @Override
    public Optional<StaffAccountView> find(long staffId) {
        Instant now = clock.instant();
        return staffUsers.findByIdWithRole(staffId).map(s -> view(s, sessions.countActive(staffId, now), now));
    }

    @Override
    public List<StaffAccountView> findByOrganization(long organizationId) {
        Instant now = clock.instant();
        Map<Long, Long> sessionCounts = new HashMap<>();
        for (Object[] row : sessions.countActiveByOrganization(organizationId, now)) {
            sessionCounts.put((Long) row[0], (Long) row[1]);
        }
        return staffUsers.findAllByOrganizationIdWithRole(organizationId).stream()
                .map(s -> view(s, sessionCounts.getOrDefault(s.getId(), 0L), now))
                .toList();
    }

    @Override
    public boolean usernameExists(String username) {
        return staffUsers.existsByUsername(StaffUser.normaliseUsername(username));
    }

    @Override
    public boolean emailInUse(String email, @Nullable Long exceptStaffId) {
        String normalised = StaffUser.normaliseEmail(email);
        if (normalised == null) {
            return false;
        }
        return exceptStaffId == null
                ? staffUsers.existsByEmail(normalised)
                : staffUsers.existsByEmailAndIdNot(normalised, exceptStaffId);
    }

    @Override
    public long countActiveOrgAdmins(long organizationId) {
        return staffUsers.countActiveOrgAdminsLocking(organizationId);
    }

    // ---------- changes ----------

    @Override
    public IssuedTemporaryPassword create(NewStaffAccount account) {
        Instant now = clock.instant();
        Role role = requireRole(account.roleCode());
        String username = StaffUser.normaliseUsername(account.username());
        String password = generate(username, account.organizationId());
        Instant expiresAt = now.plus(TEMPORARY_PASSWORD_VALIDITY);
        StaffUser staff = StaffUser.create(
                account.organizationId(),
                role,
                username,
                account.fullName(),
                account.email(),
                passwordEncoder.encode(password),
                now,
                true);
        staff.issueTemporaryPassword(staff.getPasswordHash(), now, expiresAt);
        StaffUser saved = staffUsers.save(staff);
        return new IssuedTemporaryPassword(view(saved, 0, now), password, expiresAt, 0);
    }

    @Override
    public StaffAccountView updateProfile(long staffId, String fullName, @Nullable String email, long version) {
        StaffUser staff = requireStaff(staffId, version);
        staff.updateProfile(fullName, email);
        return fresh(staffUsers.save(staff));
    }

    @Override
    public StaffAccountChange changeRole(long staffId, String roleCode, long version) {
        StaffUser staff = requireStaff(staffId, version);
        staff.changeRole(requireRole(roleCode));
        staffUsers.save(staff);
        int revoked = sessions.revokeAllActive(staffId, SessionRevocationReason.ROLE_CHANGED, clock.instant());
        return new StaffAccountChange(reload(staffId), revoked);
    }

    @Override
    public StaffAccountChange deactivate(long staffId, long version) {
        StaffUser staff = requireStaff(staffId, version);
        staff.deactivate();
        staffUsers.save(staff);
        int revoked = sessions.revokeAllActive(staffId, SessionRevocationReason.ACCOUNT_DEACTIVATED, clock.instant());
        return new StaffAccountChange(reload(staffId), revoked);
    }

    @Override
    public long bumpVersion(long staffId, long version) {
        requireStaff(staffId, version);
        if (staffUsers.incrementVersion(staffId, version) == 0) {
            throw new StaleVersionException();
        }
        return version + 1;
    }

    @Override
    public StaffAccountView reactivate(long staffId, long version) {
        StaffUser staff = requireStaff(staffId, version);
        staff.reactivate();
        return fresh(staffUsers.save(staff));
    }

    @Override
    public StaffAccountView unlock(long staffId) {
        StaffAccountView before = reload(staffId);
        staffUsers.clearLock(staffId);
        return before;
    }

    @Override
    public IssuedTemporaryPassword resetPassword(long staffId) {
        Instant now = clock.instant();
        StaffUser staff = staffUsers.findByIdWithRole(staffId).orElseThrow(() -> notFound(staffId));
        String password = generate(staff.getUsername(), staff.getOrganizationId());
        Instant expiresAt = now.plus(TEMPORARY_PASSWORD_VALIDITY);
        staff.issueTemporaryPassword(passwordEncoder.encode(password), now, expiresAt);
        staffUsers.save(staff);
        staffUsers.clearLock(staffId); // flushes the change above, then clears the persistence context
        int revoked = sessions.revokeAllActive(staffId, SessionRevocationReason.ADMIN_REVOKED, now);
        return new IssuedTemporaryPassword(reload(staffId), password, expiresAt, revoked);
    }

    @Override
    public List<SessionView> activeSessions(long staffId) {
        return sessions.findActive(staffId, clock.instant()).stream()
                .map(s -> new SessionView(
                        Objects.requireNonNull(s.getId()),
                        s.getCreatedAt(),
                        s.getLastRefreshedAt(),
                        s.getExpiresAt(),
                        s.getUserAgent(),
                        s.getClientIp()))
                .toList();
    }

    @Override
    public boolean revokeSession(long staffId, long sessionId) {
        Instant now = clock.instant();
        Optional<StaffSession> session = sessions.findByIdAndStaffUserId(sessionId, staffId);
        if (session.isEmpty() || !session.get().isActiveAt(now)) {
            return false;
        }
        return session.get().revoke(SessionRevocationReason.ADMIN_REVOKED, now);
    }

    @Override
    public int revokeAllSessions(long staffId) {
        return sessions.revokeAllActive(staffId, SessionRevocationReason.ADMIN_REVOKED, clock.instant());
    }

    @Override
    public int revokeAllSessionsOfOrganization(long organizationId) {
        return sessions.revokeAllActiveOfOrganization(
                organizationId, SessionRevocationReason.ADMIN_REVOKED, clock.instant());
    }

    // ---------- helpers ----------

    /** A temporary password that passes the full policy for this account, incl. its organization's blocked words. */
    private String generate(String username, @Nullable Long organizationId) {
        List<String> contextWords = organizationId == null
                ? List.of()
                : blockedWordsProviders.stream()
                        .flatMap(p -> p.blockedWords(organizationId).stream())
                        .toList();
        return generator.generate(candidate ->
                passwordPolicy.check(candidate, username, null, contextWords).isEmpty());
    }

    private StaffUser requireStaff(long staffId, long version) {
        StaffUser staff = staffUsers.findByIdWithRole(staffId).orElseThrow(() -> notFound(staffId));
        StaleVersionException.requireVersion(staff.getVersion(), version);
        return staff;
    }

    private Role requireRole(String code) {
        return roles.findByCode(code).orElseThrow(() -> new IllegalArgumentException("Unknown role " + code));
    }

    /** Flushes so {@code version} and {@code updated_at} are current, then builds the view. */
    private StaffAccountView fresh(StaffUser saved) {
        staffUsers.flush();
        Instant now = clock.instant();
        long staffId = Objects.requireNonNull(saved.getId());
        return view(saved, sessions.countActive(staffId, now), now);
    }

    private StaffAccountView reload(long staffId) {
        return find(staffId).orElseThrow(() -> notFound(staffId));
    }

    private static ResourceNotFoundException notFound(long staffId) {
        return new ResourceNotFoundException("Staff member", staffId);
    }

    private static RoleView view(Role role) {
        return new RoleView(role.getCode(), role.getName(), role.getScope().name(), role.getDisplayOrder());
    }

    private static StaffAccountView view(StaffUser staff, long activeSessions, Instant now) {
        return new StaffAccountView(
                Objects.requireNonNull(staff.getId()),
                staff.getOrganizationId(),
                staff.getUsername(),
                staff.getFullName(),
                staff.getEmail(),
                view(staff.getRole()),
                staff.isActive(),
                staff.isLockedAt(now),
                staff.getLockedUntil(),
                staff.getFailedLoginCount(),
                staff.isPasswordChangeRequired(),
                staff.getTemporaryPasswordExpiresAt(),
                staff.getLastLoginAt(),
                activeSessions,
                staff.getVersion(),
                Objects.requireNonNull(staff.getCreatedAt()),
                Objects.requireNonNull(staff.getUpdatedAt()));
    }
}
