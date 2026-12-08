import { useQuery } from '@tanstack/react-query';
import { useSyncExternalStore } from 'react';
import { useAuthState } from '../../auth';
import type { ApiError } from '../../../shared/lib/apiError';
import { branchApi, branchKeys } from '../api/branchApi';
import { readStoredBranchId, resolveBranch, storeBranchId } from '../branchSelection';
import type { BranchSummary } from '../types';

const listeners = new Set<() => void>();
let version = 0;

function subscribe(listener: () => void): () => void {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

function notify(): void {
  version += 1;
  listeners.forEach((listener) => listener());
}

export interface CurrentBranch {
  /** Active branches the caller may use; empty while loading or for callers without branches. */
  branches: BranchSummary[];
  /** The selected branch (validated against `branches`), or null. */
  branch: BranchSummary | null;
  select: (branchId: number) => void;
  /** Builds a branch-scoped API path, for example `branchPath('/inventory')` → `/branches/2/inventory`. */
  branchPath: (subPath?: string) => string | null;
  isLoading: boolean;
}

/** The header branch switcher's state, shared by every component that makes branch-scoped requests. */
export function useCurrentBranch(): CurrentBranch {
  const { session } = useAuthState();
  const staffId = session?.user.id ?? null;
  const canView = session?.user.permissions.includes('ORGANIZATION_BRANCH_VIEW') ?? false;
  useSyncExternalStore(
    subscribe,
    () => version,
    () => version,
  );
  const query = useQuery<BranchSummary[], ApiError>({
    queryKey: [...branchKeys.accessible(), staffId],
    queryFn: () => branchApi.accessible(),
    enabled: staffId !== null && canView,
  });
  const branches = query.data ?? [];
  const branch = staffId === null ? null : resolveBranch(branches, readStoredBranchId(staffId));
  return {
    branches: branches.filter((b) => b.active),
    branch,
    select: (branchId) => {
      if (staffId !== null) {
        storeBranchId(staffId, branchId);
        notify();
      }
    },
    branchPath: (subPath = '') => (branch ? `/branches/${branch.id}${subPath}` : null),
    isLoading: query.isLoading,
  };
}
