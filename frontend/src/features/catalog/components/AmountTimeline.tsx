import { useState } from 'react';
import { toApiError, type ApiError } from '../../../shared/lib/apiError';
import { ErrorNotice, buttonClass, secondaryButtonClass } from '../../admin/components/ui';
import { formatInstant } from '../../admin/format';
import { formatRupees, istLocalToInstant } from '../time';
import type { AmountPeriod } from '../types';

/**
 * History of a price or cost (newest first) with a form to set it now or schedule it (IST input, sent as UTC), and
 * cancellation of the latest scheduled period (ADR-056). Past periods are read-only by design.
 */
export function AmountTimeline({
  label,
  periods,
  canChange,
  onSchedule,
  onCancel,
}: {
  label: string;
  periods: AmountPeriod[];
  canChange: boolean;
  onSchedule: (amount: string, effectiveFrom: string | null) => Promise<void>;
  onCancel: (periodId: number) => Promise<void>;
}) {
  const [amount, setAmount] = useState('');
  const [from, setFrom] = useState('');
  const [error, setError] = useState<ApiError | null>(null);
  const latest = periods[0];

  const submit = async () => {
    setError(null);
    try {
      await onSchedule(amount, istLocalToInstant(from));
      setAmount('');
      setFrom('');
    } catch (e) {
      setError(toApiError(e));
    }
  };

  return (
    <div className="space-y-2">
      <table className="w-full text-sm">
        <thead>
          <tr className="text-cocoa-700 text-left">
            <th>{label}</th>
            <th>From</th>
            <th>Until</th>
            <th>Status</th>
            <th />
          </tr>
        </thead>
        <tbody>
          {periods.map((p) => (
            <tr key={p.id} className="border-cream-200 border-t">
              <td className="py-1 font-medium">{formatRupees(p.amount)}</td>
              <td>{formatInstant(p.effectiveFrom)}</td>
              <td>{formatInstant(p.effectiveTo)}</td>
              <td>{p.status.toLowerCase()}</td>
              <td>
                {canChange && p === latest && p.status === 'SCHEDULED' && (
                  <button
                    type="button"
                    className={secondaryButtonClass}
                    onClick={() =>
                      void onCancel(p.id).catch((e: unknown) => setError(toApiError(e)))
                    }
                  >
                    Cancel
                  </button>
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      {periods.length === 0 && (
        <p className="text-cocoa-700 text-sm">No {label.toLowerCase()} yet.</p>
      )}
      {canChange && (
        <div className="flex flex-wrap items-end gap-2">
          <label className="text-sm">
            New {label.toLowerCase()} (₹)
            <input
              aria-label={`New ${label.toLowerCase()}`}
              className="border-crust-400 ml-2 w-28 rounded-md border px-2 py-1"
              inputMode="decimal"
              value={amount}
              onChange={(e) => setAmount(e.target.value)}
            />
          </label>
          <label className="text-sm">
            From (IST, empty = now)
            <input
              aria-label={`${label} effective from`}
              type="datetime-local"
              className="border-crust-400 ml-2 rounded-md border px-2 py-1"
              value={from}
              onChange={(e) => setFrom(e.target.value)}
            />
          </label>
          <button
            type="button"
            className={buttonClass}
            disabled={!amount}
            onClick={() => void submit()}
          >
            {from ? 'Schedule' : 'Set now'}
          </button>
        </div>
      )}
      <ErrorNotice error={error} />
    </div>
  );
}
