/** Inventory permission codes (permission-matrix.md §7). Cosmetic in the UI only; the server decides. */
export const INVENTORY = {
  batchView: 'INVENTORY_BATCH_VIEW',
  stockReceive: 'INVENTORY_STOCK_RECEIVE',
  adjustmentRecord: 'INVENTORY_ADJUSTMENT_RECORD',
  adjustmentApprove: 'INVENTORY_ADJUSTMENT_APPROVE',
  expiryWriteOff: 'INVENTORY_EXPIRY_WRITE_OFF',
  batchBlock: 'INVENTORY_BATCH_BLOCK',
} as const;
