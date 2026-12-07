package com.bakeflow.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * One issued refresh token (ADR-037). Only the SHA-256 hash is stored. {@code usedAt} is set once, when the token is
 * rotated; presenting it again is reuse.
 */
@Entity
@Table(name = "staff_refresh_token")
public class StaffRefreshToken {

    private static final Pattern HASH = Pattern.compile("^[0-9a-f]{64}$");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "staff_session_id", nullable = false, updatable = false)
    private StaffSession session;

    @Column(name = "token_hash", nullable = false, updatable = false, length = 64, columnDefinition = "char(64)")
    private String tokenHash;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private @Nullable Instant usedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "created_by", nullable = false, updatable = false, length = 64)
    private String createdBy;

    protected StaffRefreshToken() {
        // for JPA
        this.session = new StaffSession();
        this.tokenHash = "";
        this.expiresAt = Instant.EPOCH;
        this.createdAt = Instant.EPOCH;
        this.createdBy = "";
    }

    private StaffRefreshToken(StaffSession session, String tokenHash, Instant now) {
        this.session = session;
        this.tokenHash = tokenHash;
        this.expiresAt = session.getExpiresAt();
        this.createdAt = now;
        this.createdBy = session.getCreatedBy();
    }

    /** Issues a token for the session; it expires with the session. */
    public static StaffRefreshToken issue(StaffSession session, String tokenHash, Instant now) {
        Objects.requireNonNull(session, "session");
        if (!HASH.matcher(tokenHash).matches()) {
            throw new IllegalArgumentException("tokenHash must be 64 lower-case hex characters");
        }
        return new StaffRefreshToken(session, tokenHash, now);
    }

    public boolean isUsed() {
        return usedAt != null;
    }

    public boolean isExpiredAt(Instant now) {
        return !now.isBefore(expiresAt);
    }

    /** Marks the token as rotated. */
    public void markUsed(Instant now) {
        if (usedAt != null) {
            throw new IllegalStateException("Refresh token was already used");
        }
        this.usedAt = now;
    }

    public @Nullable Long getId() {
        return id;
    }

    public StaffSession getSession() {
        return session;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public @Nullable Instant getUsedAt() {
        return usedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getCreatedBy() {
        return createdBy;
    }
}
