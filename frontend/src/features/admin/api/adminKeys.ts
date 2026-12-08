/** TanStack Query keys of the admin area. Temporary passwords are never stored under any key. */
export const adminKeys = {
  all: ['admin'] as const,
  organization: () => [...adminKeys.all, 'organization'] as const,
  settings: () => [...adminKeys.all, 'settings'] as const,
  branches: (filter: string) => [...adminKeys.all, 'branches', filter] as const,
  branch: (id: number) => [...adminKeys.all, 'branch', id] as const,
  staffList: (query: string) => [...adminKeys.all, 'staff', 'list', query] as const,
  staff: (id: number) => [...adminKeys.all, 'staff', id] as const,
  sessions: (id: number) => [...adminKeys.all, 'staff', id, 'sessions'] as const,
  platformOrganizations: () => [...adminKeys.all, 'platform', 'organizations'] as const,
  platformOrganization: (id: number) => [...adminKeys.all, 'platform', 'organization', id] as const,
};
