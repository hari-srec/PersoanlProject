package com.bakeflow.auth;

import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Staff account operations for the organization module (ADR-050). Authorisation (who may manage whom, ADR-047) is
 * the caller's job; auth enforces account invariants, optimistic locking ({@code version}), session revocation and
 * the password policy. Every method must run inside the caller's transaction; auditing is also the caller's job.
 */
public interface StaffAccountApi {

    /** All roles, highest rank first. */
    List<RoleView> roles();

    Optional<RoleView> role(String code);

    Optional<StaffAccountView> find(long staffId);

    /** Every account of an organization (active and inactive). */
    List<StaffAccountView> findByOrganization(long organizationId);

    /** Usernames are compared in lower case. */
    boolean usernameExists(String username);

    /** Whether another account (not {@code exceptStaffId}) uses this email. */
    boolean emailInUse(String email, @Nullable Long exceptStaffId);

    /**
     * Creates an active account with a generated temporary password that passes the full policy for that account and
     * expires after 72 hours; the password must be changed at the first login (ADR-051).
     */
    IssuedTemporaryPassword create(NewStaffAccount account);

    StaffAccountView updateProfile(long staffId, String fullName, @Nullable String email, long version);

    /** Changes the role and revokes all sessions ({@code ROLE_CHANGED}). */
    StaffAccountChange changeRole(long staffId, String roleCode, long version);

    /** Deactivates and revokes all sessions ({@code ACCOUNT_DEACTIVATED}). */
    StaffAccountChange deactivate(long staffId, long version);

    /**
     * Checks {@code version} and increments it, for changes stored outside {@code staff_user} (branch assignments), so
     * optimistic locking also covers them. Returns the new version.
     */
    long bumpVersion(long staffId, long version);

    /** Reactivates; does not unlock or reset the password. */
    StaffAccountView reactivate(long staffId, long version);

    /** Clears the lock and the failure counter; returns the account as it was before. */
    StaffAccountView unlock(long staffId);

    /** New temporary password, unlocks the account and revokes all sessions ({@code ADMIN_REVOKED}). */
    IssuedTemporaryPassword resetPassword(long staffId);

    List<SessionView> activeSessions(long staffId);

    /** Revokes one active session of this staff member; {@code false} if there is none with that ID. */
    boolean revokeSession(long staffId, long sessionId);

    int revokeAllSessions(long staffId);

    /**
     * Revokes every active session of every staff member of the organization (reason {@code ADMIN_REVOKED}), for
     * example when the organization is deactivated. Returns the number of sessions revoked.
     */
    int revokeAllSessionsOfOrganization(long organizationId);

    /**
     * Active ORG_ADMINs of the organization as a locking read. Call it only after locking the organization row, so
     * concurrent role changes and deactivations are serialised (ADR-047).
     */
    long countActiveOrgAdmins(long organizationId);
}
