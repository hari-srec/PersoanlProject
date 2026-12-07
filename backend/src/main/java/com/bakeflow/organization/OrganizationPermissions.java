package com.bakeflow.organization;

/**
 * Permission codes owned by the organization module (ADR-036). Seeded by
 * {@code V202612071300__organization_seed_permissions} and granted as listed in
 * {@code documentation/06-security/permission-matrix.md} §5.1.
 */
public final class OrganizationPermissions {

    /** SUPER_ADMIN: create, view, edit and deactivate organizations. */
    public static final String ORGANIZATION_ORGANIZATION_MANAGE = "ORGANIZATION_ORGANIZATION_MANAGE";

    /** View own organization profile. */
    public static final String ORGANIZATION_PROFILE_VIEW = "ORGANIZATION_PROFILE_VIEW";

    /** Edit own organization profile. */
    public static final String ORGANIZATION_PROFILE_MANAGE = "ORGANIZATION_PROFILE_MANAGE";

    /** View organization settings. */
    public static final String ORGANIZATION_SETTINGS_VIEW = "ORGANIZATION_SETTINGS_VIEW";

    /** Edit organization settings. */
    public static final String ORGANIZATION_SETTINGS_MANAGE = "ORGANIZATION_SETTINGS_MANAGE";

    /** View branches (branch roles: assigned branches only). */
    public static final String ORGANIZATION_BRANCH_VIEW = "ORGANIZATION_BRANCH_VIEW";

    /** Create, edit, set opening hours, deactivate and reactivate branches. */
    public static final String ORGANIZATION_BRANCH_MANAGE = "ORGANIZATION_BRANCH_MANAGE";

    /** View staff (managers: staff of their branches). */
    public static final String ORGANIZATION_STAFF_VIEW = "ORGANIZATION_STAFF_VIEW";

    /** Create staff, edit profile, change role, assign branches, deactivate and reactivate. */
    public static final String ORGANIZATION_STAFF_MANAGE = "ORGANIZATION_STAFF_MANAGE";

    /** Unlock, reset password, list and revoke sessions of other staff. */
    public static final String ORGANIZATION_STAFF_SECURITY_MANAGE = "ORGANIZATION_STAFF_SECURITY_MANAGE";

    private OrganizationPermissions() {}
}
