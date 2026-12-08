import { httpClient } from '../../../shared/lib/httpClient';
import type { Page } from '../../admin/types';
import type {
  AmountPeriod,
  BranchCatalogItem,
  Category,
  FoodType,
  HsnCode,
  Product,
  ProductImage,
  ProductSummary,
  StorageType,
  Variant,
} from '../types';

export interface ProductInput {
  name: string;
  description: string | null;
  categoryId: number;
  hsnCodeId: number;
  foodType: FoodType;
  storageType: StorageType;
  defaultShelfLifeHours: number;
  allergens: string[];
}

/** Catalog endpoints (catalog-api.md). Costs only through costs/scheduleCost/cancelCost. */
export const catalogApi = {
  async categories(): Promise<Category[]> {
    return (await httpClient.get<Category[]>('/categories')).data;
  },
  async createCategory(name: string): Promise<Category> {
    return (await httpClient.post<Category>('/categories', { name })).data;
  },
  async updateCategory(
    id: number,
    name: string,
    description: string | null,
    version: number,
  ): Promise<Category> {
    return (await httpClient.put<Category>(`/categories/${id}`, { name, description, version }))
      .data;
  },
  async reorderCategories(categoryIds: number[]): Promise<Category[]> {
    return (await httpClient.put<Category[]>('/categories/order', { categoryIds })).data;
  },
  async setCategoryActive(id: number, active: boolean, version: number): Promise<Category> {
    return (
      await httpClient.post<Category>(`/categories/${id}/${active ? 'reactivate' : 'deactivate'}`, {
        version,
      })
    ).data;
  },

  async hsnCodes(): Promise<HsnCode[]> {
    return (await httpClient.get<HsnCode[]>('/hsn-codes')).data;
  },
  async createHsnCode(
    code: string,
    description: string,
    rate: string,
    effectiveFrom: string,
  ): Promise<HsnCode> {
    return (
      await httpClient.post<HsnCode>('/hsn-codes', { code, description, rate, effectiveFrom })
    ).data;
  },
  async scheduleRate(hsnCodeId: number, rate: string, effectiveFrom: string): Promise<HsnCode> {
    return (
      await httpClient.post<HsnCode>(`/hsn-codes/${hsnCodeId}/gst-rates`, { rate, effectiveFrom })
    ).data;
  },
  async cancelRate(hsnCodeId: number, rateId: number): Promise<void> {
    await httpClient.delete(`/hsn-codes/${hsnCodeId}/gst-rates/${rateId}`);
  },

  async products(q: string): Promise<Page<ProductSummary>> {
    return (
      await httpClient.get<Page<ProductSummary>>('/products', {
        params: q ? { q, size: 100 } : { size: 100 },
      })
    ).data;
  },
  async product(id: number): Promise<Product> {
    return (await httpClient.get<Product>(`/products/${id}`)).data;
  },
  async createProduct(
    input: ProductInput,
    variants: { sku: string; name: string }[],
  ): Promise<Product> {
    return (await httpClient.post<Product>('/products', { ...input, variants })).data;
  },
  async updateProduct(id: number, input: ProductInput, version: number): Promise<Product> {
    return (await httpClient.put<Product>(`/products/${id}`, { ...input, version })).data;
  },
  async setProductActive(id: number, active: boolean, version: number): Promise<Product> {
    return (
      await httpClient.post<Product>(`/products/${id}/${active ? 'reactivate' : 'deactivate'}`, {
        version,
      })
    ).data;
  },
  async addVariant(productId: number, sku: string, name: string): Promise<Variant> {
    return (await httpClient.post<Variant>(`/products/${productId}/variants`, { sku, name })).data;
  },
  async setVariantActive(id: number, active: boolean, version: number): Promise<Variant> {
    return (
      await httpClient.post<Variant>(`/variants/${id}/${active ? 'reactivate' : 'deactivate'}`, {
        version,
      })
    ).data;
  },

  async prices(variantId: number): Promise<AmountPeriod[]> {
    return (await httpClient.get<AmountPeriod[]>(`/variants/${variantId}/prices`)).data;
  },
  async schedulePrice(
    variantId: number,
    amount: string,
    effectiveFrom: string | null,
  ): Promise<AmountPeriod> {
    return (
      await httpClient.post<AmountPeriod>(`/variants/${variantId}/prices`, {
        amount,
        effectiveFrom,
      })
    ).data;
  },
  async cancelPrice(variantId: number, priceId: number): Promise<void> {
    await httpClient.delete(`/variants/${variantId}/prices/${priceId}`);
  },
  async costs(variantId: number): Promise<AmountPeriod[]> {
    return (await httpClient.get<AmountPeriod[]>(`/variants/${variantId}/costs`)).data;
  },
  async scheduleCost(
    variantId: number,
    amount: string,
    effectiveFrom: string | null,
  ): Promise<AmountPeriod> {
    return (
      await httpClient.post<AmountPeriod>(`/variants/${variantId}/costs`, { amount, effectiveFrom })
    ).data;
  },
  async cancelCost(variantId: number, costId: number): Promise<void> {
    await httpClient.delete(`/variants/${variantId}/costs/${costId}`);
  },

  async uploadImage(productId: number, file: File): Promise<ProductImage> {
    const form = new FormData();
    form.append('file', file);
    return (await httpClient.post<ProductImage>(`/products/${productId}/images`, form)).data;
  },
  async removeImage(productId: number, imageId: number): Promise<void> {
    await httpClient.delete(`/products/${productId}/images/${imageId}`);
  },

  async branchCatalog(branchId: number): Promise<BranchCatalogItem[]> {
    return (await httpClient.get<BranchCatalogItem[]>(`/branches/${branchId}/catalog`)).data;
  },
  async setAvailability(
    branchId: number,
    variantId: number,
    value: {
      availablePos: boolean;
      availableOnline: boolean;
      lowStockThreshold: number;
      version: number | null;
    },
  ): Promise<BranchCatalogItem> {
    return (
      await httpClient.put<BranchCatalogItem>(
        `/branches/${branchId}/catalog/variants/${variantId}`,
        value,
      )
    ).data;
  },
};
