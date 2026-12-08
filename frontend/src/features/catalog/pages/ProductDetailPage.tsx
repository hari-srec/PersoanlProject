import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { useParams } from 'react-router';
import { useAuthState } from '../../auth';
import { toApiError, type ApiError } from '../../../shared/lib/apiError';
import {
  ErrorNotice,
  PageTitle,
  buttonClass,
  secondaryButtonClass,
} from '../../admin/components/ui';
import { catalogApi, type ProductInput } from '../api/catalogApi';
import { catalogKeys } from '../api/catalogKeys';
import { AmountTimeline } from '../components/AmountTimeline';
import { ProductFields } from '../components/ProductFields';
import { CATALOG } from '../permissions';
import { formatRupees } from '../time';
import type { AmountPeriod, Category, HsnCode, Product, Variant } from '../types';

/**
 * One product: details, variants with price history (and standard costs only with the cost permission, ADR-057),
 * and images. Inner state starts from the loaded product (remounted per product ID).
 */
export function ProductDetailPage() {
  const id = Number(useParams().productId);
  const query = useQuery<Product, ApiError>({
    queryKey: catalogKeys.product(id),
    queryFn: () => catalogApi.product(id),
  });
  if (query.error) {
    return <ErrorNotice error={query.error} />;
  }
  if (!query.data) {
    return <p>Loading…</p>;
  }
  return <ProductDetail key={id} product={query.data} />;
}

function toInput(p: Product): ProductInput {
  return {
    name: p.name,
    description: p.description,
    categoryId: p.category.id,
    hsnCodeId: p.hsnCode.id,
    foodType: p.foodType,
    storageType: p.storageType,
    defaultShelfLifeHours: p.defaultShelfLifeHours,
    allergens: [...p.allergens],
  };
}

function ProductDetail({ product }: { product: Product }) {
  const { session } = useAuthState();
  const permissions = session?.user.permissions ?? [];
  const canManage = permissions.includes(CATALOG.manage);
  const queryClient = useQueryClient();
  const [input, setInput] = useState<ProductInput>(toInput(product));
  const [sku, setSku] = useState('');
  const [variantName, setVariantName] = useState('');
  const [error, setError] = useState<ApiError | null>(null);
  const categories = useQuery<Category[], ApiError>({
    queryKey: catalogKeys.categories(),
    queryFn: catalogApi.categories,
  });
  const hsnCodes = useQuery<HsnCode[], ApiError>({
    queryKey: catalogKeys.hsnCodes(),
    queryFn: catalogApi.hsnCodes,
  });

  const run = async (action: () => Promise<unknown>) => {
    setError(null);
    try {
      await action();
      await queryClient.invalidateQueries({ queryKey: catalogKeys.product(product.id) });
    } catch (e) {
      setError(toApiError(e));
    }
  };

  return (
    <section className="space-y-6">
      <PageTitle
        actions={
          canManage && (
            <button
              type="button"
              className={secondaryButtonClass}
              onClick={() =>
                void run(() =>
                  catalogApi.setProductActive(product.id, !product.active, product.version),
                )
              }
            >
              {product.active ? 'Deactivate' : 'Reactivate'}
            </button>
          )
        }
      >
        {product.name}
      </PageTitle>
      <ProductFields
        value={input}
        onChange={setInput}
        categories={categories.data ?? []}
        hsnCodes={hsnCodes.data ?? []}
        readOnly={!canManage}
      />
      {canManage && (
        <button
          type="button"
          className={buttonClass}
          onClick={() =>
            void run(() => catalogApi.updateProduct(product.id, input, product.version))
          }
        >
          Save details
        </button>
      )}
      <ErrorNotice
        error={error}
        onReload={() =>
          void queryClient
            .invalidateQueries({ queryKey: catalogKeys.product(product.id) })
            .then(() => setError(null))
        }
      />

      <h2 className="text-cocoa-900 text-lg font-semibold">Sizes and prices</h2>
      {product.variants.map((v) => (
        <VariantSection
          key={v.id}
          variant={v}
          permissions={permissions}
          onChanged={() =>
            queryClient.invalidateQueries({ queryKey: catalogKeys.product(product.id) })
          }
        />
      ))}
      {canManage && (
        <div className="flex flex-wrap gap-2">
          <input
            aria-label="New variant SKU"
            placeholder="SKU"
            className="border-crust-400 rounded-md border px-2 py-1"
            value={sku}
            onChange={(e) => setSku(e.target.value.toUpperCase())}
          />
          <input
            aria-label="New variant name"
            placeholder="Size"
            className="border-crust-400 rounded-md border px-2 py-1"
            value={variantName}
            onChange={(e) => setVariantName(e.target.value)}
          />
          <button
            type="button"
            className={secondaryButtonClass}
            onClick={() => void run(() => catalogApi.addVariant(product.id, sku, variantName))}
          >
            Add size
          </button>
        </div>
      )}

      <h2 className="text-cocoa-900 text-lg font-semibold">Images</h2>
      <div className="flex flex-wrap gap-3">
        {product.images.map((img) => (
          <figure key={img.id} className="text-center">
            <img src={img.url} alt={product.name} className="h-24 w-24 rounded object-cover" />
            {canManage && (
              <button
                type="button"
                className={`${secondaryButtonClass} mt-1`}
                onClick={() => void run(() => catalogApi.removeImage(product.id, img.id))}
              >
                Remove
              </button>
            )}
          </figure>
        ))}
      </div>
      {canManage && (
        <label className="text-sm">
          Add image (JPEG or PNG, up to 2 MB)
          <input
            type="file"
            accept="image/jpeg,image/png"
            className="ml-2"
            onChange={(e) => {
              const file = e.target.files?.[0];
              if (file) {
                void run(() => catalogApi.uploadImage(product.id, file));
              }
            }}
          />
        </label>
      )}
    </section>
  );
}

