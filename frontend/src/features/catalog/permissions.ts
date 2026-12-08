/** Catalog permission codes (permission-matrix.md §6). Cosmetic in the UI only. */
export const CATALOG = {
  view: 'CATALOG_VIEW',
  manage: 'CATALOG_MANAGE',
  taxManage: 'CATALOG_TAX_MANAGE',
  priceManage: 'CATALOG_PRICE_MANAGE',
  costView: 'CATALOG_COST_VIEW',
  costManage: 'CATALOG_COST_MANAGE',
  availabilityView: 'CATALOG_AVAILABILITY_VIEW',
  availabilityManage: 'CATALOG_AVAILABILITY_MANAGE',
} as const;
