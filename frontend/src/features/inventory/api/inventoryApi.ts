import { httpClient } from '../../../shared/lib/httpClient';
import type { Page } from '../../admin/types';
import type {
  Adjustment,
  AdjustmentInput,
  Alerts,
  AlertSummary,
  Batch,
  Movement,
  ReceiptInput,
  StockSummary,
  WriteOff,
} from '../types';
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

  async adjust(branchId: number, input: AdjustmentInput): Promise<Adjustment> {
    return (await httpClient.post<Adjustment>(`${base(branchId)}/adjustments`, input)).data;
  },
  async adjustments(branchId: number, status: string, page: number): Promise<Page<Adjustment>> {
    return (
      await httpClient.get<Page<Adjustment>>(`${base(branchId)}/adjustments`, {
        params: { status: status || undefined, page, size: 50 },
      })
    ).data;
  },
  async decide(
    branchId: number,
    adjustment: Adjustment,
    action: 'approve' | 'reject' | 'cancel',
    comment: string | null,
  ): Promise<Adjustment> {
    return (
      await httpClient.post<Adjustment>(
        `${base(branchId)}/adjustments/${adjustment.id}/${action}`,
        {
          comment,
          version: adjustment.version,
        },
      )
    ).data;
  },
  async writeOff(branchId: number, batchIds: number[]): Promise<WriteOff[]> {
    return (await httpClient.post<WriteOff[]>(`${base(branchId)}/expiry-write-offs`, { batchIds }))
      .data;
  },
  async setBlocked(branchId: number, batch: Batch, block: boolean, reason: string): Promise<Batch> {
    return (
      await httpClient.post<Batch>(
        `${base(branchId)}/batches/${batch.id}/${block ? 'block' : 'unblock'}`,
        { reason, version: batch.version },
      )
    ).data;
  },
  async alerts(branchId: number): Promise<Alerts> {
    return (await httpClient.get<Alerts>(`${base(branchId)}/alerts`)).data;
  },
  async alertSummary(branchId: number): Promise<AlertSummary> {
    return (await httpClient.get<AlertSummary>(`${base(branchId)}/alerts/summary`)).data;
  },
};
