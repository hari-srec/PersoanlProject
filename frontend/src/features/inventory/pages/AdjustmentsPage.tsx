import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { useAuthState } from '../../auth';
import { useCurrentBranch } from '../../branches';
import { ErrorNotice, PageTitle, secondaryButtonClass } from '../../admin/components/ui';
import type { Page } from '../../admin/types';
import { toApiError, type ApiError } from '../../../shared/lib/apiError';
import { inventoryApi } from '../api/inventoryApi';
import { inventoryKeys } from '../api/inventoryKeys';
import { INVENTORY } from '../permissions';
import { formatIst } from '../time';
import { ADJUSTMENT_STATUS_LABELS, REASONS, type Adjustment } from '../types';

function RejectForm({ onReject }: { onReject: (comment: string) => void }) {
  const [comment, setComment] = useState('');
  return (
    <span className="flex items-center gap-1">
      <input
        aria-label="Reason for rejecting"
        className="border-crust-400 rounded-md border px-2 py-1 text-sm"
        value={comment}
        onChange={(e) => setComment(e.target.value)}
      />
      <button
        type="button"
        className={secondaryButtonClass}
        disabled={comment.trim().length < 3}
        onClick={() => onReject(comment.trim())}
      >
        Reject
      </button>
    </span>
  );
}

/**
 * Adjustments of the branch (FR-BR-11): approvers see everyone's and can approve or reject others'; everyone else
 * sees their own and can cancel a pending one. The server enforces every rule (no self-approval, branch scope).
 */
export function AdjustmentsPage() {
  const { session } = useAuthState();
  const approver = session?.user.permissions.includes(INVENTORY.adjustmentApprove) ?? false;
  const me = session ? `STAFF:${session.user.id}` : '';
  const { branch } = useCurrentBranch();
  const branchId = branch?.id ?? 0;
  const [params, setParams] = useSearchParams();
  const status = params.get('status') ?? '';
  const queryClient = useQueryClient();
  const [error, setError] = useState<ApiError | null>(null);
  const query = useQuery<Page<Adjustment>, ApiError>({
    queryKey: inventoryKeys.adjustments(branchId, status, 0),
    queryFn: () => inventoryApi.adjustments(branchId, status, 0),
    enabled: branch !== null,
  });
  if (!branch) {
    return <p role="status">Choose a branch in the header first.</p>;
  }

  const decide = async (
    a: Adjustment,
    action: 'approve' | 'reject' | 'cancel',
    comment: string | null,
  ) => {
    setError(null);
    try {
      await inventoryApi.decide(branch.id, a, action, comment);
    } catch (e) {
      setError(toApiError(e));
    }
    await queryClient.invalidateQueries({ queryKey: inventoryKeys.branch(branch.id) });
  };

  return (
    <section className="space-y-4">
      <PageTitle>{approver ? `Adjustments at ${branch.name}` : 'My adjustments'}</PageTitle>
      <Link to="/branch/stock" className="text-crust-600 text-sm hover:underline">
        ← Stock overview
      </Link>
      <label className="block text-sm">
        <span className="text-cocoa-900 font-medium">Show </span>
        <select
          className="border-crust-400 rounded-md border px-2 py-1"
          value={status}
          onChange={(e) => setParams(e.target.value ? { status: e.target.value } : {})}
        >
          <option value="">All</option>
          <option value="PENDING">Waiting for approval</option>
          <option value="APPLIED">Applied</option>
          <option value="REJECTED">Rejected</option>
        </select>
      </label>
      <ErrorNotice error={error ?? query.error} />
      <table className="w-full text-sm">
        <caption className="sr-only">Stock adjustments, newest first</caption>
        <thead>
          <tr className="text-cocoa-700 text-left">
            <th className="py-1">Product / batch</th>
            <th>Change</th>
            <th>Reason</th>
            <th>Status</th>
            <th>By</th>
            <th>Action</th>
          </tr>
        </thead>
        <tbody>
          {query.data?.content.length === 0 && (
            <tr>
              <td colSpan={6} className="text-cocoa-700 py-2">
                No adjustments.
              </td>
            </tr>
          )}
          {(query.data?.content ?? []).map((a) => (
            <tr key={a.id} className="border-cream-200 border-t align-top">
              <td className="py-1">
                {a.productName} – {a.variantName}
                <div className="text-cocoa-700 text-xs">{a.batchNumber}</div>
              </td>
              <td>
                {a.direction === 'INCREASE' ? '+' : '−'}
                {a.quantity}
              </td>
              <td>
                {REASONS[a.reason].label}
                <div className="text-cocoa-700 text-xs">{a.comment}</div>
              </td>
              <td>
                {ADJUSTMENT_STATUS_LABELS[a.status]}
                {a.decisionComment && (
                  <div className="text-cocoa-700 text-xs">{a.decisionComment}</div>
                )}
                {a.status === 'PENDING' && a.expiresAt && (
                  <div className="text-cocoa-700 text-xs">until {formatIst(a.expiresAt)}</div>
                )}
              </td>
              <td>{a.requestedBy}</td>
              <td>
                {a.status === 'PENDING' && approver && a.requestedBy !== me && (
                  <span className="flex flex-wrap gap-2">
                    <button
                      type="button"
                      className={secondaryButtonClass}
                      onClick={() => void decide(a, 'approve', null)}
                    >
                      Approve
                    </button>
                    <RejectForm onReject={(comment) => void decide(a, 'reject', comment)} />
                  </span>
                )}
                {a.status === 'PENDING' && a.requestedBy === me && (
                  <button
                    type="button"
                    className={secondaryButtonClass}
                    onClick={() => void decide(a, 'cancel', null)}
                  >
                    Cancel
                  </button>
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </section>
  );
}
