/** Inventory API shapes (inventory-api.md). Quantities are whole units; times are ISO-8601 UTC. */

export type BatchStatus = 'ACTIVE' | 'DEPLETED' | 'EXPIRED' | 'BLOCKED';

export type MovementType =
  | 'RECEIPT_IN'
  | 'PRODUCTION_IN'
  | 'TRANSFER_IN'
  | 'RESERVE'
  | 'RESERVATION_RELEASE'
  | 'SALE_OUT'
  | 'RESERVED_SALE_OUT'
  | 'ADJUSTMENT_IN'
  | 'ADJUSTMENT_OUT'
  | 'WASTAGE_OUT'
  | 'EXPIRY_WRITE_OFF'
  | 'TRANSFER_OUT';

export interface Batch {
  id: number;
  batchNumber: string;
  variantId: number;
  sku: string;
  productName: string;
  variantName: string;
  source: 'RECEIPT' | 'PRODUCTION' | 'TRANSFER_IN';
  supplierLot: string | null;
  manufacturedAt: string;
  expiresAt: string;
  quantities: {
    received: number;
    available: number;
    reserved: number;
    sold: number;
    wasted: number;
    adjusted: number;
    transferredOut: number;
  };
  status: BatchStatus;
  expired: boolean;
  sellableOnline: boolean;
  version: number;
  createdAt: string | null;
}

export interface StockSummary {
  variantId: number;
  sku: string;
  productName: string;
  variantName: string;
  sellableQuantity: number;
  onlineSellableQuantity: number;
  reservedQuantity: number;
  expiredQuantity: number;
  activeBatchCount: number;
  nextExpiresAt: string | null;
}

export interface Movement {
  id: number;
  createdAt: string;
  type: MovementType;
  batchId: number;
  batchNumber: string;
  variantId: number;
  sku: string;
  productName: string;
  variantName: string;
  quantity: number;
  availableDelta: number;
  reservedDelta: number;
  availableAfter: number;
  reservedAfter: number;
  referenceType: string;
  referenceId: string;
  actor: string;
  actorRole: string | null;
}

export interface ReceiptInput {
  variantId: number;
  quantity: number;
  manufacturedAt: string;
  expiresAt: string | null;
  supplierLot: string | null;
}

export const MOVEMENT_LABELS: Record<MovementType, string> = {
  RECEIPT_IN: 'Stock received',
  PRODUCTION_IN: 'Produced',
  TRANSFER_IN: 'Transfer in',
  RESERVE: 'Reserved (online)',
  RESERVATION_RELEASE: 'Reservation released',
  SALE_OUT: 'Sold at counter',
  RESERVED_SALE_OUT: 'Online order handed over',
  ADJUSTMENT_IN: 'Adjustment +',
  ADJUSTMENT_OUT: 'Adjustment −',
  WASTAGE_OUT: 'Wastage',
  EXPIRY_WRITE_OFF: 'Expired – written off',
  TRANSFER_OUT: 'Transfer out',
};
