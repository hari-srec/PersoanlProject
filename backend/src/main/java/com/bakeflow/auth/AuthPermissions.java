package com.bakeflow.auth;

/**
 * Permission codes owned by the auth module (ADR-036). Seeded by {@code V202612071030__auth_seed_roles_and_permissions}
 * and granted as listed in {@code documentation/06-security/permission-matrix.md}.
 */
public final class AuthPermissions {

    /** View own staff profile, role and permissions ({@code GET /api/v1/auth/staff/me}). */
    public static final String AUTH_PROFILE_VIEW_OWN = "AUTH_PROFILE_VIEW_OWN";

    /** Change own password ({@code POST /api/v1/auth/staff/me/password}). */
    public static final String AUTH_PASSWORD_CHANGE_OWN = "AUTH_PASSWORD_CHANGE_OWN";

    private AuthPermissions() {}
}
