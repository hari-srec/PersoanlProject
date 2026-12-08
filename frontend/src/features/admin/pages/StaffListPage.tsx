import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { Link } from 'react-router';
import { RequirePermission } from '../../auth';
import type { ApiError } from '../../../shared/lib/apiError';
import { adminApi } from '../api/adminApi';
import { adminKeys } from '../api/adminKeys';
import { ErrorNotice, PageTitle, buttonClass } from '../components/ui';
import { formatInstant } from '../format';
import { PERMISSIONS } from '../permissions';
import type { Page, StaffSummary } from '../types';

/** Staff the caller may see (managers: staff of their branches). Flags inactive, locked and "no active branch". */
export function StaffListPage() {
  const [q, setQ] = useState('');
  const query = useQuery<Page<StaffSummary>, ApiError>({
    queryKey: adminKeys.staffList(q),
    queryFn: () => adminApi.staffList(q ? { q, size: 100 } : { size: 100 }),
  });
  return (
    <section>
      <PageTitle
        actions={
          <RequirePermission permission={PERMISSIONS.staffManage}>
            <Link to="/admin/staff/new" className={buttonClass}>
              New staff member
            </Link>
          </RequirePermission>
        }
      >
        Staff
      </PageTitle>
      <input
        type="search"
        aria-label="Search staff"
        placeholder="Search by name or username"
        className="border-crust-400 mb-4 w-full rounded-md border px-3 py-2"
        value={q}
        onChange={(e) => setQ(e.target.value)}
      />
      <ErrorNotice error={query.error} />
      <table className="w-full text-sm">
        <thead>
          <tr className="text-cocoa-700 text-left">
            <th className="py-1">Name</th>
            <th>Role</th>
            <th>Branches</th>
            <th>Status</th>
            <th>Last sign-in</th>
          </tr>
        </thead>
        <tbody>
          {(query.data?.content ?? []).map((staff) => (
            <tr key={staff.id} className="border-cream-200 border-t">
              <td className="py-2">
                <Link
                  to={`/admin/staff/${staff.id}`}
                  className="text-crust-600 font-medium hover:underline"
                >
                  {staff.fullName}
                </Link>
                <div className="text-cocoa-700 text-xs">{staff.username}</div>
              </td>
              <td>{staff.role.name}</td>
              <td>{staff.branches.map((b) => b.code).join(', ') || '—'}</td>
              <td className="space-x-1">
                {!staff.active && (
                  <span className="bg-cream-200 rounded px-2 text-xs">Inactive</span>
                )}
                {staff.locked && (
                  <span className="bg-berry-50 text-berry-600 rounded px-2 text-xs">Locked</span>
                )}
                {!staff.hasActiveBranch && (
                  <span className="bg-berry-50 text-berry-600 rounded px-2 text-xs">
                    No active branch
                  </span>
                )}
              </td>
              <td>{formatInstant(staff.lastLoginAt)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </section>
  );
}
