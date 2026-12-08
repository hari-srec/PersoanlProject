import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router';
import { useAuthState } from '../../auth';
import { useCurrentBranch } from '../../branches';
import {
  ErrorNotice,
  PageTitle,
  buttonClass,
  secondaryButtonClass,
} from '../../admin/components/ui';
import type { ApiError } from '../../../shared/lib/apiError';
import { inventoryApi } from '../api/inventoryApi';
import { inventoryKeys } from '../api/inventoryKeys';
import { ExpiryBadge } from '../components/ExpiryBadge';
import { INVENTORY } from '../permissions';
import { formatIst } from '../time';
import type { Batch, StockSummary } from '../types';

/** Stock of the current branch per variant and the batches expiring within a day (inventory-api.md §4). */
export function StockOverviewPage() {
  const { session } = useAuthState();
  const canReceive = session?.user.permissions.includes(INVENTORY.stockReceive) ?? false;
  const canAdjust = session?.user.permissions.includes(INVENTORY.adjustmentRecord) ?? false;
  const { branch } = useCurrentBranch();
  const branchId = branch?.id ?? 0;
  const stock = useQuery<StockSummary[], ApiError>({
    queryKey: inventoryKeys.stock(branchId),
    queryFn: () => inventoryApi.stock(branchId),
    enabled: branch !== null,
  });
  const expiring = useQuery<Batch[], ApiError>({
    queryKey: inventoryKeys.expiring(branchId, 24),
    queryFn: () => inventoryApi.expiring(branchId, 24),
    enabled: branch !== null,
  });

  if (!branch) {
    return <p role="status">Choose a branch in the header to see its stock.</p>;
  }

  return (
    <section className="space-y-6">
      <PageTitle
        actions={
          <>
            <Link to="/branch/stock/alerts" className={secondaryButtonClass}>
              Alerts
            </Link>
            {canAdjust && (
              <Link to="/branch/stock/adjustments" className={secondaryButtonClass}>
                Adjustments
              </Link>
            )}
            <Link to="/branch/stock/movements" className={secondaryButtonClass}>
              Movement history
            </Link>
            {canReceive && (
              <Link to="/branch/stock/receive" className={buttonClass}>
                Receive stock
              </Link>
            )}
          </>
        }
      >
        Stock at {branch.name}
      </PageTitle>
      <ErrorNotice error={stock.error ?? expiring.error} />

      <div>
        <h2 className="text-cocoa-900 mb-2 text-lg font-semibold">Expiring within 24 hours</h2>
        {expiring.data?.length === 0 && <p className="text-cocoa-700 text-sm">Nothing expiring.</p>}
        <ul className="space-y-1">
          {(expiring.data ?? []).map((b) => (
            <li key={b.id} className="flex flex-wrap items-center gap-2 text-sm">
              <ExpiryBadge expiresAt={b.expiresAt} expired={b.expired} />
              <span>
                {b.productName} – {b.variantName}
              </span>
              <span className="text-cocoa-700">
                {b.batchNumber} · {b.quantities.available + b.quantities.reserved} left
              </span>
            </li>
          ))}
        </ul>
      </div>

      <table className="w-full text-sm">
        <caption className="sr-only">Stock per product</caption>
        <thead>
          <tr className="text-cocoa-700 text-left">
            <th className="py-1">Product</th>
            <th>Sellable now</th>
            <th>Online</th>
            <th>Reserved</th>
            <th>Expired</th>
            <th>Next expiry</th>
          </tr>
        </thead>
        <tbody>
          {stock.data?.length === 0 && (
            <tr>
              <td colSpan={6} className="text-cocoa-700 py-2">
                No stock yet.
              </td>
            </tr>
          )}
          {(stock.data ?? []).map((row) => (
            <tr key={row.variantId} className="border-cream-200 border-t">
              <td className="py-1">
                <Link
                  to={`/branch/stock/variants/${row.variantId}`}
                  className="text-crust-600 hover:underline"
                >
                  {row.productName} – {row.variantName}
                </Link>
                <div className="text-cocoa-700 text-xs">{row.sku}</div>
              </td>
              <td>{row.sellableQuantity}</td>
              <td>{row.onlineSellableQuantity}</td>
              <td>{row.reservedQuantity}</td>
              <td className={row.expiredQuantity > 0 ? 'text-berry-600 font-medium' : ''}>
                {row.expiredQuantity}
              </td>
              <td>{row.nextExpiresAt ? formatIst(row.nextExpiresAt) : '—'}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </section>
  );
}
