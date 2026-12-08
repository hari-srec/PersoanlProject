import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { useAuthState } from '../../auth';
import { toApiError, type ApiError } from '../../../shared/lib/apiError';
import { useCurrentBranch } from '../../branches';
import { ErrorNotice, PageTitle } from '../../admin/components/ui';
import { catalogApi } from '../api/catalogApi';
import { catalogKeys } from '../api/catalogKeys';
import { CATALOG } from '../permissions';
import { FOOD_TYPE_LABELS, type BranchCatalogItem } from '../types';
import { formatRupees } from '../time';

/**
 * The current branch's catalog (catalog-api.md §7): which variants are sold at the counter and online, and the
 * low-stock threshold. Uses the header branch switcher; editable with the availability permission.
 */
export function BranchCatalogPage() {
  const { session } = useAuthState();
  const canEdit = session?.user.permissions.includes(CATALOG.availabilityManage) ?? false;
  const { branch } = useCurrentBranch();
  const queryClient = useQueryClient();
  const [error, setError] = useState<ApiError | null>(null);
  const query = useQuery<BranchCatalogItem[], ApiError>({
    queryKey: catalogKeys.branchCatalog(branch?.id ?? 0),
    queryFn: () => catalogApi.branchCatalog(branch?.id ?? 0),
    enabled: branch !== null,
  });

  if (!branch) {
    return <p role="status">Choose a branch in the header to see its catalog.</p>;
  }

  const save = async (
    item: BranchCatalogItem,
    change: Partial<
      Pick<BranchCatalogItem, 'availablePos' | 'availableOnline' | 'lowStockThreshold'>
    >,
  ) => {
    setError(null);
    try {
      await catalogApi.setAvailability(branch.id, item.variantId, {
        availablePos: change.availablePos ?? item.availablePos,
        availableOnline: change.availableOnline ?? item.availableOnline,
        lowStockThreshold: change.lowStockThreshold ?? item.lowStockThreshold,
        version: item.version,
      });
    } catch (e) {
      setError(toApiError(e));
    }
    await queryClient.invalidateQueries({ queryKey: catalogKeys.branchCatalog(branch.id) });
  };

  return (
    <section className="space-y-4">
      <PageTitle>Catalog at {branch.name}</PageTitle>
      <ErrorNotice error={error ?? query.error} />
      <table className="w-full text-sm">
        <thead>
          <tr className="text-cocoa-700 text-left">
            <th className="py-1">Product</th>
            <th>Price</th>
            <th>Counter</th>
            <th>Online</th>
            <th>Low stock at</th>
          </tr>
        </thead>
        <tbody>
          {(query.data ?? []).map((item) => (
            <tr key={item.variantId} className="border-cream-200 border-t">
              <td className="py-1">
                {item.productName} – {item.variantName}
                <div className="text-cocoa-700 text-xs">
                  {item.categoryName} · {FOOD_TYPE_LABELS[item.foodType]}
                  {!item.sellable && ' · needs price and GST rate'}
                </div>
              </td>
              <td>{formatRupees(item.currentPrice)}</td>
              <td>
                <input
                  type="checkbox"
                  aria-label={`${item.sku} at the counter`}
                  checked={item.availablePos}
                  disabled={!canEdit}
                  onChange={(e) => void save(item, { availablePos: e.target.checked })}
                />
              </td>
              <td>
                <input
                  type="checkbox"
                  aria-label={`${item.sku} online`}
                  checked={item.availableOnline}
                  disabled={!canEdit}
                  onChange={(e) => void save(item, { availableOnline: e.target.checked })}
                />
              </td>
              <td>
                <input
                  type="number"
                  min={0}
                  aria-label={`${item.sku} low-stock threshold`}
                  className="border-crust-400 w-20 rounded-md border px-2 py-1"
                  defaultValue={item.lowStockThreshold}
                  readOnly={!canEdit}
                  onBlur={(e) => {
                    const value = Number(e.target.value);
                    if (canEdit && value !== item.lowStockThreshold) {
                      void save(item, { lowStockThreshold: value });
                    }
                  }}
                />
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </section>
  );
}
