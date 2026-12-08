/** TanStack Query keys of the inventory screens (all under the branch, so a receipt can refresh them at once). */
export const inventoryKeys = {
  branch: (branchId: number) => ['inventory', branchId] as const,
  stock: (branchId: number) => [...inventoryKeys.branch(branchId), 'stock'] as const,
  expiring: (branchId: number, hours: number) =>
    [...inventoryKeys.branch(branchId), 'expiring', hours] as const,
  batches: (branchId: number, variantId: number, includeClosed: boolean) =>
    [...inventoryKeys.branch(branchId), 'batches', variantId, includeClosed] as const,
  movements: (branchId: number, filters: MovementFilters) =>
    [...inventoryKeys.branch(branchId), 'movements', filters] as const,
  adjustments: (branchId: number, status: string, page: number) =>
    [...inventoryKeys.branch(branchId), 'adjustments', status, page] as const,
  alerts: (branchId: number) => [...inventoryKeys.branch(branchId), 'alerts'] as const,
  alertSummary: (branchId: number) => [...inventoryKeys.branch(branchId), 'alert-summary'] as const,
};

export interface MovementFilters {
  variantId?: number | undefined;
  batchId?: number | undefined;
  type?: string | undefined;
  page: number;
}
