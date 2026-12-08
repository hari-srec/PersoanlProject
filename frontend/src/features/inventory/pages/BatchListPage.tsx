import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { Link, useParams } from 'react-router';
import { useAuthState } from '../../auth';
import { useCurrentBranch } from '../../branches';
import { ErrorNotice, PageTitle, secondaryButtonClass } from '../../admin/components/ui';
import { toApiError, type ApiError } from '../../../shared/lib/apiError';
import { inventoryApi } from '../api/inventoryApi';
import { inventoryKeys } from '../api/inventoryKeys';
import { ExpiryBadge } from '../components/ExpiryBadge';
import { INVENTORY } from '../permissions';
import { formatIst } from '../time';
import type { Batch } from '../types';

function BlockControl({
  batch,
  onChange,
}: {
  batch: Batch;
  onChange: (block: boolean, reason: string) => void;
}) {
  const [reason, setReason] = useState('');
  const block = batch.status !== 'BLOCKED';
  return (
    <span className="flex items-center gap-1">
      <input
        aria-label={`Reason to ${block ? 'block' : 'unblock'} ${batch.batchNumber}`}
        placeholder="Reason"
        className="border-crust-400 w-28 rounded-md border px-2 py-1 text-xs"
        value={reason}
        onChange={(e) => setReason(e.target.value)}
      />
      <button
        type="button"
        className={secondaryButtonClass}
        disabled={reason.trim().length < 3}
        onClick={() => onChange(block, reason.trim())}
      >
        {block ? 'Block' : 'Unblock'}
      </button>
    </span>
  );
}

/** Batches of one variant at the current branch in FEFO order (earliest expiry first). */
export function BatchListPage() {
  const variantId = Number(useParams().variantId);
  const { branch } = useCurrentBranch();
  const branchId = branch?.id ?? 0;
  const [includeClosed, setIncludeClosed] = useState(false);
  const { session } = useAuthState();
  const canAdjust = session?.user.permissions.includes(INVENTORY.adjustmentRecord) ?? false;
  const canBlock = session?.user.permissions.includes(INVENTORY.batchBlock) ?? false;
  const queryClient = useQueryClient();
  const [actionError, setActionError] = useState<ApiError | null>(null);
  const query = useQuery<Batch[], ApiError>({
    queryKey: inventoryKeys.batches(branchId, variantId, includeClosed),
    queryFn: () => inventoryApi.batches(branchId, variantId, includeClosed),
    enabled: branch !== null && Number.isFinite(variantId),
  });

  if (!branch) {
    return <p role="status">Choose a branch in the header to see its stock.</p>;
  }
  const first = query.data?.[0];
  const setBlocked = async (batch: Batch, block: boolean, reason: string) => {
    setActionError(null);
    try {
      await inventoryApi.setBlocked(branch.id, batch, block, reason);
    } catch (e) {
      setActionError(toApiError(e));
    }
    await queryClient.invalidateQueries({ queryKey: inventoryKeys.branch(branch.id) });
  };

  return (
    <section className="space-y-4">
      <PageTitle>
        {first ? `${first.productName} – ${first.variantName}` : 'Batches'} at {branch.name}
      </PageTitle>
      <Link to="/branch/stock" className="text-crust-600 text-sm hover:underline">
        ← Stock overview
      </Link>
      <ErrorNotice error={actionError ?? query.error} />
      <label className="flex items-center gap-2 text-sm">
        <input
          type="checkbox"
          checked={includeClosed}
          onChange={(e) => setIncludeClosed(e.target.checked)}
        />
        Show sold-out batches
      </label>
      <table className="w-full text-sm">
        <caption className="sr-only">Batches, earliest expiry first</caption>
        <thead>
          <tr className="text-cocoa-700 text-left">
            <th className="py-1">Batch</th>
            <th>Expiry</th>
            <th>Available</th>
            <th>Reserved</th>
            <th>Sold</th>
            <th>Received</th>
            <th>Made</th>
            {(canAdjust || canBlock) && <th>Actions</th>}
          </tr>
        </thead>
        <tbody>
          {query.data?.length === 0 && (
            <tr>
              <td colSpan={8} className="text-cocoa-700 py-2">
                No batches.
              </td>
            </tr>
          )}
          {(query.data ?? []).map((b) => (
            <tr key={b.id} className="border-cream-200 border-t">
              <td className="py-1">
                <Link
                  to={`/branch/stock/movements?batchId=${b.id}`}
                  className="text-crust-600 hover:underline"
                >
                  {b.batchNumber}
                </Link>
                {b.status === 'DEPLETED' && (
                  <span className="text-cocoa-700 ml-1 text-xs">sold out</span>
                )}
              </td>
              <td>
                <ExpiryBadge expiresAt={b.expiresAt} expired={b.expired} />
              </td>
              <td>{b.quantities.available}</td>
              <td>{b.quantities.reserved}</td>
              <td>{b.quantities.sold}</td>
              <td>{b.quantities.received}</td>
              <td>{formatIst(b.manufacturedAt)}</td>
              {(canAdjust || canBlock) && (
                <td className="space-y-1">
                  {canAdjust && !b.expired && b.status !== 'DEPLETED' && (
                    <Link
                      to={`/branch/stock/adjust?batchId=${b.id}`}
                      className="text-crust-600 block text-xs hover:underline"
                    >
                      Adjust
                    </Link>
                  )}
                  {canBlock &&
                    (b.status === 'BLOCKED' ||
                      b.quantities.available + b.quantities.reserved > 0) && (
                      <BlockControl
                        batch={b}
                        onChange={(block, reason) => void setBlocked(b, block, reason)}
                      />
                    )}
                </td>
              )}
            </tr>
          ))}
        </tbody>
      </table>
    </section>
  );
}
