import { ROLE_RANK, type RoleCode } from './types';

/** Roles the caller may grant: strictly below their own; SUPER_ADMIN may grant every role (ADR-047). */
export function grantableRoles(callerRole: string | undefined): RoleCode[] {
  const all: RoleCode[] = ['ORG_ADMIN', 'BRANCH_MANAGER', 'BRANCH_STAFF'];
  if (callerRole === 'SUPER_ADMIN') {
    return all;
  }
  const rank = ROLE_RANK[callerRole as RoleCode] ?? 99;
  return all.filter((role) => ROLE_RANK[role] > rank);
}

export function isBranchRole(role: RoleCode): boolean {
  return role === 'BRANCH_MANAGER' || role === 'BRANCH_STAFF';
}
