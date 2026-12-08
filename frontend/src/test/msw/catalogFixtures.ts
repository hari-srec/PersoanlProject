import type { StaffProfile } from '../../shared/auth';
import type {
  AmountPeriod,
  BranchCatalogItem,
  Category,
  Product,
} from '../../features/catalog/types';
import { orgAdmin, branchManager, branchStaff } from './adminFixtures';

const CATALOG_ADMIN = [
  'CATALOG_VIEW',
  'CATALOG_MANAGE',
  'CATALOG_TAX_MANAGE',
  'CATALOG_PRICE_MANAGE',
  'CATALOG_COST_VIEW',
  'CATALOG_COST_MANAGE',
  'CATALOG_AVAILABILITY_VIEW',
  'CATALOG_AVAILABILITY_MANAGE',
];

export function catalogAdmin(): StaffProfile {
  const base = orgAdmin();
  return { ...base, permissions: [...base.permissions, ...CATALOG_ADMIN] };
}

/** ORG_ADMIN-like profile without the cost permissions (to prove costs stay hidden). */
export function catalogEditorWithoutCosts(): StaffProfile {
  const base = orgAdmin();
  return {
    ...base,
    permissions: [
      ...base.permissions,
      ...CATALOG_ADMIN.filter((p) => !p.startsWith('CATALOG_COST')),
    ],
  };
}

export function catalogManager(): StaffProfile {
  const base = branchManager();
  return {
    ...base,
    permissions: [
      ...base.permissions,
      'CATALOG_VIEW',
      'CATALOG_AVAILABILITY_VIEW',
      'CATALOG_AVAILABILITY_MANAGE',
    ],
  };
}

export function catalogStaff(): StaffProfile {
  const base = branchStaff();
  return {
    ...base,
    permissions: [...base.permissions, 'CATALOG_VIEW', 'CATALOG_AVAILABILITY_VIEW'],
  };
}

export function category(id: number, name: string, displayOrder: number): Category {
  return { id, name, description: null, displayOrder, active: true, productCount: 0, version: 0 };
}

export function price(
  id: number,
  amount: string,
  status: AmountPeriod['status'],
  from: string,
  to: string | null = null,
): AmountPeriod {
  return { id, amount, effectiveFrom: from, effectiveTo: to, status };
}

export function product(): Product {
  return {
    id: 10,
    name: 'Black Forest Cake',
    description: null,
    category: { id: 1, name: 'Cakes' },
    hsnCode: { id: 5, name: '9901' },
    foodType: 'EGG',
    storageType: 'CHILLED',
    defaultShelfLifeHours: 48,
    allergens: ['GLUTEN', 'MILK', 'EGG'],
    active: true,
    variants: [
      {
        id: 100,
        productId: 10,
        sku: 'CAKE-BF-500',
        name: '500 g',
        displayOrder: 0,
        active: true,
        currentPrice: price(1, '450.00', 'CURRENT', '2026-12-01T00:00:00Z'),
        nextPrice: null,
        version: 0,
      },
    ],
    images: [],
    version: 0,
  };
}

export function catalogItem(overrides: Partial<BranchCatalogItem> = {}): BranchCatalogItem {
  return {
    variantId: 100,
    sku: 'CAKE-BF-500',
    productId: 10,
    productName: 'Black Forest Cake',
    variantName: '500 g',
    categoryId: 1,
    categoryName: 'Cakes',
    foodType: 'EGG',
    defaultShelfLifeHours: 48,
    currentPrice: '450.00',
    sellable: true,
    availablePos: false,
    availableOnline: false,
    lowStockThreshold: 0,
    version: null,
    ...overrides,
  };
}
