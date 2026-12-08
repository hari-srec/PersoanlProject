/** Shapes of the organization, branch and staff APIs (documentation/04-api-documentation, module 3.2). */

export interface Address {
  line1: string;
  line2: string | null;
  city: string;
  pincode: string;
}

export interface Organization {
  id: number;
  legalName: string;
  displayName: string;
  gstin: string;
  stateCode: string;
  stateName: string;
  address: Address;
  phone: string;
  email: string;
  active: boolean;
  version: number;
  createdAt: string;
  updatedAt: string;
}

export interface OrganizationInput {
  legalName: string;
  displayName: string;
  gstin: string;
  address: Address;
  phone: string;
  email: string;
}

export type NoShowRefundPolicy = 'FULL_REFUND' | 'PARTIAL_REFUND' | 'NO_REFUND';

export interface OrganizationSettings {
  adjustmentApprovalQtyThreshold: number;
  /** Money as a decimal string, for example "500.00". */
  adjustmentApprovalValueThreshold: string;
  checkoutReservationMinutes: number;
  onlineSaleCutoffMinutes: number;
  nearExpiryHours: number;
  noShowRefundPolicy: NoShowRefundPolicy;
  noShowRefundPercent: string | null;
  version: number;
  updatedAt: string;
}

export interface OpeningHours {
  /** 1 = Monday … 7 = Sunday. */
  dayOfWeek: number;
  closed: boolean;
  /** "HH:mm", IST; null when closed. */
  opensAt: string | null;
  closesAt: string | null;
}

export interface Branch {
  id: number;
  code: string;
  name: string;
  address: Address;
  phone: string;
  hasPickup: boolean;
  hasDelivery: boolean;
  active: boolean;
  openingHours: OpeningHours[];
  version: number;
  createdAt: string;
  updatedAt: string;
}

export interface BranchInput {
  name: string;
  address: Address;
  phone: string;
  hasPickup: boolean;
  hasDelivery: boolean;
}

export interface StaffRole {
  code: RoleCode;
  name: string;
  scope: string;
}

export type RoleCode = 'SUPER_ADMIN' | 'ORG_ADMIN' | 'BRANCH_MANAGER' | 'BRANCH_STAFF';

export interface StaffBranch {
  id: number;
  code: string;
  name: string;
  active: boolean;
}

export interface StaffSummary {
  id: number;
  username: string;
  fullName: string;
  role: StaffRole;
  branches: StaffBranch[];
  hasActiveBranch: boolean;
  active: boolean;
  locked: boolean;
  lastLoginAt: string | null;
  manageable: boolean;
}

export interface Staff extends StaffSummary {
  organizationId: number | null;
  email: string | null;
  lockedUntil: string | null;
  passwordChangeRequired: boolean;
  temporaryPasswordExpiresAt: string | null;
  activeSessionCount: number;
  version: number;
  createdAt: string;
  updatedAt: string;
}

/** Returned once by create and password reset; kept only in component state, never cached (ADR-051). */
export interface TemporaryPassword {
  staff: Staff;
  temporaryPassword: string;
  expiresAt: string;
}

export interface StaffSession {
  id: number;
  createdAt: string;
  lastRefreshedAt: string | null;
  expiresAt: string;
  userAgent: string | null;
  clientIp: string | null;
}

export interface Page<T> {
  content: T[];
  page: { number: number; size: number; totalElements: number; totalPages: number };
}

/** Role rank (ADR-047): lower ranks higher. */
export const ROLE_RANK: Record<RoleCode, number> = {
  SUPER_ADMIN: 1,
  ORG_ADMIN: 2,
  BRANCH_MANAGER: 3,
  BRANCH_STAFF: 4,
};

export const ROLE_NAMES: Record<RoleCode, string> = {
  SUPER_ADMIN: 'Platform administrator',
  ORG_ADMIN: 'Organization admin',
  BRANCH_MANAGER: 'Branch manager',
  BRANCH_STAFF: 'Branch staff',
};
