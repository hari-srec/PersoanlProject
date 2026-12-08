import type { RouteObject } from 'react-router';
import { ChangePasswordPage, LoginPage, RequireAuth, UserMenu } from '../features/auth';
import { BranchSwitcher } from '../features/branches';
import { AlertBadge } from '../features/inventory';
import { StatusPage } from '../features/system';
import { AppLayout } from '../shared/components/layout/AppLayout';
import { NotFoundPage } from '../shared/components/NotFoundPage';
import { HomePage } from './HomePage';

/** Route tree. Business areas are lazy routes: /admin (3.2), /branch (3.3); /shop follows in a later module. */
export const routes: RouteObject[] = [
  {
    element: (
      <AppLayout
        headerEnd={
          <div className="ml-auto flex items-center gap-4">
            <AlertBadge />
            <BranchSwitcher />
            <UserMenu />
          </div>
        }
      />
    ),
    children: [
      { path: 'status', element: <StatusPage /> },
      { path: 'login', element: <LoginPage /> },
      {
        element: <RequireAuth />,
        children: [
          { index: true, element: <HomePage /> },
          { path: 'account/password', element: <ChangePasswordPage /> },
          {
            // lazy: the admin code is downloaded only when an admin page is opened (TD-19)
            path: 'admin/*',
            lazy: async () => ({
              Component: (await import('../features/admin/AdminArea')).AdminArea,
            }),
          },
          {
            // lazy branch area (ADR-026): screens for the branch chosen in the header
            path: 'branch/*',
            lazy: async () => ({
              Component: (await import('../features/catalog/BranchArea')).BranchArea,
            }),
          },
        ],
      },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
];
