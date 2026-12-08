/** Shapes of the catalog API (documentation/04-api-documentation/catalog-api.md). Costs only in CostPeriod. */

export type PeriodStatus = 'PAST' | 'CURRENT' | 'SCHEDULED';
export type FoodType = 'VEG' | 'EGG' | 'NON_VEG';
export type StorageType = 'AMBIENT' | 'CHILLED' | 'FROZEN';
export const ALLERGENS = [
  'GLUTEN',
  'CRUSTACEANS',
  'MILK',
  'EGG',
  'FISH',
  'PEANUTS',
  'TREE_NUTS',
  'SOY',
  'SULPHITES',
  'SESAME',
] as const;
export type Allergen = (typeof ALLERGENS)[number];

export interface Ref {
  id: number;
  name: string;
}

export interface Category {
  id: number;
  name: string;
  description: string | null;
  displayOrder: number;
  active: boolean;
  productCount: number;
  version: number;
}

export interface GstRate {
  id: number;
  rate: string;
  /** IST date, YYYY-MM-DD. */
  effectiveFrom: string;
  effectiveTo: string | null;
  status: PeriodStatus;
}

export interface HsnCode {
  id: number;
  code: string;
  description: string;
  currentRate: GstRate | null;
  rates: GstRate[];
  version: number;
}

/** A price or cost period: UTC instants. */
export interface AmountPeriod {
  id: number;
  amount: string;
  effectiveFrom: string;
  effectiveTo: string | null;
  status: PeriodStatus;
}

export interface Variant {
  id: number;
  productId: number;
  sku: string;
  name: string;
  displayOrder: number;
  active: boolean;
  currentPrice: AmountPeriod | null;
  nextPrice: AmountPeriod | null;
  version: number;
}

export interface ProductImage {
  id: number;
  url: string;
  contentType: string;
  width: number;
  height: number;
  displayOrder: number;
}

export interface Product {
  id: number;
  name: string;
  description: string | null;
  category: Ref;
  hsnCode: Ref;
  foodType: FoodType;
  storageType: StorageType;
  defaultShelfLifeHours: number;
  allergens: Allergen[];
  active: boolean;
  variants: Variant[];
  images: ProductImage[];
  version: number;
}

export interface ProductSummary {
  id: number;
  name: string;
  category: Ref;
  foodType: FoodType;
  active: boolean;
  variantCount: number;
  mainImageUrl: string | null;
}

export interface BranchCatalogItem {
  variantId: number;
  sku: string;
  productId: number;
  productName: string;
  variantName: string;
  categoryId: number;
  categoryName: string;
  foodType: FoodType;
  defaultShelfLifeHours: number;
  currentPrice: string | null;
  sellable: boolean;
  availablePos: boolean;
  availableOnline: boolean;
  lowStockThreshold: number;
  version: number | null;
}

export const FOOD_TYPE_LABELS: Record<FoodType, string> = {
  VEG: 'Veg',
  EGG: 'Contains egg',
  NON_VEG: 'Non-veg',
};
