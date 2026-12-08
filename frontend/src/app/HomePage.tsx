import { Link } from 'react-router';
import { useAuthState } from '../features/auth';
import { ADMIN_PERMISSIONS, hasAny } from '../features/admin/permissions';
import { useCurrentBranch } from '../features/branches';

/** Start page for signed-in staff: current branch and the way into the admin area. */
export function HomePage() {
  const { session } = useAuthState();
  const { branch } = useCurrentBranch();
  const isBranchRole = session?.user.role.scope === 'BRANCH';
  return (
    <section className="space-y-3">
      <h1 className="text-cocoa-900 text-2xl font-bold">Welcome, {session?.user.fullName}</h1>
      <p className="text-cocoa-700">
        You are signed in as {session?.user.role.name}
        {branch ? ` at ${branch.name}` : ''}.
      </p>
      {isBranchRole && !branch && (
        <p role="status" className="bg-cream-100 rounded-md p-3 text-sm">
          You are not assigned to an active branch. Ask your manager to assign you.
        </p>
      )}
      {session?.user.permissions.includes('CATALOG_AVAILABILITY_VIEW') && branch && (
        <div>
          <Link to="/branch/catalog" className="text-crust-600 font-medium hover:underline">
            Branch catalog
          </Link>
        </div>
      )}
      {session?.user.permissions.includes('INVENTORY_BATCH_VIEW') && branch && (
        <div>
          <Link to="/branch/stock" className="text-crust-600 font-medium hover:underline">
            Stock
          </Link>
        </div>
      )}
      {hasAny(session?.user.permissions, ADMIN_PERMISSIONS) && (
        <Link to="/admin" className="text-crust-600 font-medium hover:underline">
          Administration
        </Link>
      )}
    </section>
  );
}
