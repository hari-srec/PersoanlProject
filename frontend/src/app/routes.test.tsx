import { screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { systemApi } from '../features/system/api/systemApi';
import { renderRoutes } from '../test/renderWithProviders';
import { routes } from './routes';

describe('routes', () => {
  it('shows the 404 page for an unknown URL', () => {
    renderRoutes(routes, '/does-not-exist');
    expect(screen.getByRole('heading', { name: 'Page not found' })).toBeInTheDocument();
  });

  it('redirects / to /status', async () => {
    vi.spyOn(systemApi, 'getInfo').mockReturnValue(new Promise(() => {}));
    const { router } = renderRoutes(routes, '/');
    expect(await screen.findByRole('heading', { name: 'System status' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/status');
  });
});
