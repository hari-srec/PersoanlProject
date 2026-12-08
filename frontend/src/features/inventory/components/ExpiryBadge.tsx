import { formatIst, hoursUntil } from '../time';

/**
 * Expiry state of a batch, derived from its expiry time (ADR-013): expired, expiring within 4 hours, or fresh. The
 * text always carries the meaning (not only the colour).
 */
export function ExpiryBadge({ expiresAt, expired }: { expiresAt: string; expired: boolean }) {
  const hours = hoursUntil(expiresAt);
  if (expired) {
    return (
      <span className="bg-berry-50 text-berry-600 rounded px-2 py-0.5 text-xs font-medium">
        Expired {formatIst(expiresAt)}
      </span>
    );
  }
  if (hours < 4) {
    return (
      <span className="rounded bg-amber-100 px-2 py-0.5 text-xs font-medium text-amber-800">
        Expires soon · {formatIst(expiresAt)}
      </span>
    );
  }
  return (
    <span className="rounded bg-emerald-50 px-2 py-0.5 text-xs font-medium text-emerald-800">
      Fresh · until {formatIst(expiresAt)}
    </span>
  );
}