function VariantSection({
  variant,
  permissions,
  onChanged,
}: {
  variant: Variant;
  permissions: string[];
  onChanged: () => Promise<unknown>;
}) {
  const queryClient = useQueryClient();
  const canSeeCosts = permissions.includes(CATALOG.costView);
  const prices = useQuery<AmountPeriod[], ApiError>({
    queryKey: catalogKeys.prices(variant.id),
    queryFn: () => catalogApi.prices(variant.id),
  });
  const costs = useQuery<AmountPeriod[], ApiError>({
    queryKey: catalogKeys.costs(variant.id),
    queryFn: () => catalogApi.costs(variant.id),
    enabled: canSeeCosts,
  });
  const refresh = async () => {
    await queryClient.invalidateQueries({ queryKey: catalogKeys.prices(variant.id) });
    await queryClient.invalidateQueries({ queryKey: catalogKeys.costs(variant.id) });
    await onChanged();
  };
  return (
    <div className="border-cream-200 space-y-3 rounded-md border p-3">
      <h3 className="font-semibold">
        {variant.name} <span className="text-cocoa-700 font-mono text-xs">{variant.sku}</span>{' '}
        <span className="text-sm font-normal">
          now {formatRupees(variant.currentPrice?.amount ?? null)}
        </span>
        {!variant.active && (
          <span className="bg-cream-200 ml-2 rounded px-2 text-xs">Inactive</span>
        )}
      </h3>
      <AmountTimeline
        label="Price"
        periods={prices.data ?? []}
        canChange={permissions.includes(CATALOG.priceManage)}
        onSchedule={async (amount, from) => {
          await catalogApi.schedulePrice(variant.id, amount, from);
          await refresh();
        }}
        onCancel={async (id) => {
          await catalogApi.cancelPrice(variant.id, id);
          await refresh();
        }}
      />
      {canSeeCosts && (
        <AmountTimeline
          label="Standard cost"
          periods={costs.data ?? []}
          canChange={permissions.includes(CATALOG.costManage)}
          onSchedule={async (amount, from) => {
            await catalogApi.scheduleCost(variant.id, amount, from);
            await refresh();
          }}
          onCancel={async (id) => {
            await catalogApi.cancelCost(variant.id, id);
            await refresh();
          }}
        />
      )}
    </div>
  );
}
