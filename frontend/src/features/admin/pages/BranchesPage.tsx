import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router';
import type { ApiError } from '../../../shared/lib/apiError';
import type { BranchSummary } from '../../branches';
import { adminApi } from '../api/adminApi';
import { adminKeys } from '../api/adminKeys';
import { ErrorNotice, PageTitle, buttonClass } from '../components/ui';

/** All branches of the organization, active and inactive (the switcher shows active ones only). */
export function BranchesPage() {
  const query = useQuery<BranchSummary[], ApiError>({
    queryKey: adminKeys.branches('all'),
    queryFn: () => adminApi.branches('all'),
  });
  return (
    <section>
      <PageTitle
        actions={
          <Link to="/admin/branches/new" className={buttonClass}>
            New branch
          </Link>
        }
      >
        Branches
      </PageTitle>
      <ErrorNotice error={query.error} />
      <ul className="divide-cream-200 divide-y">
        {(query.data ?? []).map((branch) => (
          <li key={branch.id} className="flex items-center gap-3 py-2">
            <Link
              to={`/admin/branches/${branch.id}`}
              className="text-crust-600 font-medium hover:underline"
            >
              {branch.name}
            </Link>
            <span className="text-cocoa-700 font-mono text-sm">{branch.code}</span>
            {!branch.active && <span className="bg-cream-200 rounded px-2 text-xs">Inactive</span>}
          </li>
        ))}
      </ul>
    </section>
  );
}
