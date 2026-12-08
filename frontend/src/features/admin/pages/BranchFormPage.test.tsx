import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeEach, describe, expect, it } from 'vitest';
import { routes } from '../../../app/routes';
import { authStore } from '../../../shared/auth';
import { BRANCHES, branch, orgAdmin, problem } from '../../../test/msw/adminFixtures';
import { session } from '../../../test/msw/authFixtures';
import { server } from '../../../test/msw/server';
import { renderRoutes } from '../../../test/renderWithProviders';

describe('BranchFormPage', () => {
  beforeEach(() => {
    authStore.setSession(session('t', orgAdmin()));
    server.use(
      http.get('*/api/v1/branches', () => HttpResponse.json(BRANCHES.filter((b) => b.active))),
    );
  });

  it('locks the code of an existing branch', async () => {
    server.use(http.get('*/api/v1/branches/2', () => HttpResponse.json(branch())));
    renderRoutes(routes, '/admin/branches/2');
    expect(await screen.findByLabelText('Code')).toHaveAttribute('readonly');
    expect(screen.getByLabelText('Name')).not.toHaveAttribute('readonly');
  });

  it('validates opening hours before calling the server', async () => {
    let called = false;
    server.use(
      http.get('*/api/v1/branches/2', () => HttpResponse.json(branch())),
      http.put('*/api/v1/branches/2/opening-hours', () => {
        called = true;
        return HttpResponse.json(branch());
      }),
    );
    const user = userEvent.setup();
    renderRoutes(routes, '/admin/branches/2');
    const closes = await screen.findByLabelText('Monday closes');
    await user.clear(closes);
    await user.type(closes, '06:00');
    await user.click(screen.getByRole('button', { name: 'Save opening hours' }));

    expect(
      await screen.findByText(/Monday: closing time must be after opening time/),
    ).toBeInTheDocument();
    expect(called).toBe(false);
  });

  it('shows the duplicate code message from the server', async () => {
    server.use(
      http.post('*/api/v1/branches', () =>
        HttpResponse.json(
          problem(
            409,
            'ORGANIZATION_BRANCH_CODE_TAKEN',
            'Branch code TNG is already used in this organization (codes are never reused).',
          ),
          { status: 409 },
        ),
      ),
    );
    const user = userEvent.setup();
    renderRoutes(routes, '/admin/branches/new');
    await user.type(await screen.findByLabelText('Code'), 'TNG');
    await user.type(screen.getByLabelText('Name'), 'T. Nagar 2');
    await user.type(screen.getByLabelText('Address line 1'), '2 Usman Road');
    await user.type(screen.getByLabelText('PIN code'), '600017');
    await user.type(screen.getByLabelText('Phone'), '914424340000');
    await user.click(screen.getByRole('button', { name: 'Create branch' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('codes are never reused');
  });

  it('rejects a lower-case code on the client', async () => {
    const user = userEvent.setup();
    renderRoutes(routes, '/admin/branches/new');
    await user.type(await screen.findByLabelText('Code'), 'ann');
    await user.click(screen.getByRole('button', { name: 'Create branch' }));
    await waitFor(() =>
      expect(screen.getByText(/Exactly three capital letters/)).toBeInTheDocument(),
    );
  });
});
