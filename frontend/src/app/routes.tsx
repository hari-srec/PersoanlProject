import type { RouteObject } from 'react-router';
import { ChangePasswordPage, LoginPage, RequireAuth, UserMenu } from '../features/auth';
import { StatusPage } from '../features/system';
import { AppLayout } from '../shared/components/layout/AppLayout';
import { NotFoundPage } from '../shared/components/NotFoundPage';
import { HomePage } from './HomePage';

/** Route tree. Business areas (/shop, /branch, /admin) are added as lazy routes by later modules. */
export const routes: RouteObject[] = [
  {
    element: <AppLayout headerEnd={<UserMenu />} />,
    children: [
      { path: 'status', element: <StatusPage /> },
      { path: 'login', element: <LoginPage /> },
      {
        element: <RequireAuth />,
        children: [
          { index: true, element: <HomePage /> },
          { path: 'account/password', element: <ChangePasswordPage /> },
        ],
      },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
];
