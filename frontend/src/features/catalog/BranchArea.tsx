import { Route, Routes } from 'react-router';
import { useAuthState } from '../auth';
import { BranchCatalogPage } from './pages/BranchCatalogPage';
import { CATALOG } from './permissions';

/**
 * The branch area (ADR-026), loaded lazily: screens for the current branch chosen in the header. 3.3 adds the branch
 * catalog; inventory and POS screens follow in later modules.
 */
export function BranchArea() {
  const { session } = useAuthState();
  if (!session?.user.permissions.includes(CATALOG.availabilityView)) {
    return (
      <p role="alert" className="bg-berry-50 text-berry-600 rounded-md p-3 text-sm">
        You do not have access to this page.
      </p>
    );
  }
  return (
    <Routes>
      <Route path="catalog" element={<BranchCatalogPage />} />
      <Route path="*" element={<p>Page not found.</p>} />
    </Routes>
  );
}
