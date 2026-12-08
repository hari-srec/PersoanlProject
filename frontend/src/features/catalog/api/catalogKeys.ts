/** TanStack Query keys of the catalog. */
export const catalogKeys = {
  all: ['catalog'] as const,
  categories: () => [...catalogKeys.all, 'categories'] as const,
  hsnCodes: () => [...catalogKeys.all, 'hsn-codes'] as const,
  products: (q: string) => [...catalogKeys.all, 'products', q] as const,
  product: (id: number) => [...catalogKeys.all, 'product', id] as const,
  prices: (variantId: number) => [...catalogKeys.all, 'prices', variantId] as const,
  costs: (variantId: number) => [...catalogKeys.all, 'costs', variantId] as const,
  branchCatalog: (branchId: number) => [...catalogKeys.all, 'branch', branchId] as const,
};
