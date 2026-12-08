import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { RequirePermission } from '../../auth';
import { toApiError, type ApiError } from '../../../shared/lib/apiError';
import { ErrorNotice, PageTitle, buttonClass } from '../../admin/components/ui';
import type { Page } from '../../admin/types';
import { catalogApi, type ProductInput } from '../api/catalogApi';
import { catalogKeys } from '../api/catalogKeys';
import { ProductFields } from '../components/ProductFields';
import { CATALOG } from '../permissions';
import type { Category, HsnCode, ProductSummary } from '../types';
import { FOOD_TYPE_LABELS } from '../types';

const EMPTY: ProductInput = {
  name: '',
  description: null,
  categoryId: 0,
  hsnCodeId: 0,
  foodType: 'VEG',
  storageType: 'AMBIENT',
  defaultShelfLifeHours: 24,
  allergens: [],
};

/** Product list with search, and a form for a new product with its first variant (catalog-api.md §5). */
export function ProductsPage() {
  const navigate = useNavigate();
  const [q, setQ] = useState('');
  const [creating, setCreating] = useState(false);
  const [input, setInput] = useState<ProductInput>(EMPTY);
  const [sku, setSku] = useState('');
  const [variantName, setVariantName] = useState('');
  const [error, setError] = useState<ApiError | null>(null);
  const products = useQuery<Page<ProductSummary>, ApiError>({
    queryKey: catalogKeys.products(q),
    queryFn: () => catalogApi.products(q),
  });
  const categories = useQuery<Category[], ApiError>({
    queryKey: catalogKeys.categories(),
    queryFn: catalogApi.categories,
    enabled: creating,
  });
  const hsnCodes = useQuery<HsnCode[], ApiError>({
    queryKey: catalogKeys.hsnCodes(),
    queryFn: catalogApi.hsnCodes,
    enabled: creating,
  });

  const create = async () => {
    setError(null);
    try {
      const product = await catalogApi.createProduct(input, [{ sku, name: variantName }]);
      await navigate(`/admin/catalog/products/${product.id}`);
    } catch (e) {
      setError(toApiError(e));
    }
  };

  return (
    <section className="space-y-4">
      <PageTitle
        actions={
          <RequirePermission permission={CATALOG.manage}>
            <button type="button" className={buttonClass} onClick={() => setCreating(!creating)}>
              {creating ? 'Close' : 'New product'}
            </button>
          </RequirePermission>
        }
      >
        Products
      </PageTitle>
      {creating && (
        <div className="border-cream-200 space-y-3 rounded-md border p-4">
          <ProductFields
            value={input}
            onChange={setInput}
            categories={categories.data ?? []}
            hsnCodes={hsnCodes.data ?? []}
            readOnly={false}
          />
          <div className="flex flex-wrap gap-2">
            <input
              aria-label="First variant SKU"
              placeholder="SKU, e.g. CAKE-BF-500"
              className="border-crust-400 rounded-md border px-2 py-1"
              value={sku}
              onChange={(e) => setSku(e.target.value.toUpperCase())}
            />
            <input
              aria-label="First variant name"
              placeholder="Size, e.g. 500 g"
              className="border-crust-400 rounded-md border px-2 py-1"
              value={variantName}
              onChange={(e) => setVariantName(e.target.value)}
            />
            <button type="button" className={buttonClass} onClick={() => void create()}>
              Create product
            </button>
          </div>
          <ErrorNotice error={error} />
        </div>
      )}
      <input
        type="search"
        aria-label="Search products"
        placeholder="Search by name"
        className="border-crust-400 w-full rounded-md border px-3 py-2"
        value={q}
        onChange={(e) => setQ(e.target.value)}
      />
      <ErrorNotice error={products.error} />
      <ul className="divide-cream-200 divide-y">
        {(products.data?.content ?? []).map((p) => (
          <li key={p.id} className="flex items-center gap-3 py-2">
            {p.mainImageUrl ? (
              <img src={p.mainImageUrl} alt="" className="h-10 w-10 rounded object-cover" />
            ) : (
              <span className="h-10 w-10" />
            )}
            <Link
              to={`/admin/catalog/products/${p.id}`}
              className="text-crust-600 font-medium hover:underline"
            >
              {p.name}
            </Link>
            <span className="text-cocoa-700 text-xs">
              {p.category.name} · {FOOD_TYPE_LABELS[p.foodType]} · {p.variantCount} size(s)
            </span>
            {!p.active && <span className="bg-cream-200 rounded px-2 text-xs">Inactive</span>}
          </li>
        ))}
      </ul>
    </section>
  );
}
