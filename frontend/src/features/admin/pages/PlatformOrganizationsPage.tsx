import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router';
import type { ApiError } from '../../../shared/lib/apiError';
import { adminApi } from '../api/adminApi';
import { adminKeys } from '../api/adminKeys';
import { ErrorNotice, PageTitle, buttonClass } from '../components/ui';
import type { Organization, Page } from '../types';

/** SUPER_ADMIN: all organizations (organization-api.md §4). */
export function PlatformOrganizationsPage() {
  const query = useQuery<Page<Organization>, ApiError>({
    queryKey: adminKeys.platformOrganizations(),
    queryFn: adminApi.platformOrganizations,
  });
  return (
    <section>
      <PageTitle
        actions={
          <Link to="/admin/platform/organizations/new" className={buttonClass}>
            New organization
          </Link>
        }
      >
        Organizations
      </PageTitle>
      <ErrorNotice error={query.error} />
      <ul className="divide-cream-200 divide-y">
        {(query.data?.content ?? []).map((o) => (
          <li key={o.id} className="flex items-center gap-3 py-2">
            <Link
              to={`/admin/platform/organizations/${o.id}`}
              className="text-crust-600 font-medium hover:underline"
            >
              {o.displayName}
            </Link>
            <span className="text-cocoa-700 font-mono text-xs">{o.gstin}</span>
            {!o.active && <span className="bg-cream-200 rounded px-2 text-xs">Inactive</span>}
          </li>
        ))}
      </ul>
    </section>
  );
}
