import type { ReactNode } from 'react';
import { NavLink, Route, Routes } from 'react-router';
import { useAuthState } from '../auth';
import { CategoriesPage } from '../catalog/pages/CategoriesPage';
import { ProductDetailPage } from '../catalog/pages/ProductDetailPage';
import { ProductsPage } from '../catalog/pages/ProductsPage';
import { TaxPage } from '../catalog/pages/TaxPage';
import { CATALOG } from '../catalog/permissions';
import { BranchFormPage } from './pages/BranchFormPage';
import { BranchesPage } from './pages/BranchesPage';
import { OrganizationPage } from './pages/OrganizationPage';
import { PlatformOrganizationFormPage } from './pages/PlatformOrganizationFormPage';
import { PlatformOrganizationsPage } from './pages/PlatformOrganizationsPage';
import { SettingsPage } from './pages/SettingsPage';
import { StaffCreatePage } from './pages/StaffCreatePage';
import { StaffDetailPage } from './pages/StaffDetailPage';
import { StaffListPage } from './pages/StaffListPage';
import { PERMISSIONS } from './permissions';

const MENU: { to: string; label: string; permission: string }[] = [
  {
    to: 'platform/organizations',
    label: 'Organizations',
    permission: PERMISSIONS.organizationManage,
  },
  { to: 'organization', label: 'Organization', permission: PERMISSIONS.profileManage },
  { to: 'settings', label: 'Settings', permission: PERMISSIONS.settingsView },
  { to: 'branches', label: 'Branches', permission: PERMISSIONS.branchManage },
  { to: 'staff', label: 'Staff', permission: PERMISSIONS.staffView },
  { to: 'catalog/products', label: 'Products', permission: CATALOG.manage },
  { to: 'catalog/categories', label: 'Categories', permission: CATALOG.manage },
  { to: 'catalog/tax', label: 'Tax', permission: CATALOG.taxManage },
];

function Guard({ permission, children }: { permission: string; children: ReactNode }) {
  const { session } = useAuthState();
  if (!session?.user.permissions.includes(permission)) {
    return (
      <p role="alert" className="bg-berry-50 text-berry-600 rounded-md p-3 text-sm">
        You do not have access to this page.
      </p>
    );
  }
  return children;
}

/**
 * The admin area, loaded lazily (route `lazy`, TD-19) so the login and status pages do not download it. Menu items
 * follow the signed-in user's permissions; every page is guarded too (cosmetic: the server checks every request).
 */
export function AdminArea() {
  const { session } = useAuthState();
  const permissions = session?.user.permissions ?? [];
  const items = MENU.filter((item) => permissions.includes(item.permission));
  return (
    <div className="grid gap-6 sm:grid-cols-[12rem_1fr]">
      <nav aria-label="Administration" className="flex flex-col gap-1">
        {items.map((item) => (
          <NavLink
            key={item.to}
            to={`/admin/${item.to}`}
            className={({ isActive }) =>
              `rounded-md px-3 py-2 text-sm ${isActive ? 'bg-crust-600 text-white' : 'text-cocoa-900 hover:bg-cream-200'}`
            }
          >
            {item.label}
          </NavLink>
        ))}
      </nav>
      <div>
        <Routes>
          <Route index element={<p className="text-cocoa-700">Choose a section.</p>} />
          <Route
            path="organization"
            element={
              <Guard permission={PERMISSIONS.profileView}>
                <OrganizationPage />
              </Guard>
            }
          />
          <Route
            path="settings"
            element={
              <Guard permission={PERMISSIONS.settingsView}>
                <SettingsPage />
              </Guard>
            }
          />
          <Route
            path="branches"
            element={
              <Guard permission={PERMISSIONS.branchManage}>
                <BranchesPage />
              </Guard>
            }
          />
          <Route
            path="branches/new"
            element={
              <Guard permission={PERMISSIONS.branchManage}>
                <BranchFormPage />
              </Guard>
            }
          />
          <Route
            path="branches/:branchId"
            element={
              <Guard permission={PERMISSIONS.branchManage}>
                <BranchFormPage />
              </Guard>
            }
          />
          <Route
            path="staff"
            element={
              <Guard permission={PERMISSIONS.staffView}>
                <StaffListPage />
              </Guard>
            }
          />
          <Route
            path="staff/new"
            element={
              <Guard permission={PERMISSIONS.staffManage}>
                <StaffCreatePage />
              </Guard>
            }
          />
          <Route
            path="staff/:staffId"
            element={
              <Guard permission={PERMISSIONS.staffView}>
                <StaffDetailPage />
              </Guard>
            }
          />
          <Route
            path="platform/organizations"
            element={
              <Guard permission={PERMISSIONS.organizationManage}>
                <PlatformOrganizationsPage />
              </Guard>
            }
          />
          <Route
            path="platform/organizations/new"
            element={
              <Guard permission={PERMISSIONS.organizationManage}>
                <PlatformOrganizationFormPage />
              </Guard>
            }
          />
          <Route
            path="platform/organizations/:organizationId"
            element={
              <Guard permission={PERMISSIONS.organizationManage}>
                <PlatformOrganizationFormPage />
              </Guard>
            }
          />
          <Route
            path="catalog/products"
            element={
              <Guard permission={CATALOG.view}>
                <ProductsPage />
              </Guard>
            }
          />
          <Route
            path="catalog/products/:productId"
            element={
              <Guard permission={CATALOG.view}>
                <ProductDetailPage />
              </Guard>
            }
          />
          <Route
            path="catalog/categories"
            element={
              <Guard permission={CATALOG.manage}>
                <CategoriesPage />
              </Guard>
            }
          />
          <Route
            path="catalog/tax"
            element={
              <Guard permission={CATALOG.view}>
                <TaxPage />
              </Guard>
            }
          />
          <Route path="*" element={<p>Page not found.</p>} />
        </Routes>
      </div>
    </div>
  );
}
