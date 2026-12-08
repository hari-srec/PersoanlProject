import type { StaffProfile } from '../../shared/auth';
import type {
  Adjustment,
  Alerts,
  Batch,
  Movement,
  StockSummary,
} from '../../features/inventory/types';
import { branchManager, branchStaff } from './adminFixtures';

/** Branch staff with the catalog read and both inventory permissions (permission-matrix.md §7). */
export function inventoryStaff(extra: string[] = ['INVENTORY_STOCK_RECEIVE']): StaffProfile {
  const base = branchStaff();
  return {
    ...base,
    permissions: [
      ...base.permissions,
      'CATALOG_VIEW',
      'CATALOG_AVAILABILITY_VIEW',
      'INVENTORY_BATCH_VIEW',
      ...extra,
    ],
  };
}

const hours = (h: number) => new Date(Date.now() + h * 3_600_000).toISOString();

export function batch(overrides: Partial<Batch> = {}): Batch {
  return {
    id: 901,
    batchNumber: 'TNG-261208-0001',
    variantId: 100,
    sku: 'CAKE-BF-500',
    productName: 'Black Forest Cake',
    variantName: '500 g',
    source: 'RECEIPT',
    supplierLot: null,
    manufacturedAt: hours(-2),
    expiresAt: hours(46),
    quantities: {
      received: 10,
      available: 8,
      reserved: 1,
      sold: 1,
      wasted: 0,
      adjusted: 0,
      transferredOut: 0,
    },
    status: 'ACTIVE',
    expired: false,
    sellableOnline: true,
    version: 1,
    createdAt: hours(-2),
    ...overrides,
  };
}

export function stockSummary(overrides: Partial<StockSummary> = {}): StockSummary {
  return {
    variantId: 100,
    sku: 'CAKE-BF-500',
    productName: 'Black Forest Cake',
    variantName: '500 g',
    sellableQuantity: 12,
    onlineSellableQuantity: 8,
    reservedQuantity: 1,
    expiredQuantity: 3,
    activeBatchCount: 2,
    nextExpiresAt: hours(1),
    ...overrides,
  };
}

export function movement(overrides: Partial<Movement> = {}): Movement {
  return {
    id: 5531,
    createdAt: hours(-1),
    type: 'RECEIPT_IN',
    batchId: 901,
    batchNumber: 'TNG-261208-0001',
    variantId: 100,
    sku: 'CAKE-BF-500',
    productName: 'Black Forest Cake',
    variantName: '500 g',
    quantity: 10,
    availableDelta: 10,
    reservedDelta: 0,
    availableAfter: 10,
    reservedAfter: 0,
    referenceType: 'STOCK_RECEIPT',
    referenceId: 'TNG-261208-0001',
    actor: 'STAFF:4',
    actorRole: 'BRANCH_STAFF',
    ...overrides,
  };
}

export { hours };

/** Branch manager with all inventory permissions (approve, block). */
export function inventoryManager(): StaffProfile {
  const base = branchManager();
  return {
    ...base,
    permissions: [
      ...base.permissions,
      'CATALOG_VIEW',
      'CATALOG_AVAILABILITY_VIEW',
      'INVENTORY_BATCH_VIEW',
      'INVENTORY_STOCK_RECEIVE',
      'INVENTORY_ADJUSTMENT_RECORD',
      'INVENTORY_ADJUSTMENT_APPROVE',
      'INVENTORY_EXPIRY_WRITE_OFF',
      'INVENTORY_BATCH_BLOCK',
    ],
  };
}

export function adjustment(overrides: Partial<Adjustment> = {}): Adjustment {
  return {
    id: 77,
    batchId: 901,
    batchNumber: 'TNG-261208-0001',
    variantId: 100,
    sku: 'CAKE-BF-500',
    productName: 'Black Forest Cake',
    variantName: '500 g',
    direction: 'DECREASE',
    quantity: 8,
    reason: 'COUNT_CORRECTION',
    comment: 'shelf count 12',
    status: 'PENDING',
    requiresApproval: true,
    requestedBy: 'STAFF:4',
    createdAt: hours(-1),
    expiresAt: hours(47),
    decidedBy: null,
    decidedAt: null,
    decisionComment: null,
    appliedAt: null,
    version: 0,
    ...overrides,
  };
}

export function alerts(overrides: Partial<Alerts> = {}): Alerts {
  return {
    nearExpiry: [batch({ id: 2, batchNumber: 'TNG-261208-0002', expiresAt: hours(2) })],
    expired: [
      batch({ id: 1, batchNumber: 'TNG-261207-0004', expired: true, expiresAt: hours(-2) }),
    ],
    lowStock: [
      {
        variantId: 101,
        sku: 'BUN-1',
        productName: 'Milk Bun',
        variantName: 'Single',
        sellableQuantity: 2,
        threshold: 10,
      },
    ],
    blocked: [],
    pendingAdjustments: [adjustment()],
    nearExpiryHours: 4,
    ...overrides,
  };
}
