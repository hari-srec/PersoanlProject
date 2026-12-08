import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router';
import { useAuthState } from '../../auth';
import { useCurrentBranch } from '../../branches';
import { inventoryApi } from '../api/inventoryApi';
import { inventoryKeys } from '../api/inventoryKeys';
import { INVENTORY } from '../permissions';

/** Header badge with the current branch's alert count (ADR-068), refreshed every minute. */
export function AlertBadge() {
  const { session } = useAuthState();
  const { branch } = useCurrentBranch();
  const allowed = session?.user.permissions.includes(INVENTORY.batchView) ?? false;
  const branchId = branch?.id ?? 0;
  const query = useQuery({
    queryKey: inventoryKeys.alertSummary(branchId),
    queryFn: () => inventoryApi.alertSummary(branchId),
    enabled: allowed && branch !== null,
    refetchInterval: 60_000,
  });
  if (!allowed || !branch || !query.data) {
    return null;
  }
  const total = query.data.total;
  return (
    <Link
      to="/branch/stock/alerts"
      className="text-cocoa-900 flex items-center gap-1 text-sm font-medium hover:underline"
      aria-label={`Stock alerts: ${total}`}
    >
      Alerts
      <span
        className={`rounded-full px-2 py-0.5 text-xs font-bold ${
          total > 0 ? 'bg-berry-600 text-white' : 'bg-cream-200 text-cocoa-700'
        }`}
      >
        {total}
      </span>
    </Link>
  );
}
