package com.bakeflow.auth.application;

import com.bakeflow.audit.AuditEntryRequest;
import com.bakeflow.audit.AuditRecorder;
import com.bakeflow.auth.StaffLoginEligibility;
import com.bakeflow.auth.domain.LockoutPolicy;
import com.bakeflow.auth.domain.SessionRevocationReason;
import com.bakeflow.auth.domain.StaffRefreshToken;
import com.bakeflow.auth.domain.StaffSession;
import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.auth.infrastructure.persistence.StaffRefreshTokenRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import com.bakeflow.auth.infrastructure.security.RefreshTokenGenerator;
import com.bakeflow.shared.security.CurrentActor;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Login, refresh and logout (auth-api.md §4–6, ADR-037, ADR-040). Failures are returned as outcomes rather than
 * thrown, so counter updates, revocations and audit entries commit even though the client gets an error.
 */
@Service
public class StaffAuthenticationService {

    static final String REASON_UNKNOWN_USERNAME = "UNKNOWN_USERNAME";
    static final String REASON_WRONG_PASSWORD = "WRONG_PASSWORD";
    static final String REASON_ACCOUNT_LOCKED = "ACCOUNT_LOCKED";
    static final String REASON_ACCOUNT_INACTIVE = "ACCOUNT_INACTIVE";
    static final String REASON_TEMPORARY_PASSWORD_EXPIRED = "TEMPORARY_PASSWORD_EXPIRED";
    private static final String STAFF_USER = "STAFF_USER";
    private static final String STAFF_SESSION = "STAFF_SESSION";

    private final StaffUserRepository staffUsers;
    private final StaffRefreshTokenRepository refreshTokens;
    private final RefreshTokenGenerator tokenGenerator;
    private final PasswordVerifier passwordVerifier;
    private final LockoutPolicy lockoutPolicy;
    private final SessionIssuer sessionIssuer;
    private final AuditRecorder audit;
    private final List<StaffLoginEligibility> eligibilityChecks;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public StaffAuthenticationService(
            StaffUserRepository staffUsers,
            StaffRefreshTokenRepository refreshTokens,
            RefreshTokenGenerator tokenGenerator,
            PasswordVerifier passwordVerifier,
            LockoutPolicy lockoutPolicy,
            SessionIssuer sessionIssuer,
            AuditRecorder audit,
            List<StaffLoginEligibility> eligibilityChecks,
            Clock clock) {
        this.staffUsers = staffUsers;
        this.refreshTokens = refreshTokens;
        this.tokenGenerator = tokenGenerator;
        this.passwordVerifier = passwordVerifier;
        this.lockoutPolicy = lockoutPolicy;
        this.sessionIssuer = sessionIssuer;
        this.audit = audit;
        this.eligibilityChecks = List.copyOf(eligibilityChecks);
        this.clock = clock;
    }

    // ---------- login ----------

    @Transactional
    public LoginOutcome login(String username, String password, @Nullable String userAgent, @Nullable String clientIp) {
        Instant now = clock.instant();
        Optional<StaffUser> found = staffUsers.findByUsernameWithRole(StaffUser.normaliseUsername(username));

        // Always run one BCrypt comparison so every outcome costs about the same time (ADR-040).
        boolean passwordMatches = passwordVerifier.matches(
                password, found.map(StaffUser::getPasswordHash).orElse(null));

        if (found.isEmpty()) {
            // The typed username is NOT recorded: people sometimes type their password into that field.
            auditFailure(null, null, REASON_UNKNOWN_USERNAME, Map.of("reason", REASON_UNKNOWN_USERNAME));
            return new LoginOutcome.Failed();
        }
        StaffUser staff = found.get();
        long staffId = Objects.requireNonNull(staff.getId());
        if (!staff.isActive()) {
            auditFailure(
                    staffId,
                    staff.getOrganizationId(),
                    REASON_ACCOUNT_INACTIVE,
                    Map.of("reason", REASON_ACCOUNT_INACTIVE));
            return new LoginOutcome.Failed();
        }
        Optional<String> refusal = refusalReason(staff);
        if (refusal.isPresent()) {
            // for example ORGANIZATION_INACTIVE (ADR-050); not a password failure, so no lockout counting
            auditFailure(staffId, staff.getOrganizationId(), refusal.get(), Map.of("reason", refusal.get()));
            return new LoginOutcome.Failed();
        }
        if (staff.isLockedAt(now)) {
            // Even a correct password does not unlock, reset the counter or create a session.
            auditFailure(
                    staffId, staff.getOrganizationId(), REASON_ACCOUNT_LOCKED, Map.of("reason", REASON_ACCOUNT_LOCKED));
            return new LoginOutcome.Failed();
        }
        if (!passwordMatches) {
            LockoutPolicy.FailureResult result =
                    lockoutPolicy.onFailure(staff.getFailedLoginCount(), staff.getLastFailedLoginAt(), now);
            staffUsers.recordFailedLogin(staffId, result.failedLoginCount(), now, result.lockedUntil());
            auditFailure(
                    staffId,
                    staff.getOrganizationId(),
                    REASON_WRONG_PASSWORD,
                    Map.of("reason", REASON_WRONG_PASSWORD, "failedLoginCount", result.failedLoginCount()));
            if (result.lockedNow()) {
                audit.record(AuditEntryRequest.of("ACCOUNT_LOCKED", STAFF_USER, staffId)
                        .withActor(CurrentActor.ANONYMOUS)
                        .withScope(staff.getOrganizationId(), null)
                        .withChange(
                                null,
                                Map.of(
                                        "lockedUntil",
                                        Objects.requireNonNull(result.lockedUntil())
                                                .toString()))
                        .withSummary("Account locked after repeated failed logins"));
            }
            return new LoginOutcome.Failed();
        }

        if (staff.isTemporaryPasswordExpiredAt(now)) {
            // right password, but the temporary password expired (ADR-051): generic failure, no lockout counting
            auditFailure(
                    staffId,
                    staff.getOrganizationId(),
                    REASON_TEMPORARY_PASSWORD_EXPIRED,
                    Map.of("reason", REASON_TEMPORARY_PASSWORD_EXPIRED));
            return new LoginOutcome.Failed();
        }

        staffUsers.recordSuccessfulLogin(staffId, now);
        StaffUser reloaded =
                staffUsers.findByUsernameWithRole(staff.getUsername()).orElseThrow();
        IssuedSession issued = sessionIssuer.startSession(reloaded, now, userAgent, clientIp);
        audit.record(AuditEntryRequest.of("LOGIN_SUCCEEDED", STAFF_USER, staffId)
                .withActor(CurrentActor.staff(staffId, reloaded.getRole().getCode()))
                .withScope(reloaded.getOrganizationId(), null)
                .withChange(null, Map.of("sessionId", issued.sessionId()))
                .withSummary("Login succeeded"));
        return new LoginOutcome.Succeeded(issued);
    }

