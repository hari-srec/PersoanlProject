package com.bakeflow.auth.domain;

import com.bakeflow.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * A staff account (ADR-009, ADR-035). Owned by the auth module; managed by the organization module (3.2) through
 * the auth module's published API.
 *
 * <p>Login bookkeeping ({@code failedLoginCount}, {@code lastFailedLoginAt}, {@code lockedUntil},
 * {@code lastLoginAt}) is mapped {@code updatable = false}: it is written only by targeted UPDATE statements in
 * {@code StaffUserRepository}, so logins never change {@code version} or {@code updated_*} (ADR-040).
 */
@Entity
@Table(name = "staff_user")
public class StaffUser extends BaseEntity {

    private static final Pattern USERNAME = Pattern.compile("^[a-z0-9][a-z0-9._-]{2,49}$");

    @Column(name = "organization_id")
    private @Nullable Long organizationId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "role_id", nullable = false)
    private Role role;

    @Column(name = "username", nullable = false, length = 50)
    private String username;

    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    @Column(name = "email", length = 254)
    private @Nullable String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "password_changed_at", nullable = false)
    private Instant passwordChangedAt;

    @Column(name = "is_password_change_required", nullable = false)
    private boolean passwordChangeRequired;

    @Column(name = "temporary_password_expires_at")
    private @Nullable Instant temporaryPasswordExpiresAt;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "failed_login_count", nullable = false, updatable = false)
    private int failedLoginCount;

    @Column(name = "last_failed_login_at", updatable = false)
    private @Nullable Instant lastFailedLoginAt;

    @Column(name = "locked_until", updatable = false)
    private @Nullable Instant lockedUntil;

    @Column(name = "last_login_at", updatable = false)
    private @Nullable Instant lastLoginAt;

    protected StaffUser() {
        // for JPA
        this.role = new Role();
        this.username = "";
        this.fullName = "";
        this.passwordHash = "";
        this.passwordChangedAt = Instant.EPOCH;
    }

    @SuppressWarnings("java:S107") // one argument per required field
    private StaffUser(
            @Nullable Long organizationId,
            Role role,
            String username,
            String fullName,
            @Nullable String email,
            String passwordHash,
            Instant passwordChangedAt,
            boolean passwordChangeRequired) {
        this.organizationId = organizationId;
        this.role = role;
        this.username = username;
        this.fullName = fullName;
        this.email = email;
        this.passwordHash = passwordHash;
        this.passwordChangedAt = passwordChangedAt;
        this.passwordChangeRequired = passwordChangeRequired;
    }

    /**
     * Creates a new active account. {@code passwordHash} must already be encoded; the username is normalised to lower
     * case and validated. SUPER_ADMIN accounts have no organization; every other role needs one (ADR-035).
     */
    @SuppressWarnings("java:S107")
    public static StaffUser create(
            @Nullable Long organizationId,
            Role role,
            String username,
            String fullName,
            @Nullable String email,
            String passwordHash,
            Instant now,
            boolean passwordChangeRequired) {
        Objects.requireNonNull(role, "role");
        boolean systemRole = role.getScope() == RoleScope.SYSTEM;
        if (systemRole && organizationId != null) {
            throw new IllegalArgumentException("A " + role.getCode() + " account must not belong to an organization");
        }
        if (!systemRole && organizationId == null) {
            throw new IllegalArgumentException("A " + role.getCode() + " account needs an organization");
        }
        String normalisedUsername = normaliseUsername(username);
        if (!USERNAME.matcher(normalisedUsername).matches()) {
            throw new IllegalArgumentException(
                    "username must be 3-50 characters: lower-case letters, digits, '.', '_' or '-'");
        }
        if (fullName.isBlank() || fullName.length() > 150) {
            throw new IllegalArgumentException("fullName must be 1-150 characters");
        }
        String normalisedEmail = normaliseEmail(email);
        return new StaffUser(
                organizationId,
                role,
                normalisedUsername,
                fullName.trim(),
                normalisedEmail,
                Objects.requireNonNull(passwordHash, "passwordHash"),
                now,
                passwordChangeRequired);
    }

    /** Usernames are compared and stored in lower case (unique regardless of case). */
    public static String normaliseUsername(String username) {
        return username.trim().toLowerCase(Locale.ROOT);
    }

    /** Sets a new encoded password and clears the "change required" flag. */
    public void changePassword(String newPasswordHash, Instant now) {
        this.passwordHash = Objects.requireNonNull(newPasswordHash, "newPasswordHash");
        this.passwordChangedAt = now;
        this.passwordChangeRequired = false;
        this.temporaryPasswordExpiresAt = null;
    }

    /**
     * Sets a server-generated temporary password (ADR-051): must be changed at the next login and expires at
     * {@code expiresAt}.
     */
    public void issueTemporaryPassword(String passwordHash, Instant now, Instant expiresAt) {
        this.passwordHash = Objects.requireNonNull(passwordHash, "passwordHash");
        this.passwordChangedAt = now;
        this.passwordChangeRequired = true;
        this.temporaryPasswordExpiresAt = expiresAt;
    }

    /** True when an unused temporary password has expired (login is then refused). */
    public boolean isTemporaryPasswordExpiredAt(Instant now) {
        return passwordChangeRequired
                && temporaryPasswordExpiresAt != null
                && !now.isBefore(temporaryPasswordExpiresAt);
    }

    /** Name and email; the username never changes (OQ-47). */
    public void updateProfile(String fullName, @Nullable String email) {
        if (fullName.isBlank() || fullName.length() > 150) {
            throw new IllegalArgumentException("fullName must be 1-150 characters");
        }
        this.fullName = fullName.trim();
        this.email = normaliseEmail(email);
    }

    /** A new role of the same kind: platform roles (no organization) and organization roles never swap. */
    public void changeRole(Role newRole) {
        boolean systemRole = newRole.getScope() == RoleScope.SYSTEM;
        if (systemRole != (organizationId == null)) {
            throw new IllegalArgumentException("Cannot change between platform and organization roles");
        }
        this.role = newRole;
    }

    public void deactivate() {
        this.active = false;
    }

    public void reactivate() {
        this.active = true;
    }

    /** Lower case, trimmed; blank becomes {@code null}. */
    public static @Nullable String normaliseEmail(@Nullable String email) {
        return email == null || email.isBlank() ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    /** True while {@code now} is before {@code lockedUntil}. */
    public boolean isLockedAt(Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    public @Nullable Long getOrganizationId() {
        return organizationId;
    }

    public Role getRole() {
        return role;
    }

    public String getUsername() {
        return username;
    }

    public String getFullName() {
        return fullName;
    }

    public @Nullable String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Instant getPasswordChangedAt() {
        return passwordChangedAt;
    }

    public boolean isPasswordChangeRequired() {
        return passwordChangeRequired;
    }

    /** Set while a temporary password issued by an administrator is unused (ADR-051, 3.2 slice 4); else null. */
    public @Nullable Instant getTemporaryPasswordExpiresAt() {
        return temporaryPasswordExpiresAt;
    }

    public boolean isActive() {
        return active;
    }

    public int getFailedLoginCount() {
        return failedLoginCount;
    }

    public @Nullable Instant getLastFailedLoginAt() {
        return lastFailedLoginAt;
    }

    public @Nullable Instant getLockedUntil() {
        return lockedUntil;
    }

    public @Nullable Instant getLastLoginAt() {
        return lastLoginAt;
    }
}
