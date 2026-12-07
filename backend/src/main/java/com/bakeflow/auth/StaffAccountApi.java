package com.bakeflow.auth;

/**
 * Staff account operations other modules may call (ADR-050). Grows in 3.2 slice 4 (create, role change, deactivate,
 * unlock, reset, sessions). Every method must be called inside the caller's transaction.
 */
public interface StaffAccountApi {

    /**
     * Revokes every active session of every staff member of the organization (reason {@code ADMIN_REVOKED}), for
     * example when the organization is deactivated. Access tokens already issued stay valid for at most their
     * remaining lifetime (≤ 15 minutes, OQ-36). Returns the number of sessions revoked.
     */
    int revokeAllSessionsOfOrganization(long organizationId);
}