    /** The first refusal of the eligibility checks contributed by other modules (ADR-050), if any. */
    private Optional<String> refusalReason(StaffUser staff) {
        for (StaffLoginEligibility check : eligibilityChecks) {
            Optional<String> reason = check.refusalReason(staff.getOrganizationId());
            if (reason.isPresent()) {
                return reason;
            }
        }
        return Optional.empty();
    }

    private void auditFailure(
            @Nullable Long staffId, @Nullable Long organizationId, String reason, Map<String, Object> after) {
        audit.record(AuditEntryRequest.of("LOGIN_FAILED", STAFF_USER, staffId)
                .withActor(CurrentActor.ANONYMOUS)
                .withScope(organizationId, null)
                .withChange(null, after)
                .withSummary("Login failed: " + reason));
    }

    // ---------- refresh ----------

    /** Result of a refresh: a new session state, or invalid (the client must sign in again). */
    public sealed interface RefreshOutcome {
        record Succeeded(IssuedSession session) implements RefreshOutcome {}

        record Invalid() implements RefreshOutcome {}
    }

    @Transactional
    public RefreshOutcome refresh(@Nullable String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return new RefreshOutcome.Invalid();
        }
        Instant now = clock.instant();
        Optional<StaffRefreshToken> found = refreshTokens.findByTokenHashForUpdate(tokenGenerator.hash(rawToken));
        if (found.isEmpty()) {
            return new RefreshOutcome.Invalid();
        }
        StaffRefreshToken token = found.get();
        StaffSession session = token.getSession();
        StaffUser staff = session.getStaffUser();

        if (token.isUsed()) {
            // Reuse: someone presents a token that was already rotated. End the whole session (ADR-037).
            if (session.revoke(SessionRevocationReason.REUSE_DETECTED, now)) {
                audit.record(AuditEntryRequest.of("REFRESH_TOKEN_REUSE_DETECTED", STAFF_SESSION, session.getId())
                        .withActor(CurrentActor.ANONYMOUS)
                        .withScope(staff.getOrganizationId(), null)
                        .withChange(null, Map.of("staffUserId", Objects.requireNonNull(staff.getId())))
                        .withSummary("Refresh token reused; session revoked"));
            }
            return new RefreshOutcome.Invalid();
        }
        if (!session.isActiveAt(now)
                || token.isExpiredAt(now)
                || !staff.isActive()
                || refusalReason(staff).isPresent()) {
            return new RefreshOutcome.Invalid();
        }
        token.markUsed(now);
        session.markRefreshed(now);
        return new RefreshOutcome.Succeeded(sessionIssuer.issueInSession(staff, session, now));
    }

    // ---------- logout ----------

    /** Ends the session the cookie belongs to. Always succeeds for the caller (idempotent). */
    @Transactional
    public void logout(@Nullable String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        Instant now = clock.instant();
        refreshTokens.findByTokenHashForUpdate(tokenGenerator.hash(rawToken)).ifPresent(token -> {
            StaffSession session = token.getSession();
            StaffUser staff = session.getStaffUser();
            if (session.isActiveAt(now) && session.revoke(SessionRevocationReason.LOGOUT, now)) {
                long staffId = Objects.requireNonNull(staff.getId());
                audit.record(AuditEntryRequest.of("LOGOUT", STAFF_SESSION, session.getId())
                        .withActor(CurrentActor.staff(staffId, staff.getRole().getCode()))
                        .withScope(staff.getOrganizationId(), null)
                        .withSummary("Signed out"));
            }
        });
    }
}
