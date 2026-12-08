import type { StaffProfile } from '../../shared/auth';
import type { Branch, OrganizationSettings, Staff, StaffSummary } from '../../features/admin/types';
import { staffProfile } from './authFixtures';

const ORG_ADMIN_PERMISSIONS = [
  'AUTH_PROFILE_VIEW_OWN',
  'AUTH_PASSWORD_CHANGE_OWN',
  'ORGANIZATION_PROFILE_VIEW',
  'ORGANIZATION_PROFILE_MANAGE',
  'ORGANIZATION_SETTINGS_VIEW',
  'ORGANIZATION_SETTINGS_MANAGE',
  'ORGANIZATION_BRANCH_VIEW',
  'ORGANIZATION_BRANCH_MANAGE',
  'ORGANIZATION_STAFF_VIEW',
  'ORGANIZATION_STAFF_MANAGE',
  'ORGANIZATION_STAFF_SECURITY_MANAGE',
];

export function orgAdmin(): StaffProfile {
  return staffProfile({
    id: 2,
    username: 'org.admin',
    fullName: 'Karthik Raman',
    role: { code: 'ORG_ADMIN', name: 'Organization admin', scope: 'ORGANIZATION' },
    permissions: ORG_ADMIN_PERMISSIONS,
  });
}

export function branchManager(): StaffProfile {
  return staffProfile({
    id: 3,
    username: 'tng.manager',
    fullName: 'Lakshmi Narayanan',
    role: { code: 'BRANCH_MANAGER', name: 'Branch manager', scope: 'BRANCH' },
    permissions: [
      'AUTH_PROFILE_VIEW_OWN',
      'AUTH_PASSWORD_CHANGE_OWN',
      'ORGANIZATION_PROFILE_VIEW',
      'ORGANIZATION_SETTINGS_VIEW',
      'ORGANIZATION_BRANCH_VIEW',
      'ORGANIZATION_STAFF_VIEW',
      'ORGANIZATION_STAFF_MANAGE',
      'ORGANIZATION_STAFF_SECURITY_MANAGE',
    ],
  });
}

export function branchStaff(): StaffProfile {
  return staffProfile({
    id: 4,
    username: 'tng.staff',
    fullName: 'Priya Kumar',
    role: { code: 'BRANCH_STAFF', name: 'Branch staff', scope: 'BRANCH' },
    permissions: [
      'AUTH_PROFILE_VIEW_OWN',
      'AUTH_PASSWORD_CHANGE_OWN',
      'ORGANIZATION_PROFILE_VIEW',
      'ORGANIZATION_BRANCH_VIEW',
    ],
  });
}

export function superAdmin(): StaffProfile {
  return staffProfile({
    id: 1,
    username: 'admin',
    fullName: 'Platform Admin',
    organizationId: null,
    role: { code: 'SUPER_ADMIN', name: 'Platform administrator', scope: 'SYSTEM' },
    permissions: [
      'AUTH_PROFILE_VIEW_OWN',
      'AUTH_PASSWORD_CHANGE_OWN',
      'ORGANIZATION_ORGANIZATION_MANAGE',
      'ORGANIZATION_STAFF_VIEW',
      'ORGANIZATION_STAFF_MANAGE',
      'ORGANIZATION_STAFF_SECURITY_MANAGE',
    ],
  });
}

export const BRANCHES = [
  { id: 1, code: 'ANN', name: 'Anna Nagar', active: true },
  { id: 2, code: 'TNG', name: 'T. Nagar', active: true },
  { id: 3, code: 'VEL', name: 'Velachery', active: false },
];

export function branch(overrides: Partial<Branch> = {}): Branch {
  return {
    id: 2,
    code: 'TNG',
    name: 'T. Nagar',
    address: { line1: '1 Main Road', line2: null, city: 'Chennai', pincode: '600017' },
    phone: '+914424341234',
    hasPickup: true,
    hasDelivery: false,
    active: true,
    openingHours: [1, 2, 3, 4, 5, 6, 7].map((d) => ({
      dayOfWeek: d,
      closed: false,
      opensAt: '07:00',
      closesAt: '21:00',
    })),
    version: 0,
    createdAt: '2026-12-08T04:35:00Z',
    updatedAt: '2026-12-08T04:35:00Z',
    ...overrides,
  };
}

export function staff(overrides: Partial<Staff> = {}): Staff {
  return {
    id: 21,
    organizationId: 1,
    username: 'priya.an',
    fullName: 'Priya Kumar',
    email: null,
    role: { code: 'BRANCH_STAFF', name: 'Branch staff', scope: 'BRANCH' },
    branches: [{ id: 2, code: 'TNG', name: 'T. Nagar', active: true }],
    hasActiveBranch: true,
    active: true,
    locked: false,
    lockedUntil: null,
    passwordChangeRequired: false,
    temporaryPasswordExpiresAt: null,
    lastLoginAt: null,
    activeSessionCount: 1,
    manageable: true,
    version: 3,
    createdAt: '2026-12-08T05:00:00Z',
    updatedAt: '2026-12-08T05:00:00Z',
    ...overrides,
  };
}

export function summary(s: Staff): StaffSummary {
  return {
    id: s.id,
    username: s.username,
    fullName: s.fullName,
    role: s.role,
    branches: s.branches,
    hasActiveBranch: s.hasActiveBranch,
    active: s.active,
    locked: s.locked,
    lastLoginAt: s.lastLoginAt,
    manageable: s.manageable,
  };
}

export function settings(overrides: Partial<OrganizationSettings> = {}): OrganizationSettings {
  return {
    adjustmentApprovalQtyThreshold: 5,
    adjustmentApprovalValueThreshold: '500.00',
    checkoutReservationMinutes: 15,
    onlineSaleCutoffMinutes: 120,
    nearExpiryHours: 4,
    noShowRefundPolicy: 'FULL_REFUND',
    noShowRefundPercent: null,
    version: 0,
    updatedAt: '2026-12-08T04:30:00Z',
    ...overrides,
  };
}

export function problem(
  status: number,
  code: string,
  detail: string,
  errors: { field: string; message: string }[] = [],
) {
  return { status, code, title: code, detail, errors, traceId: 'trace-1' };
}
