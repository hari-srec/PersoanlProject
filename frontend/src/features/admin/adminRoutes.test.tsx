import { screen } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { beforeEach, describe, expect, it } from 'vitest';
import { routes } from '../../app/routes';
import { authStore } from '../../shared/auth';
import { BRANCHES, branchStaff, orgAdmin, superAdmin } from '../../test/msw/adminFixtures';
import { session } from '../../test/msw/authFixtures';
import { server } from '../../test/msw/server';
import { renderRoutes } from '../../test/renderWithProviders';

function menu(): string[] {
  return screen
    .getAllByRole('link')
    .filter((l) => l.closest('nav[aria-label="Administration"]'))
    .map((l) => l.textContent ?? '');
}

describe('admin routes', () => {
  beforeEach(() => {
    server.use(
      http.get('*/api/v1/branches', () => HttpResponse.json(BRANCHES.filter((b) => b.active))),
      http.get('*/api/v1/staff', () =>
        HttpResponse.json({
          content: [],
          page: { number: 0, size: 100, totalElements: 0, totalPages: 0 },
        }),
      ),
    );
  });

  it('is a lazy route, so the admin code is not part of the start-up bundle', () => {
    const app = routes[0]!.children!;
    const shell = app.find((r) => r.children?.some((c) => c.path === 'admin/*'));
    const admin = shell!.children!.find((c) => c.path === 'admin/*')!;
    expect(admin.lazy).toBeTypeOf('function');
    expect(admin.element).toBeUndefined();
  });

  it('shows the organization admin the organization menu', async () => {
    authStore.setSession(session('t', orgAdmin()));
    renderRoutes(routes, '/admin/staff');
    expect(await screen.findByRole('heading', { name: 'Staff' })).toBeInTheDocument();
    expect(menu()).toEqual(['Organization', 'Settings', 'Branches', 'Staff']);
  });

  it('shows the platform administrator the platform menu', async () => {
    authStore.setSession(session('t', superAdmin()));
    server.use(
      http.get('*/api/v1/platform/organizations', () =>
        HttpResponse.json({
          content: [],
          page: { number: 0, size: 100, totalElements: 0, totalPages: 0 },
        }),
      ),
    );
    renderRoutes(routes, '/admin/platform/organizations');
    expect(await screen.findByRole('heading', { name: 'Organizations' })).toBeInTheDocument();
    expect(menu()).toEqual(['Organizations', 'Staff']);
  });

  it('does not let branch staff open admin pages and hides the admin link', async () => {
    authStore.setSession(session('t', branchStaff()));
    renderRoutes(routes, '/admin/staff');
    expect(await screen.findByText('You do not have access to this page.')).toBeInTheDocument();
    expect(screen.queryByRole('navigation', { name: 'Administration' })).toBeEmptyDOMElement();

    renderRoutes(routes, '/');
    expect(await screen.findAllByRole('heading', { name: /Welcome/ })).not.toHaveLength(0);
    expect(screen.queryByRole('link', { name: 'Administration' })).not.toBeInTheDocument();
  });
});
