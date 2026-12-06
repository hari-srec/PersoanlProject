import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { routes } from '../../../app/routes';
import { ApiError } from '../../../shared/lib/apiError';
import { renderRoutes } from '../../../test/renderWithProviders';
import { systemApi } from '../api/systemApi';

describe('StatusPage', () => {
  it('shows a loading message, then the backend information', async () => {
    vi.spyOn(systemApi, 'getInfo').mockResolvedValue({
      applicationName: 'bakeflow',
      version: '0.0.1-SNAPSHOT',
      serverTime: '2026-12-06T10:00:00Z',
    });

    renderRoutes(routes, '/status');

    expect(screen.getByRole('status')).toHaveTextContent('Checking the backend');
    expect(await screen.findByText('Backend reachable')).toBeInTheDocument();
    expect(screen.getByText('bakeflow')).toBeInTheDocument();
    expect(screen.getByText('0.0.1-SNAPSHOT')).toBeInTheDocument();
    expect(screen.getByText('06-12-2026 03:30:00 PM')).toBeInTheDocument();
  });

  it('shows the error code and trace ID when the backend call fails', async () => {
    vi.spyOn(systemApi, 'getInfo').mockRejectedValue(
      new ApiError({
        status: 0,
        code: 'NETWORK_ERROR',
        title: 'Network error',
        detail: 'The server could not be reached.',
        traceId: 'trace-123',
      }),
    );

    renderRoutes(routes, '/status');

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Backend unreachable');
    expect(alert).toHaveTextContent('NETWORK_ERROR');
    expect(alert).toHaveTextContent('trace-123');
  });

  it('checks again when the button is pressed', async () => {
    const getInfo = vi.spyOn(systemApi, 'getInfo').mockResolvedValue({
      applicationName: 'bakeflow',
      version: '1',
      serverTime: '2026-12-06T10:00:00Z',
    });
    renderRoutes(routes, '/status');
    await screen.findByText('Backend reachable');

    await userEvent.click(screen.getByRole('button', { name: /check again/i }));

    expect(getInfo).toHaveBeenCalledTimes(2);
  });
});
