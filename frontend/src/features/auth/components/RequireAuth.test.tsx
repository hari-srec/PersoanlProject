import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { routes } from '../../../app/routes';
import { authStore } from '../../../shared/auth';
import { session } from '../../../test/msw/authFixtures';
import { server } from '../../../test/msw/server';
import { renderRoutes } from '../../../test/renderWithProviders';

describe('protected routes', () => {
  it('waits while the session is being checked', () => {
    authStore.reset();
    renderRoutes(routes, '/');
    expect(screen.getByRole('status')).toHaveTextContent('Checking your session…');
  });

  it('sends signed-out users to the login page with a return link', async () => {
    authStore.signOut();
    const { router } = renderRoutes(routes, '/account/password?x=1');
    await waitFor(() => expect(router.state.location.pathname).toBe('/login'));
    expect(router.state.location.search).toBe('?returnTo=%2Faccount%2Fpassword%3Fx%3D1');
  });

  it('shows the page and the signed-in user with name and role in the header', async () => {
    authStore.setSession(session('t'));
    renderRoutes(routes, '/');
    expect(
      await screen.findByRole('heading', { name: 'Welcome, Karthik Raman' }),
    ).toBeInTheDocument();
    expect(screen.getByText('Karthik Raman')).toBeInTheDocument();
    expect(screen.getByText('Branch manager')).toBeInTheDocument();
  });

  it('Sign out clears the session even when the logout request fails, and shows the login page', async () => {
    authStore.setSession(session('t'));
    server.use(http.post('*/api/v1/auth/staff/logout', () => HttpResponse.error()));
    const { router } = renderRoutes(routes, '/');

    await userEvent.setup().click(await screen.findByRole('button', { name: 'Sign out' }));

    await waitFor(() => expect(router.state.location.pathname).toBe('/login'));
    expect(authStore.getState()).toEqual({ status: 'signed-out', session: null });
  });
});
