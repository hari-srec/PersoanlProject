import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router';
import { useAuthState } from '../../auth';
import { useCurrentBranch } from '../../branches';
import { ErrorNotice, PageTitle } from '../../admin/components/ui';
import type { ApiError } from '../../../shared/lib/apiError';
import { inventoryApi } from '../api/inventoryApi';
import { inventoryKeys } from '../api/inventoryKeys';
import { ExpiryBadge } from '../components/ExpiryBadge';
import { INVENTORY } from '../permissions';
import type { Alerts, Batch } from '../types';

function BatchList({ batches, empty }: { batches: Batch[]; empty: string }) {
  if (batches.length === 0) {
    return <p className="text-cocoa-700 text-sm">{empty}</p>;
  }
  return (
    <ul className="space-y-1">
      {batches.map((b) => (
        <li key={b.id} className="flex flex-wrap items-center gap-2 text-sm">
          <ExpiryBadge expiresAt={b.expiresAt} expired={b.expired} />
          <Link
            to={`/branch/stock/variants/${b.variantId}`}
            className="text-crust-600 hover:underline"
          >
            {b.productName} – {b.variantName}
          </Link>
          <span className="text-cocoa-700">
            {b.batchNumber} · {b.quantities.available} available
            {b.quantities.reserved > 0 && `, ${b.quantities.reserved} reserved`}
          </span>
        </li>
      ))}
    </ul>
  );
}

/** Branch alert dashboard (FR-BR-12, FR-BR-14, ADR-068): computed on every visit. */
export function AlertsPage() {
  const { session } = useAuthState();
  const permissions = session?.user.permissions ?? [];
  const { branch } = useCurrentBranch();
  const branchId = branch?.id ?? 0;
  const query = useQuery<Alerts, ApiError>({
    queryKey: inventoryKeys.alerts(branchId),
    queryFn: () => inventoryApi.alerts(branchId),
    enabled: branch !== null,
  });
  if (!branch) {
    return <p role="status">Choose a branch in the header to see its alerts.</p>;
  }
  const alerts = query.data;
  return (
    <section className="space-y-6">
      <PageTitle>Stock alerts at {branch.name}</PageTitle>
      <Link to="/branch/stock" className="text-crust-600 text-sm hover:underline">
        ← Stock overview
      </Link>
      <ErrorNotice error={query.error} />
      {alerts && (
        <>
          <div>
            <h2 className="text-cocoa-900 mb-2 text-lg font-semibold">
              Expired, not written off ({alerts.expired.length})
            </h2>
            <BatchList batches={alerts.expired} empty="Nothing expired." />
            {alerts.expired.length > 0 && permissions.includes(INVENTORY.expiryWriteOff) && (
              <Link
                to="/branch/stock/write-off"
                className="text-crust-600 mt-2 inline-block text-sm font-medium hover:underline"
              >
                Write off expired stock
              </Link>
            )}
          </div>
          <div>
            <h2 className="text-cocoa-900 mb-2 text-lg font-semibold">
              Expiring within {alerts.nearExpiryHours} hours ({alerts.nearExpiry.length})
            </h2>
            <BatchList batches={alerts.nearExpiry} empty="Nothing near expiry." />
          </div>
          <div>
            <h2 className="text-cocoa-900 mb-2 text-lg font-semibold">
              Low stock ({alerts.lowStock.length})
            </h2>
            {alerts.lowStock.length === 0 ? (
              <p className="text-cocoa-700 text-sm">No product below its threshold.</p>
            ) : (
              <ul className="space-y-1 text-sm">
                {alerts.lowStock.map((l) => (
                  <li key={l.variantId}>
                    {l.productName} – {l.variantName}: {l.sellableQuantity} left (threshold{' '}
                    {l.threshold})
                  </li>
                ))}
              </ul>
            )}
          </div>
          <div>
            <h2 className="text-cocoa-900 mb-2 text-lg font-semibold">
              Blocked batches ({alerts.blocked.length})
            </h2>
            <BatchList batches={alerts.blocked} empty="No blocked batches." />
          </div>
          <div>
            <h2 className="text-cocoa-900 mb-2 text-lg font-semibold">
              Adjustments waiting for approval ({alerts.pendingAdjustments.length})
            </h2>
            {alerts.pendingAdjustments.length === 0 ? (
              <p className="text-cocoa-700 text-sm">None.</p>
            ) : (
              <Link
                to="/branch/stock/adjustments?status=PENDING"
                className="text-crust-600 text-sm font-medium hover:underline"
              >
                {permissions.includes(INVENTORY.adjustmentApprove)
                  ? 'Review pending adjustments'
                  : 'See my pending adjustments'}
              </Link>
            )}
          </div>
        </>
      )}
    </section>
  );
}
