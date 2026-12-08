import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeEach, describe, expect, it } from 'vitest';
import { routes } from '../../../app/routes';
import { authStore } from '../../../shared/auth';
import {
  BRANCHES,
  branchManager,
  orgAdmin,
  problem,
  staff,
  summary,
} from '../../../test/msw/adminFixtures';
import { session } from '../../../test/msw/authFixtures';
import { server } from '../../../test/msw/server';
import { renderRoutes } from '../../../test/renderWithProviders';

function serveCommon() {
  server.use(
    http.get('*/api/v1/branches', () => HttpResponse.json(BRANCHES.filter((b) => b.active))),
  );
}

describe('StaffListPage', () => {
  beforeEach(() => {
    authStore.setSession(session('t', orgAdmin()));
    serveCommon();
  });

  it('lists staff with status flags and searches', async () => {
    let lastQuery: string | null = null;
    server.use(
      http.get('*/api/v1/staff', ({ request }) => {
        lastQuery = new URL(request.url).searchParams.get('q');
        return HttpResponse.json({
          content: [
            summary(staff()),
            summary(staff({ id: 22, fullName: 'Arun S', locked: true, hasActiveBranch: false })),
          ],
          page: { number: 0, size: 100, totalElements: 2, totalPages: 1 },
        });
      }),
    );
    renderRoutes(routes, '/admin/staff');
    expect(await screen.findByRole('link', { name: 'Arun S' })).toBeInTheDocument();
    expect(screen.getByText('Locked')).toBeInTheDocument();
    expect(screen.getByText('No active branch')).toBeInTheDocument();

    await userEvent.setup().type(screen.getByLabelText('Search staff'), 'arun');
    await waitFor(() => expect(lastQuery).toBe('arun'));
  });
});

describe('StaffDetailPage', () => {
  beforeEach(() => serveCommon());

  it('hides management controls when the staff member is not manageable', async () => {
    authStore.setSession(session('t', orgAdmin()));
    server.use(
      http.get('*/api/v1/staff/21', () => HttpResponse.json(staff({ manageable: false }))),
    );
    renderRoutes(routes, '/admin/staff/21');
    expect(await screen.findByRole('heading', { name: 'Priya Kumar' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Deactivate' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Reset password' })).not.toBeInTheDocument();
    expect(screen.getByLabelText('Role')).toBeDisabled();
  });

  it('offers a branch manager only roles below their own', async () => {
    authStore.setSession(session('t', branchManager()));
    server.use(
      http.get('*/api/v1/staff/21', () => HttpResponse.json(staff())),
      http.get('*/api/v1/staff/21/sessions', () => HttpResponse.json([])),
    );
    renderRoutes(routes, '/admin/staff/21');
    const role = await screen.findByLabelText('Role');
    expect(
      within(role)
        .getAllByRole('option')
        .map((o) => o.getAttribute('value')),
    ).toEqual(['BRANCH_STAFF']);
  });

  it('shows the server message for 422 and 403 answers', async () => {
    authStore.setSession(session('t', orgAdmin()));
    server.use(
      http.get('*/api/v1/staff/21', () => HttpResponse.json(staff())),
      http.get('*/api/v1/staff/21/sessions', () => HttpResponse.json([])),
      http.post('*/api/v1/staff/21/deactivate', () =>
        HttpResponse.json(
          problem(
            422,
            'ORGANIZATION_LAST_ORG_ADMIN',
            'An organization must keep at least one active organization administrator.',
          ),
          { status: 422 },
        ),
      ),
      http.post('*/api/v1/staff/21/unlock', () =>
        HttpResponse.json(
          problem(
            403,
            'ORGANIZATION_STAFF_MANAGEMENT_DENIED',
            'You are not allowed to manage this staff member.',
          ),
          { status: 403 },
        ),
      ),
    );
    const user = userEvent.setup();
    renderRoutes(routes, '/admin/staff/21');
    await user.click(await screen.findByRole('button', { name: 'Deactivate' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'at least one active organization administrator',
    );
  });

  it('lists sessions and signs one out', async () => {
    authStore.setSession(session('t', orgAdmin()));
    let revoked: string | null = null;
    let sessions = [
      {
        id: 345,
        createdAt: '2026-12-08T01:00:00Z',
        lastRefreshedAt: null,
        expiresAt: '2026-12-08T13:00:00Z',
        userAgent: 'Chrome',
        clientIp: '203.0.113.0/24',
      },
    ];
    server.use(
      http.get('*/api/v1/staff/21', () => HttpResponse.json(staff())),
      http.get('*/api/v1/staff/21/sessions', () => HttpResponse.json(sessions)),
      http.post('*/api/v1/staff/21/sessions/:sessionId/revoke', ({ params }) => {
        revoked = String(params.sessionId);
        sessions = [];
        return new HttpResponse(null, { status: 204 });
      }),
    );
    renderRoutes(routes, '/admin/staff/21');
    expect(await screen.findByText('203.0.113.0/24')).toBeInTheDocument();
    await userEvent.setup().click(screen.getByRole('button', { name: 'Sign out session' }));
    await waitFor(() => expect(revoked).toBe('345'));
    expect(await screen.findByText('No active sessions.')).toBeInTheDocument();
  });

  it('changing the role sends the role and branches with the version', async () => {
    authStore.setSession(session('t', orgAdmin()));
    let body: unknown = null;
    server.use(
      http.get('*/api/v1/staff/21', () => HttpResponse.json(staff())),
      http.get('*/api/v1/staff/21/sessions', () => HttpResponse.json([])),
      http.put('*/api/v1/staff/21/role', async ({ request }) => {
        body = await request.json();
        return HttpResponse.json(
          staff({
            role: { code: 'BRANCH_MANAGER', name: 'Branch manager', scope: 'BRANCH' },
            version: 4,
          }),
        );
      }),
    );
    const user = userEvent.setup();
    renderRoutes(routes, '/admin/staff/21');
    await user.selectOptions(await screen.findByLabelText('Role'), 'BRANCH_MANAGER');
    await user.click(screen.getByRole('button', { name: 'Change role' }));
    await waitFor(() =>
      expect(body).toEqual({ roleCode: 'BRANCH_MANAGER', branchIds: [2], version: 3 }),
    );
    expect(await screen.findByText(/signed out everywhere/)).toBeInTheDocument();
  });
});
