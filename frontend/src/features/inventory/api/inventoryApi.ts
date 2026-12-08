import { httpClient } from '../../../shared/lib/httpClient';
import type { Page } from '../../admin/types';
import type { Batch, Movement, ReceiptInput, StockSummary } from '../types';
import type { MovementFilters } from './inventoryKeys';

const base = (branchId: number) => `/branches/${branchId}/inventory`;

/** Inventory endpoints (inventory-api.md §3–5). */
export const inventoryApi = {
  async receive(branchId: number, input: ReceiptInput): Promise<Batch> {
    return (await httpClient.post<Batch>(`${base(branchId)}/receipts`, input)).data;
  },
  async stock(branchId: number): Promise<StockSummary[]> {
    return (await httpClient.get<StockSummary[]>(`${base(branchId)}/stock`)).data;
  },
  async expiring(branchId: number, withinHours: number): Promise<Batch[]> {
    return (
      await httpClient.get<Batch[]>(`${base(branchId)}/expiring`, { params: { withinHours } })
    ).data;
  },
  async batches(branchId: number, variantId: number, includeClosed: boolean): Promise<Batch[]> {
    return (
      await httpClient.get<Batch[]>(`${base(branchId)}/variants/${variantId}/batches`, {
        params: { includeClosed },
      })
    ).data;
  },
  async movements(branchId: number, filters: MovementFilters): Promise<Page<Movement>> {
    return (
      await httpClient.get<Page<Movement>>(`${base(branchId)}/movements`, {
        params: {
          variantId: filters.variantId,
          batchId: filters.batchId,
          type: filters.type || undefined,
          page: filters.page,
          size: 50,
        },
      })
    ).data;
  },
};
