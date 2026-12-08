import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { RequirePermission } from '../../auth';
import { toApiError, type ApiError } from '../../../shared/lib/apiError';
import {
  ErrorNotice,
  PageTitle,
  buttonClass,
  secondaryButtonClass,
} from '../../admin/components/ui';
import { catalogApi } from '../api/catalogApi';
import { catalogKeys } from '../api/catalogKeys';
import { CATALOG } from '../permissions';
import { istToday } from '../time';
import type { HsnCode } from '../types';

/**
 * HSN codes and GST rate history (catalog-api.md §4). Rates are entered by the admin as confirmed by their accountant;
 * a new rate starts today or later (IST) and closes the previous one; a scheduled rate can be cancelled before it starts.
 */
export function TaxPage() {
  const queryClient = useQueryClient();
  const query = useQuery<HsnCode[], ApiError>({
    queryKey: catalogKeys.hsnCodes(),
    queryFn: catalogApi.hsnCodes,
  });
  const [error, setError] = useState<ApiError | null>(null);
  const [code, setCode] = useState('');
  const [description, setDescription] = useState('');
  const [rate, setRate] = useState('');
  const [rateDrafts, setRateDrafts] = useState<Record<number, { rate: string; from: string }>>({});

  const run = async (action: () => Promise<unknown>) => {
    setError(null);
    try {
      await action();
      await queryClient.invalidateQueries({ queryKey: catalogKeys.hsnCodes() });
    } catch (e) {
      setError(toApiError(e));
    }
  };

  return (
    <section className="space-y-6">
      <PageTitle>Tax (HSN codes and GST rates)</PageTitle>
      <p className="text-cocoa-700 text-sm">
        Enter the GST rate your accountant confirmed. BakeFlow does not decide tax rates; prices
        stay GST-inclusive.
      </p>
      <RequirePermission permission={CATALOG.taxManage}>
        <div className="flex flex-wrap items-end gap-2">
          <input
            aria-label="HSN code"
            placeholder="HSN code"
            className="border-crust-400 w-32 rounded-md border px-2 py-1"
            value={code}
            onChange={(e) => setCode(e.target.value)}
          />
          <input
            aria-label="HSN description"
            placeholder="Description"
            className="border-crust-400 rounded-md border px-2 py-1"
            value={description}
            onChange={(e) => setDescription(e.target.value)}
          />
          <input
            aria-label="GST rate %"
            placeholder="GST %"
            className="border-crust-400 w-20 rounded-md border px-2 py-1"
            value={rate}
            onChange={(e) => setRate(e.target.value)}
          />
          <button
            type="button"
            className={buttonClass}
            onClick={() =>
              void run(async () => {
                await catalogApi.createHsnCode(code, description, rate, istToday());
                setCode('');
                setDescription('');
                setRate('');
              })
            }
          >
            Add HSN code
          </button>
        </div>
      </RequirePermission>
      <ErrorNotice error={error ?? query.error} />
      {(query.data ?? []).map((h) => {
        const draft = rateDrafts[h.id] ?? { rate: '', from: '' };
        const latest = h.rates[0];
        return (
          <div key={h.id} className="border-cream-200 rounded-md border p-3">
            <h2 className="font-semibold">
              {h.code} – {h.description}
            </h2>
            <p className="text-sm">
              Current rate: {h.currentRate ? `${h.currentRate.rate} %` : 'none'}
            </p>
            <ul className="mt-2 text-sm">
              {h.rates.map((r) => (
                <li key={r.id} className="flex items-center gap-2">
                  <span>
                    {r.rate} % from {r.effectiveFrom}
                    {r.effectiveTo ? ` until ${r.effectiveTo}` : ''} ({r.status.toLowerCase()})
                  </span>
                  <RequirePermission permission={CATALOG.taxManage}>
                    {r === latest && r.status === 'SCHEDULED' && (
                      <button
                        type="button"
                        className={secondaryButtonClass}
                        onClick={() => void run(() => catalogApi.cancelRate(h.id, r.id))}
                      >
                        Cancel
                      </button>
                    )}
                  </RequirePermission>
                </li>
              ))}
            </ul>
            <RequirePermission permission={CATALOG.taxManage}>
              <div className="mt-2 flex flex-wrap items-end gap-2">
                <input
                  aria-label={`New rate for ${h.code}`}
                  placeholder="GST %"
                  className="border-crust-400 w-20 rounded-md border px-2 py-1"
                  value={draft.rate}
                  onChange={(e) =>
                    setRateDrafts({ ...rateDrafts, [h.id]: { ...draft, rate: e.target.value } })
                  }
                />
                <input
                  aria-label={`Rate start for ${h.code}`}
                  type="date"
                  className="border-crust-400 rounded-md border px-2 py-1"
                  value={draft.from}
                  onChange={(e) =>
                    setRateDrafts({ ...rateDrafts, [h.id]: { ...draft, from: e.target.value } })
                  }
                />
                <button
                  type="button"
                  className={buttonClass}
                  disabled={!draft.rate || !draft.from}
                  onClick={() =>
                    void run(() => catalogApi.scheduleRate(h.id, draft.rate, draft.from))
                  }
                >
                  Schedule rate
                </button>
              </div>
            </RequirePermission>
          </div>
        );
      })}
    </section>
  );
}
