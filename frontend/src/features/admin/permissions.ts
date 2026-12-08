/** Permission codes of the organization module (permission-matrix.md §5.1). Cosmetic in the UI only. */
export const PERMISSIONS = {
  organizationManage: 'ORGANIZATION_ORGANIZATION_MANAGE',
  profileView: 'ORGANIZATION_PROFILE_VIEW',
  profileManage: 'ORGANIZATION_PROFILE_MANAGE',
  settingsView: 'ORGANIZATION_SETTINGS_VIEW',
  settingsManage: 'ORGANIZATION_SETTINGS_MANAGE',
  branchView: 'ORGANIZATION_BRANCH_VIEW',
  branchManage: 'ORGANIZATION_BRANCH_MANAGE',
  staffView: 'ORGANIZATION_STAFF_VIEW',
  staffManage: 'ORGANIZATION_STAFF_MANAGE',
  staffSecurityManage: 'ORGANIZATION_STAFF_SECURITY_MANAGE',
} as const;

/** Permissions that open the admin area (any one is enough). */
export const ADMIN_PERMISSIONS: string[] = [
  PERMISSIONS.organizationManage,
  PERMISSIONS.profileManage,
  PERMISSIONS.settingsView,
  PERMISSIONS.branchManage,
  PERMISSIONS.staffView,
  'CATALOG_MANAGE',
];

export function hasAny(
  permissions: readonly string[] | undefined,
  required: readonly string[],
): boolean {
  return !!permissions && required.some((p) => permissions.includes(p));
}
