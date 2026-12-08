import { useQuery } from '@tanstack/react-query';
import { Link, useSearchParams } from 'react-router';
import { useCurrentBranch } from '../../branches';
import { ErrorNotice, PageTitle, secondaryButtonClass } from '../../admin/components/ui';
import type { Page } from '../../admin/types';
import type { ApiError } from '../../../shared/lib/apiError';
import { inventoryApi } from '../api/inventoryApi';
import { inventoryKeys, type MovementFilters } from '../api/inventoryKeys';
import { formatIst } from '../time';
import { MOVEMENT_LABELS, type Movement, type MovementType } from '../types';

function numberParam(value: string | null): number | undefined {
  const n = Number(value);
  return value && Number.isInteger(n) && n > 0 ? n : undefined;
}

/** The append-only stock ledger of the current branch, newest first, with filters in the URL. */
export function MovementHistoryPage() {
  const { branch } = useCurrentBranch();
  const branchId = branch?.id ?? 0;
  const [params, setParams] = useSearchParams();
  const filters: MovementFilters = {
    variantId: numberParam(params.get('variantId')),
    batchId: numberParam(params.get('batchId')),
    type: params.get('type') ?? undefined,
    page: numberParam(params.get('page')) ?? 0,
  };
  const query = useQuery<Page<Movement>, ApiError>({
    queryKey: inventoryKeys.movements(branchId, filters),
    queryFn: () => inventoryApi.movements(branchId, filters),
    enabled: branch !== null,
  });

  if (!branch) {
    return <p role="status">Choose a branch in the header to see its stock.</p>;
  }

  const update = (key: string, value: string | null) => {
    const next = new URLSearchParams(params);
    if (value) {
      next.set(key, value);
    } else {
      next.delete(key);
    }
    if (key !== 'page') {
      next.delete('page');
    }
    setParams(next);
  };
  const page = query.data?.page;

  return (
    <section className="space-y-4">
      <PageTitle>Stock movements at {branch.name}</PageTitle>
      <Link to="/branch/stock" className="text-crust-600 text-sm hover:underline">
        ← Stock overview
      </Link>
      <ErrorNotice error={query.error} />
      <div className="flex flex-wrap items-end gap-3 text-sm">
        <label className="block">
          <span className="text-cocoa-900 block font-medium">Type</span>
          <select
            className="border-crust-400 mt-1 rounded-md border px-2 py-1.5"
            value={filters.type ?? ''}
            onChange={(e) => update('type', e.target.value || null)}
          >
            <option value="">All types</option>
            {(Object.keys(MOVEMENT_LABELS) as MovementType[]).map((t) => (
              <option key={t} value={t}>
                {MOVEMENT_LABELS[t]}
              </option>
            ))}
          </select>
        </label>
        {(filters.batchId ?? filters.variantId) !== undefined && (
          <button
            type="button"
            className={secondaryButtonClass}
            onClick={() => {
              const next = new URLSearchParams(params);
              next.delete('batchId');
              next.delete('variantId');
              next.delete('page');
              setParams(next);
            }}
          >
            Show all batches
          </button>
        )}
      </div>
      <table className="w-full text-sm">
        <caption className="sr-only">Stock movements, newest first</caption>
        <thead>
          <tr className="text-cocoa-700 text-left">
            <th className="py-1">Time</th>
            <th>Movement</th>
            <th>Product</th>
            <th>Batch</th>
            <th>Units</th>
            <th>Available after</th>
            <th>Reference</th>
            <th>By</th>
          </tr>
        </thead>
        <tbody>
          {query.data?.content.length === 0 && (
            <tr>
              <td colSpan={8} className="text-cocoa-700 py-2">
                No movements.
              </td>
            </tr>
          )}
          {(query.data?.content ?? []).map((m) => (
            <tr key={m.id} className="border-cream-200 border-t">
              <td className="py-1">{formatIst(m.createdAt)}</td>
              <td>{MOVEMENT_LABELS[m.type]}</td>
              <td>
                {m.productName} – {m.variantName}
              </td>
              <td>{m.batchNumber}</td>
              <td>
                {m.availableDelta > 0 ? '+' : ''}
                {m.availableDelta !== 0 ? m.availableDelta : `${m.quantity} (reserved)`}
              </td>
              <td>{m.availableAfter}</td>
              <td>
                {m.referenceType} {m.referenceId}
              </td>
              <td>{m.actor}</td>
            </tr>
          ))}
        </tbody>
      </table>
      {page && page.totalPages > 1 && (
        <div className="flex items-center gap-3 text-sm">
          <button
            type="button"
            className={secondaryButtonClass}
            disabled={page.number === 0}
            onClick={() => update('page', String(page.number - 1))}
          >
            Newer
          </button>
          <span>
            Page {page.number + 1} of {page.totalPages}
          </span>
          <button
            type="button"
            className={secondaryButtonClass}
            disabled={page.number + 1 >= page.totalPages}
            onClick={() => update('page', String(page.number + 1))}
          >
            Older
          </button>
        </div>
      )}
    </section>
  );
}
