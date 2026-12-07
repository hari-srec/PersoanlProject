package com.bakeflow.auth.application;

import com.bakeflow.audit.AuditEntryRequest;
import com.bakeflow.audit.AuditRecorder;
import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.auth.PasswordBlockedWordsProvider;
import com.bakeflow.auth.domain.LockoutPolicy;
import com.bakeflow.auth.domain.PasswordPolicy;
import com.bakeflow.auth.domain.PasswordPolicyException;
import com.bakeflow.auth.domain.PasswordPolicyViolation;
import com.bakeflow.auth.domain.SessionRevocationReason;
import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.auth.infrastructure.persistence.StaffSessionRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import com.bakeflow.shared.security.CurrentActor;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Change own password (auth-api.md §8, ADR-039, ADR-040). A wrong current password counts towards lockout; reaching
 * the limit here also revokes all the user's sessions, because only someone holding a valid access token can call
 * this endpoint.
 */
@Service
public class StaffPasswordService {

    private static final String STAFF_USER = "STAFF_USER";

    private final StaffUserRepository staffUsers;
    private final StaffSessionRepository sessions;
    private final PasswordVerifier passwordVerifier;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final LockoutPolicy lockoutPolicy;
    private final SessionIssuer sessionIssuer;
    private final AuditRecorder audit;
    private final List<PasswordBlockedWordsProvider> blockedWordsProviders;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public StaffPasswordService(
            StaffUserRepository staffUsers,
            StaffSessionRepository sessions,
            PasswordVerifier passwordVerifier,
            PasswordEncoder passwordEncoder,
            PasswordPolicy passwordPolicy,
            LockoutPolicy lockoutPolicy,
            SessionIssuer sessionIssuer,
            AuditRecorder audit,
            List<PasswordBlockedWordsProvider> blockedWordsProviders,
            Clock clock) {
        this.staffUsers = staffUsers;
        this.sessions = sessions;
        this.passwordVerifier = passwordVerifier;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.lockoutPolicy = lockoutPolicy;
        this.sessionIssuer = sessionIssuer;
        this.audit = audit;
        this.blockedWordsProviders = List.copyOf(blockedWordsProviders);
        this.clock = clock;
    }

    /** Blocked words of the staff member's organization, read fresh on every check (ADR-050). */
    private List<String> contextBlockedWords(StaffUser staff) {
        Long organizationId = staff.getOrganizationId();
        if (organizationId == null) {
            return List.of();
        }
        return blockedWordsProviders.stream()
                .flatMap(provider -> provider.blockedWords(organizationId).stream())
                .toList();
    }

    /** Result: a fresh session, or "current password incorrect / account locked" (one answer for both). */
    public sealed interface ChangeOutcome {
        record Changed(IssuedSession session) implements ChangeOutcome {}

        record CurrentPasswordRejected() implements ChangeOutcome {}
    }

    /**
     * @throws PasswordPolicyException when the current password is right but the new one breaks the policy (nothing
     *     changes and nothing counts towards lockout)
     */
    @Transactional
    public ChangeOutcome changeOwnPassword(
            AuthenticatedStaff caller,
            String currentPassword,
            String newPassword,
            @Nullable String userAgent,
            @Nullable String clientIp) {
        Instant now = clock.instant();
        StaffUser staff = staffUsers.findById(caller.staffUserId()).orElseThrow();
        long staffId = Objects.requireNonNull(staff.getId());
        String roleCode = staff.getRole().getCode();
        boolean currentMatches = passwordVerifier.matches(currentPassword, staff.getPasswordHash());

        if (!staff.isActive() || staff.isLockedAt(now)) {
            return new ChangeOutcome.CurrentPasswordRejected();
        }
        if (!currentMatches) {
            LockoutPolicy.FailureResult result =
                    lockoutPolicy.onFailure(staff.getFailedLoginCount(), staff.getLastFailedLoginAt(), now);
            staffUsers.recordFailedLogin(staffId, result.failedLoginCount(), now, result.lockedUntil());
            audit.record(AuditEntryRequest.of("PASSWORD_CHANGE_FAILED", STAFF_USER, staffId)
                    .withScope(staff.getOrganizationId(), null)
                    .withChange(
                            null,
                            Map.of("reason", "WRONG_CURRENT_PASSWORD", "failedLoginCount", result.failedLoginCount()))
                    .withSummary("Password change failed: wrong current password"));
            if (result.lockedNow()) {
                int revoked = sessions.revokeAllActive(staffId, SessionRevocationReason.ACCOUNT_LOCKED, now);
                audit.record(AuditEntryRequest.of("ACCOUNT_LOCKED", STAFF_USER, staffId)
                        .withScope(staff.getOrganizationId(), null)
                        .withChange(
                                null,
                                Map.of(
                                        "lockedUntil",
                                        Objects.requireNonNull(result.lockedUntil())
                                                .toString(),
                                        "sessionsRevoked",
                                        revoked))
                        .withSummary("Account locked after repeated wrong current passwords; all sessions revoked"));
            }
            return new ChangeOutcome.CurrentPasswordRejected();
        }

        List<PasswordPolicyViolation> violations =
                passwordPolicy.check(newPassword, staff.getUsername(), currentPassword, contextBlockedWords(staff));
        if (!violations.isEmpty()) {
            throw new PasswordPolicyException("newPassword", passwordPolicy.messages(violations));
        }

        boolean wasChangeRequired = staff.isPasswordChangeRequired();
        staff.changePassword(passwordEncoder.encode(newPassword), now);
        int revoked = sessions.revokeAllActive(staffId, SessionRevocationReason.PASSWORD_CHANGED, now);
        StaffUser reloaded =
                staffUsers.findByUsernameWithRole(staff.getUsername()).orElseThrow();
        IssuedSession issued = sessionIssuer.startSession(reloaded, now, userAgent, clientIp);

        audit.record(AuditEntryRequest.of("PASSWORD_CHANGED", STAFF_USER, staffId)
                .withActor(CurrentActor.staff(staffId, roleCode))
                .withScope(staff.getOrganizationId(), null)
                .withChange(
                        Map.of("passwordChangeRequired", wasChangeRequired),
                        Map.of("passwordChangeRequired", false, "sessionsRevoked", revoked))
                .withSummary("Password changed; other sessions signed out"));
        return new ChangeOutcome.Changed(issued);
    }
}
