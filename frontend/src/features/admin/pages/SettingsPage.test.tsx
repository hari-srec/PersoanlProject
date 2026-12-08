import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeEach, describe, expect, it } from 'vitest';
import { routes } from '../../../app/routes';
import { authStore } from '../../../shared/auth';
import { BRANCHES, orgAdmin, problem, settings } from '../../../test/msw/adminFixtures';
import { session } from '../../../test/msw/authFixtures';
import { server } from '../../../test/msw/server';
import { renderRoutes } from '../../../test/renderWithProviders';

describe('SettingsPage', () => {
  beforeEach(() => {
    authStore.setSession(session('t', orgAdmin()));
    server.use(
      http.get('*/api/v1/branches', () => HttpResponse.json(BRANCHES.filter((b) => b.active))),
    );
  });

  it('shows the refund percent only for a partial refund and sends it', async () => {
    let body: Record<string, unknown> | null = null;
    server.use(
      http.get('*/api/v1/organization/settings', () => HttpResponse.json(settings())),
      http.put('*/api/v1/organization/settings', async ({ request }) => {
        body = (await request.json()) as Record<string, unknown>;
        return HttpResponse.json(
          settings({
            noShowRefundPolicy: 'PARTIAL_REFUND',
            noShowRefundPercent: '50.00',
            version: 1,
          }),
        );
      }),
    );
    const user = userEvent.setup();
    renderRoutes(routes, '/admin/settings');
    const policy = await screen.findByLabelText(/not collected/);
    expect(screen.queryByLabelText('Refund percent')).not.toBeInTheDocument();

    await user.selectOptions(policy, 'PARTIAL_REFUND');
    const percent = await screen.findByLabelText('Refund percent');
    await user.click(screen.getByRole('button', { name: 'Save settings' }));
    expect(await screen.findByText('Between 0 and 100 (exclusive)')).toBeInTheDocument();

    await user.type(percent, '50');
    await user.click(screen.getByRole('button', { name: 'Save settings' }));
    await waitFor(() =>
      expect(body).toMatchObject({
        noShowRefundPolicy: 'PARTIAL_REFUND',
        noShowRefundPercent: '50',
        version: 0,
      }),
    );
  });

  it('offers a reload after a stale version conflict', async () => {
    let reads = 0;
    server.use(
      http.get('*/api/v1/organization/settings', () => {
        reads += 1;
        return HttpResponse.json(settings({ version: reads - 1 }));
      }),
      http.put('*/api/v1/organization/settings', () =>
        HttpResponse.json(
          problem(
            409,
            'SHARED_CONFLICT',
            'Someone else changed this record. Reload and try again.',
          ),
          { status: 409 },
        ),
      ),
    );
    const user = userEvent.setup();
    renderRoutes(routes, '/admin/settings');
    await user.click(await screen.findByRole('button', { name: 'Save settings' }));
    expect(await screen.findByText(/Someone else changed this/)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Reload' }));
    await waitFor(() => expect(reads).toBe(2));
    await waitFor(() =>
      expect(screen.queryByText(/Someone else changed this/)).not.toBeInTheDocument(),
    );
  });
});
