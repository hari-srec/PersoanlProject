package com.bakeflow.auth.application;

import com.bakeflow.auth.AuthPermissions;
import com.bakeflow.auth.api.dto.AuthTokenResponse;
import com.bakeflow.auth.api.dto.StaffProfileResponse;
import com.bakeflow.auth.domain.StaffRefreshToken;
import com.bakeflow.auth.domain.StaffSession;
import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.auth.infrastructure.persistence.StaffRefreshTokenRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffSessionRepository;
import com.bakeflow.auth.infrastructure.security.AccessTokenIssuer;
import com.bakeflow.auth.infrastructure.security.AuthProperties;
import com.bakeflow.auth.infrastructure.security.RefreshTokenGenerator;
import com.bakeflow.auth.infrastructure.security.RolePermissionCache;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Shared steps of login, refresh and password change: start a session, issue a refresh token in it, sign an access
 * token and build the response. Runs inside the caller's transaction.
 */
@Component
class SessionIssuer {

    private final StaffSessionRepository sessions;
    private final StaffRefreshTokenRepository refreshTokens;
    private final RefreshTokenGenerator tokenGenerator;
    private final AccessTokenIssuer accessTokens;
    private final RolePermissionCache permissions;
    private final StaffProfileMapper mapper;
    private final AuthProperties properties;

    SessionIssuer(
            StaffSessionRepository sessions,
            StaffRefreshTokenRepository refreshTokens,
            RefreshTokenGenerator tokenGenerator,
            AccessTokenIssuer accessTokens,
            RolePermissionCache permissions,
            StaffProfileMapper mapper,
            AuthProperties properties) {
        this.sessions = sessions;
        this.refreshTokens = refreshTokens;
        this.tokenGenerator = tokenGenerator;
        this.accessTokens = accessTokens;
        this.permissions = permissions;
        this.mapper = mapper;
        this.properties = properties;
    }

    /** New session (login, password change). */
    IssuedSession startSession(StaffUser staff, Instant now, @Nullable String userAgent, @Nullable String clientIp) {
        StaffSession session =
                sessions.save(StaffSession.start(staff, now, properties.sessionTtl(), userAgent, clientIp));
        return issueInSession(staff, session, now);
    }

    /** New refresh token and access token in an existing session (refresh). */
    IssuedSession issueInSession(StaffUser staff, StaffSession session, Instant now) {
        String rawToken = tokenGenerator.newToken();
        refreshTokens.save(StaffRefreshToken.issue(session, tokenGenerator.hash(rawToken), now));
        long sessionId = Objects.requireNonNull(session.getId(), "session must be saved");
        AccessTokenIssuer.IssuedAccessToken access = accessTokens.issue(
                Objects.requireNonNull(staff.getId()),
                staff.getOrganizationId(),
                staff.getRole().getCode(),
                sessionId,
                staff.isPasswordChangeRequired());
        AuthTokenResponse body = new AuthTokenResponse(
                access.token(),
                "Bearer",
                access.expiresInSeconds(),
                access.expiresAt(),
                session.getExpiresAt(),
                profile(staff));
        return new IssuedSession(body, rawToken, Duration.between(now, session.getExpiresAt()), sessionId);
    }

    /** Profile with the effective permissions (only the two "own" ones while a password change is required). */
    StaffProfileResponse profile(StaffUser staff) {
        Set<String> effective = staff.isPasswordChangeRequired()
                ? Set.of(AuthPermissions.AUTH_PROFILE_VIEW_OWN, AuthPermissions.AUTH_PASSWORD_CHANGE_OWN)
                : permissions.permissionsOf(staff.getRole().getCode()).orElse(Set.of());
        return mapper.toResponse(staff, List.copyOf(new TreeSet<>(effective)));
    }
}
