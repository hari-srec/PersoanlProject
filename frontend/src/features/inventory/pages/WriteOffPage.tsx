import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { Link } from 'react-router';
import { useCurrentBranch } from '../../branches';
import { ErrorNotice, PageTitle, buttonClass } from '../../admin/components/ui';
import { toApiError, type ApiError } from '../../../shared/lib/apiError';
import { inventoryApi } from '../api/inventoryApi';
import { inventoryKeys } from '../api/inventoryKeys';
import { formatIst } from '../time';
import type { Alerts, WriteOff } from '../types';

function Selection({ alerts, branchId }: { alerts: Alerts; branchId: number }) {
  const queryClient = useQueryClient();
  const candidates = alerts.expired.filter((b) => b.quantities.available > 0);
  const [selected, setSelected] = useState<number[]>(candidates.map((b) => b.id));
  const [error, setError] = useState<ApiError | null>(null);
  const [done, setDone] = useState<WriteOff[] | null>(null);
  const [saving, setSaving] = useState(false);

  const confirm = async () => {
    setError(null);
    setSaving(true);
    try {
      setDone(await inventoryApi.writeOff(branchId, selected));
      await queryClient.invalidateQueries({ queryKey: inventoryKeys.branch(branchId) });
    } catch (e) {
      setError(toApiError(e));
    } finally {
      setSaving(false);
    }
  };

  if (done) {
    return (
      <p role="status" className="rounded-md bg-emerald-50 p-3 text-sm text-emerald-800">
        Written off:{' '}
        {done.map((w) => `${w.quantity} × ${w.productName} (${w.batchNumber})`).join(', ')}.
      </p>
    );
  }
  if (candidates.length === 0) {
    return <p className="text-cocoa-700 text-sm">No expired stock to write off.</p>;
  }
  return (
    <div className="space-y-3">
      <ErrorNotice error={error} />
      <ul className="space-y-1 text-sm">
        {candidates.map((b) => (
          <li key={b.id}>
            <label className="flex items-center gap-2">
              <input
                type="checkbox"
                checked={selected.includes(b.id)}
                onChange={(e) =>
                  setSelected(
                    e.target.checked ? [...selected, b.id] : selected.filter((id) => id !== b.id),
                  )
                }
              />
              {b.productName} – {b.variantName} · {b.batchNumber} · {b.quantities.available} units ·
              expired {formatIst(b.expiresAt)}
            </label>
          </li>
        ))}
      </ul>
      <button
        type="button"
        className={buttonClass}
        disabled={saving || selected.length === 0}
        onClick={() => void confirm()}
      >
        {saving ? 'Writing off…' : `Write off ${selected.length} batch(es)`}
      </button>
    </div>
  );
}

/** Write off the available units of expired batches (ADR-067); quantities only, no values. */
export function WriteOffPage() {
  const { branch } = useCurrentBranch();
  const branchId = branch?.id ?? 0;
  const query = useQuery<Alerts, ApiError>({
    queryKey: inventoryKeys.alerts(branchId),
    queryFn: () => inventoryApi.alerts(branchId),
    enabled: branch !== null,
  });
  if (!branch) {
    return <p role="status">Choose a branch in the header first.</p>;
  }
  return (
    <section className="mx-auto max-w-2xl space-y-4">
      <PageTitle>Write off expired stock at {branch.name}</PageTitle>
      <Link to="/branch/stock/alerts" className="text-crust-600 text-sm hover:underline">
        ← Alerts
      </Link>
      <p className="text-cocoa-700 text-sm">
        Units still reserved for an online order follow after the reservation is released.
      </p>
      <ErrorNotice error={query.error} />
      {query.data && <Selection key={branch.id} alerts={query.data} branchId={branch.id} />}
    </section>
  );
}
