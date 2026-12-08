import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeEach, describe, expect, it } from 'vitest';
import { routes } from '../../../app/routes';
import { authStore } from '../../../shared/auth';
import { BRANCHES, orgAdmin, staff } from '../../../test/msw/adminFixtures';
import { session } from '../../../test/msw/authFixtures';
import { server } from '../../../test/msw/server';
import { renderRoutes } from '../../../test/renderWithProviders';

const PASSWORD = 'cardamom-rusk-tray-dawn-42';

describe('TemporaryPasswordDialog', () => {
  beforeEach(() => {
    authStore.setSession(session('t', orgAdmin()));
    server.use(
      http.get('*/api/v1/branches', () => HttpResponse.json(BRANCHES.filter((b) => b.active))),
      http.post('*/api/v1/staff', () =>
        HttpResponse.json(
          { staff: staff(), temporaryPassword: PASSWORD, expiresAt: '2026-12-11T05:00:00Z' },
          { status: 201 },
        ),
      ),
      http.get('*/api/v1/staff/21', () => HttpResponse.json(staff())),
      http.get('*/api/v1/staff/21/sessions', () => HttpResponse.json([])),
    );
  });

  it('shows the password once with a copy button, never in the URL, and forgets it on close', async () => {
    const user = userEvent.setup();
    const { router } = renderRoutes(routes, '/admin/staff/new');

    await user.type(await screen.findByLabelText('Username'), 'priya.an');
    await user.type(screen.getByLabelText('Full name'), 'Priya Kumar');
    await user.click(screen.getByRole('checkbox', { name: /T\. Nagar/ }));
    await user.click(screen.getByRole('button', { name: 'Create' }));

    expect(await screen.findByTestId('temporary-password')).toHaveTextContent(PASSWORD);
    expect(screen.getByText(/shown only once/)).toBeInTheDocument();
    expect(router.state.location.pathname + router.state.location.search).not.toContain(PASSWORD);

    await user.click(screen.getByRole('button', { name: 'Copy' }));
    expect(await navigator.clipboard.readText()).toBe(PASSWORD); // user-event's clipboard
    expect(await screen.findByRole('button', { name: 'Copied' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Done' }));
    await waitFor(() => expect(router.state.location.pathname).toBe('/admin/staff/21'));
    expect(screen.queryByText(PASSWORD)).not.toBeInTheDocument();
    expect(document.body.innerHTML).not.toContain(PASSWORD);
  });
});
