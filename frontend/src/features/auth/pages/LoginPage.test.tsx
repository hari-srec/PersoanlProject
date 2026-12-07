import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeEach, describe, expect, it } from 'vitest';
import { routes } from '../../../app/routes';
import { authStore } from '../../../shared/auth';
import { staffProfile, tokenResponse } from '../../../test/msw/authFixtures';
import { server } from '../../../test/msw/server';
import { renderRoutes } from '../../../test/renderWithProviders';

const GENERIC =
  'Invalid username or password, or the account is temporarily locked. Try again later or contact your manager.';

async function fillAndSubmit(username: string, password: string) {
  const user = userEvent.setup();
  await user.type(screen.getByLabelText('Username'), username);
  await user.type(screen.getByLabelText('Password'), password);
  await user.click(screen.getByRole('button', { name: 'Sign in' }));
}

describe('LoginPage', () => {
  beforeEach(() => authStore.signOut());

  it('validates the fields before calling the server', async () => {
    renderRoutes(routes, '/login');
    await userEvent.setup().click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByText('Enter your username')).toBeInTheDocument();
    expect(screen.getByText('Enter your password')).toBeInTheDocument();
  });

  it('signs in, keeps the session in memory and goes to the return link', async () => {
    let body: unknown = null;
    server.use(
      http.post('*/api/v1/auth/staff/login', async ({ request }) => {
        body = await request.json();
        return HttpResponse.json(tokenResponse('fresh-token'));
      }),
    );
    const { router } = renderRoutes(routes, '/login?returnTo=%2F');

    await fillAndSubmit('karthik.tn', 'tray of warm buns at six');

    await waitFor(() => expect(router.state.location.pathname).toBe('/'));
    expect(body).toEqual({ username: 'karthik.tn', password: 'tray of warm buns at six' });
    expect(authStore.getAccessToken()).toBe('fresh-token');
    expect(
      await screen.findByRole('heading', { name: 'Welcome, Karthik Raman' }),
    ).toBeInTheDocument();
  });

  it('shows the server’s one generic message for any login failure', async () => {
    server.use(
      http.post('*/api/v1/auth/staff/login', () =>
        HttpResponse.json(
          {
            status: 401,
            code: 'AUTH_LOGIN_FAILED',
            title: 'Login failed',
            detail: GENERIC,
            errors: [],
          },
          { status: 401 },
        ),
      ),
    );
    renderRoutes(routes, '/login');

    await fillAndSubmit('karthik.tn', 'wrong');

    expect(await screen.findByRole('alert')).toHaveTextContent(GENERIC);
    expect(screen.queryByText(/not found|locked out/i)).not.toBeInTheDocument();
    expect(authStore.getState().status).toBe('signed-out');
  });

  it('sends a user who must change the password to the change-password page', async () => {
    server.use(
      http.post('*/api/v1/auth/staff/login', () =>
        HttpResponse.json(tokenResponse('t', staffProfile({ passwordChangeRequired: true }))),
      ),
    );
    const { router } = renderRoutes(routes, '/login');
    await fillAndSubmit('admin', 'warm bread at dawn');
    await waitFor(() => expect(router.state.location.pathname).toBe('/account/password'));
  });

  it('ignores return links that leave the app', async () => {
    server.use(http.post('*/api/v1/auth/staff/login', () => HttpResponse.json(tokenResponse('t'))));
    const { router } = renderRoutes(routes, '/login?returnTo=%2F%2Fevil.example');
    await fillAndSubmit('karthik.tn', 'tray of warm buns at six');
    await waitFor(() => expect(router.state.location.pathname).toBe('/'));
  });
});
