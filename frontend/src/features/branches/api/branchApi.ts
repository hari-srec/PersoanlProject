import { httpClient } from '../../../shared/lib/httpClient';
import type { BranchSummary } from '../types';

export const branchKeys = {
  accessible: () => ['branches', 'accessible'] as const,
};

export const branchApi = {
  /** Active branches the caller may use (branch roles: assigned only). */
  async accessible(): Promise<BranchSummary[]> {
    return (await httpClient.get<BranchSummary[]>('/branches')).data;
  },
};
