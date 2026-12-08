/** Item of GET /api/v1/branches (branch-api.md §3): the branch switcher's source. */
export interface BranchSummary {
  id: number;
  code: string;
  name: string;
  active: boolean;
}
