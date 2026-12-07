import { screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { systemApi } from '../features/system/api/systemApi';
import { authStore } from '../shared/auth';
import { renderRoutes } from '../test/renderWithProviders';
import { routes } from './routes';

describe('routes', () => {
  it('shows the 404 page for an unknown URL', () => {
    renderRoutes(routes, '/does-not-exist');
    expect(screen.getByRole('heading', { name: 'Page not found' })).toBeInTheDocument();
  });

  it('keeps /status and /login public', async () => {
    authStore.signOut();
    vi.spyOn(systemApi, 'getInfo').mockReturnValue(new Promise(() => {}));
    renderRoutes(routes, '/status');
    expect(await screen.findByRole('heading', { name: 'System status' })).toBeInTheDocument();
  });

  it('requires a session for the start page', async () => {
    authStore.signOut();
    const { router } = renderRoutes(routes, '/');
    await waitFor(() => expect(router.state.location.pathname).toBe('/login'));
    expect(screen.getByRole('heading', { name: 'Sign in' })).toBeInTheDocument();
  });
});
