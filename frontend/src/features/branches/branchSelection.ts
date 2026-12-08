import type { BranchSummary } from './types';

/**
 * The selected branch is a non-sensitive UI preference kept in localStorage under `bakeflow.branch.<staffId>`
 * (owner decision, plan §5). It is validated against the current list on every load; the server re-checks access on
 * every request anyway.
 */
export function storageKey(staffId: number): string {
  return `bakeflow.branch.${staffId}`;
}

export function readStoredBranchId(staffId: number): number | null {
  try {
    const raw = window.localStorage.getItem(storageKey(staffId));
    const id = raw === null ? NaN : Number(raw);
    return Number.isInteger(id) ? id : null;
  } catch {
    return null;
  }
}

export function storeBranchId(staffId: number, branchId: number): void {
  try {
    window.localStorage.setItem(storageKey(staffId), String(branchId));
  } catch {
    // storage unavailable (private mode): the selection just is not remembered
  }
}

/** The stored branch if it is still accessible and active; otherwise the first accessible branch (or null). */
export function resolveBranch(
  branches: BranchSummary[],
  storedId: number | null,
): BranchSummary | null {
  const usable = branches.filter((b) => b.active);
  return usable.find((b) => b.id === storedId) ?? usable[0] ?? null;
}
