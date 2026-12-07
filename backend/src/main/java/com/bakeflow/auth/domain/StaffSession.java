package com.bakeflow.auth.domain;

import com.bakeflow.shared.security.ActorKeys;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * One login on one device: the refresh token family (ADR-037). Rows are inserted at login; afterwards only
 * {@code lastRefreshedAt} and, once, the revocation columns change.
 */
@Entity
@Table(name = "staff_session")
public class StaffSession {

    private static final int MAX_USER_AGENT = 255;
    private static final int MAX_CLIENT_IP = 45;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "staff_user_id", nullable = false, updatable = false)
    private StaffUser staffUser;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "last_refreshed_at")
    private @Nullable Instant lastRefreshedAt;

    @Column(name = "revoked_at")
    private @Nullable Instant revokedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "revoked_reason", length = 30)
    private @Nullable SessionRevocationReason revokedReason;

    @Column(name = "user_agent", length = MAX_USER_AGENT, updatable = false)
    private @Nullable String userAgent;

    @Column(name = "client_ip", length = MAX_CLIENT_IP, updatable = false)
    private @Nullable String clientIp;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "created_by", nullable = false, updatable = false, length = 64)
    private String createdBy;

    protected StaffSession() {
        // for JPA
        this.staffUser = new StaffUser();
        this.expiresAt = Instant.EPOCH;
        this.createdAt = Instant.EPOCH;
        this.createdBy = ActorKeys.SYSTEM;
    }

    private StaffSession(
            StaffUser staffUser,
            Instant now,
            Instant expiresAt,
            @Nullable String userAgent,
            @Nullable String clientIp,
            String createdBy) {
        this.staffUser = staffUser;
        this.createdAt = now;
        this.expiresAt = expiresAt;
        this.userAgent = userAgent;
        this.clientIp = clientIp;
        this.createdBy = createdBy;
    }

    /** Starts a session at login. The user agent is truncated; IPs longer than 45 characters are dropped. */
    public static StaffSession start(
            StaffUser staffUser,
            Instant now,
            Duration lifetime,
            @Nullable String userAgent,
            @Nullable String clientIp) {
        Objects.requireNonNull(staffUser, "staffUser");
        Long staffUserId = Objects.requireNonNull(staffUser.getId(), "staff user must be saved first");
        if (lifetime.isNegative() || lifetime.isZero()) {
            throw new IllegalArgumentException("lifetime must be positive");
        }
        String agent = userAgent == null || userAgent.isBlank()
                ? null
                : userAgent.substring(0, Math.min(userAgent.length(), MAX_USER_AGENT));
        String ip = clientIp == null || clientIp.isBlank() || clientIp.length() > MAX_CLIENT_IP ? null : clientIp;
        return new StaffSession(staffUser, now, now.plus(lifetime), agent, ip, ActorKeys.staff(staffUserId));
    }

    /** Active = not revoked and not yet at its absolute end. */
    public boolean isActiveAt(Instant now) {
        return revokedAt == null && now.isBefore(expiresAt);
    }

    /** Ends the session. A session is revoked at most once; later calls keep the first reason and return false. */
    public boolean revoke(SessionRevocationReason reason, Instant now) {
        if (revokedAt != null) {
            return false;
        }
        this.revokedAt = now;
        this.revokedReason = Objects.requireNonNull(reason, "reason");
        return true;
    }

    public void markRefreshed(Instant now) {
        this.lastRefreshedAt = now;
    }

    public @Nullable Long getId() {
        return id;
    }

    public StaffUser getStaffUser() {
        return staffUser;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public @Nullable Instant getLastRefreshedAt() {
        return lastRefreshedAt;
    }

    public @Nullable Instant getRevokedAt() {
        return revokedAt;
    }

    public @Nullable SessionRevocationReason getRevokedReason() {
        return revokedReason;
    }

    public @Nullable String getUserAgent() {
        return userAgent;
    }

    public @Nullable String getClientIp() {
        return clientIp;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getCreatedBy() {
        return createdBy;
    }
}
