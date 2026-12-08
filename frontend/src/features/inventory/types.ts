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

export type AdjustmentDirection = 'INCREASE' | 'DECREASE';
export type AdjustmentReason =
  'COUNT_CORRECTION' | 'FOUND_STOCK' | 'RECEIPT_CORRECTION' | 'QUALITY_HOLD' | 'OTHER';
export type AdjustmentStatus = 'APPLIED' | 'PENDING' | 'REJECTED' | 'CANCELLED' | 'EXPIRED';

/** inventory-api.md §9. Cost fields are filled only for roles with CATALOG_COST_VIEW; the UI never shows them. */
export interface Adjustment {
  id: number;
  batchId: number;
  batchNumber: string;
  variantId: number;
  sku: string;
  productName: string;
  variantName: string;
  direction: AdjustmentDirection;
  quantity: number;
  reason: AdjustmentReason;
  comment: string;
  status: AdjustmentStatus;
  requiresApproval: boolean;
  requestedBy: string | null;
  createdAt: string | null;
  expiresAt: string | null;
  decidedBy: string | null;
  decidedAt: string | null;
  decisionComment: string | null;
  appliedAt: string | null;
  version: number;
}

export interface AdjustmentInput {
  batchId: number;
  direction: AdjustmentDirection;
  quantity: number;
  reason: AdjustmentReason;
  comment: string;
}

export interface WriteOff {
  id: number;
  batchId: number;
  batchNumber: string;
  variantId: number;
  sku: string;
  productName: string;
  variantName: string;
  quantity: number;
  createdAt: string;
}

export interface LowStockAlert {
  variantId: number;
  sku: string;
  productName: string;
  variantName: string;
  sellableQuantity: number;
  threshold: number;
}

export interface Alerts {
  nearExpiry: Batch[];
  expired: Batch[];
  lowStock: LowStockAlert[];
  blocked: Batch[];
  pendingAdjustments: Adjustment[];
  nearExpiryHours: number;
}

export interface AlertSummary {
  nearExpiry: number;
  expired: number;
  lowStock: number;
  blocked: number;
  pendingAdjustments: number;
  total: number;
}

/** Reasons and the directions they allow (OQ-61). */
export const REASONS: Record<
  AdjustmentReason,
  { label: string; directions: AdjustmentDirection[] }
> = {
  COUNT_CORRECTION: { label: 'Count correction', directions: ['INCREASE', 'DECREASE'] },
  FOUND_STOCK: { label: 'Found stock', directions: ['INCREASE'] },
  RECEIPT_CORRECTION: { label: 'Receipt correction', directions: ['INCREASE', 'DECREASE'] },
  QUALITY_HOLD: { label: 'Quality hold', directions: ['DECREASE'] },
  OTHER: { label: 'Other (explain in the comment)', directions: ['INCREASE', 'DECREASE'] },
};

export const ADJUSTMENT_STATUS_LABELS: Record<AdjustmentStatus, string> = {
  APPLIED: 'Applied',
  PENDING: 'Waiting for approval',
  REJECTED: 'Rejected',
  CANCELLED: 'Cancelled',
  EXPIRED: 'Expired (not decided in 48 h)',
};
