import { httpClient } from '../../../shared/lib/httpClient';
import type { BranchSummary } from '../../branches';
import type {
  Branch,
  BranchInput,
  OpeningHours,
  Organization,
  OrganizationInput,
  OrganizationSettings,
  Page,
  RoleCode,
  Staff,
  StaffSession,
  StaffSummary,
  TemporaryPassword,
} from '../types';

type SettingsInput = Omit<OrganizationSettings, 'version' | 'updatedAt'>;

/** Organization, branch and staff endpoints (organization-api.md, branch-api.md, staff-api.md). */
export const adminApi = {
  // ---- own organization ----
  async organization(): Promise<Organization> {
    return (await httpClient.get<Organization>('/organization')).data;
  },
  async updateOrganization(input: OrganizationInput, version: number): Promise<Organization> {
    return (await httpClient.put<Organization>('/organization', { ...input, version })).data;
  },
  async settings(): Promise<OrganizationSettings> {
    return (await httpClient.get<OrganizationSettings>('/organization/settings')).data;
  },
  async updateSettings(input: SettingsInput, version: number): Promise<OrganizationSettings> {
    return (
      await httpClient.put<OrganizationSettings>('/organization/settings', { ...input, version })
    ).data;
  },

  // ---- branches ----
  async branches(active: 'true' | 'false' | 'all'): Promise<BranchSummary[]> {
    return (await httpClient.get<BranchSummary[]>('/branches', { params: { active } })).data;
  },
  async branch(id: number): Promise<Branch> {
    return (await httpClient.get<Branch>(`/branches/${id}`)).data;
  },
  async createBranch(
    input: BranchInput & { code: string; openingHours?: OpeningHours[] },
  ): Promise<Branch> {
    return (await httpClient.post<Branch>('/branches', input)).data;
  },
  async updateBranch(id: number, input: BranchInput, version: number): Promise<Branch> {
    return (await httpClient.put<Branch>(`/branches/${id}`, { ...input, version })).data;
  },
  async updateOpeningHours(
    id: number,
    openingHours: OpeningHours[],
    version: number,
  ): Promise<Branch> {
    return (
      await httpClient.put<Branch>(`/branches/${id}/opening-hours`, { openingHours, version })
    ).data;
  },
  async setBranchActive(id: number, active: boolean, version: number): Promise<Branch> {
    const action = active ? 'reactivate' : 'deactivate';
    return (await httpClient.post<Branch>(`/branches/${id}/${action}`, { version })).data;
  },

  // ---- staff ----
  async staffList(params: Record<string, string | number | boolean>): Promise<Page<StaffSummary>> {
    return (await httpClient.get<Page<StaffSummary>>('/staff', { params })).data;
  },
  async staff(id: number): Promise<Staff> {
    return (await httpClient.get<Staff>(`/staff/${id}`)).data;
  },
  async createStaff(input: {
    username: string;
    fullName: string;
    email: string | null;
    roleCode: RoleCode;
    branchIds: number[];
    organizationId?: number;
  }): Promise<TemporaryPassword> {
    return (await httpClient.post<TemporaryPassword>('/staff', input)).data;
  },
  async updateStaff(
    id: number,
    fullName: string,
    email: string | null,
    version: number,
  ): Promise<Staff> {
    return (await httpClient.put<Staff>(`/staff/${id}`, { fullName, email, version })).data;
  },
  async changeRole(
    id: number,
    roleCode: RoleCode,
    branchIds: number[],
    version: number,
  ): Promise<Staff> {
    return (await httpClient.put<Staff>(`/staff/${id}/role`, { roleCode, branchIds, version }))
      .data;
  },
  async changeBranches(id: number, branchIds: number[], version: number): Promise<Staff> {
    return (await httpClient.put<Staff>(`/staff/${id}/branches`, { branchIds, version })).data;
  },
  async setStaffActive(id: number, active: boolean, version: number): Promise<Staff> {
    const action = active ? 'reactivate' : 'deactivate';
    return (await httpClient.post<Staff>(`/staff/${id}/${action}`, { version })).data;
  },
  async unlock(id: number): Promise<Staff> {
    return (await httpClient.post<Staff>(`/staff/${id}/unlock`)).data;
  },
  async resetPassword(id: number): Promise<TemporaryPassword> {
    return (await httpClient.post<TemporaryPassword>(`/staff/${id}/password-reset`)).data;
  },
  async sessions(id: number): Promise<StaffSession[]> {
    return (await httpClient.get<StaffSession[]>(`/staff/${id}/sessions`)).data;
  },
  async revokeSession(id: number, sessionId: number): Promise<void> {
    await httpClient.post(`/staff/${id}/sessions/${sessionId}/revoke`);
  },
  async revokeAllSessions(id: number): Promise<void> {
    await httpClient.post(`/staff/${id}/sessions/revoke-all`);
  },

  // ---- platform (SUPER_ADMIN) ----
  async platformOrganizations(): Promise<Page<Organization>> {
    return (
      await httpClient.get<Page<Organization>>('/platform/organizations', { params: { size: 100 } })
    ).data;
  },
  async platformOrganization(id: number): Promise<Organization> {
    return (await httpClient.get<Organization>(`/platform/organizations/${id}`)).data;
  },
  async createOrganization(input: OrganizationInput): Promise<Organization> {
    return (await httpClient.post<Organization>('/platform/organizations', input)).data;
  },
  async updatePlatformOrganization(
    id: number,
    input: OrganizationInput,
    version: number,
  ): Promise<Organization> {
    return (
      await httpClient.put<Organization>(`/platform/organizations/${id}`, { ...input, version })
    ).data;
  },
  async setOrganizationActive(id: number, active: boolean, version: number): Promise<Organization> {
    const action = active ? 'reactivate' : 'deactivate';
    return (
      await httpClient.post<Organization>(`/platform/organizations/${id}/${action}`, { version })
    ).data;
  },
};
