import { Navigate, type RouteObject } from 'react-router';
import { StatusPage } from '../features/system';
import { AppLayout } from '../shared/components/layout/AppLayout';
import { NotFoundPage } from '../shared/components/NotFoundPage';

/** Route tree. Business areas (/shop, /branch, /admin) are added as lazy routes by later modules. */
export const routes: RouteObject[] = [
  {
    element: <AppLayout />,
    children: [
      { index: true, element: <Navigate to="/status" replace /> },
      { path: 'status', element: <StatusPage /> },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
];
