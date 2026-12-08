import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeEach, describe, expect, it } from 'vitest';
import { routes } from '../../../app/routes';
import { authStore } from '../../../shared/auth';
import { BRANCHES, problem } from '../../../test/msw/adminFixtures';
import { session } from '../../../test/msw/authFixtures';
import {
  adjustment,
  alerts,
  batch,
  hours,
  inventoryManager,
  inventoryStaff,
} from '../../../test/msw/inventoryFixtures';
import { server } from '../../../test/msw/server';
import { renderRoutes } from '../../../test/renderWithProviders';

const SUMMARY = {
  nearExpiry: 1,
  expired: 1,
  lowStock: 1,
  blocked: 0,
  pendingAdjustments: 1,
  total: 4,
};

beforeEach(() => {
  window.localStorage.clear();
  server.use(
    http.get('*/api/v1/branches', () => HttpResponse.json(BRANCHES.filter((b) => b.active))),
    http.get('*/api/v1/branches/:branchId/inventory/alerts/summary', () =>
      HttpResponse.json(SUMMARY),
    ),
  );
});

describe('AlertsPage and header badge', () => {
  it('shows every alert group, the badge count and the write-off link', async () => {
    authStore.setSession(
      session('t', inventoryStaff(['INVENTORY_ADJUSTMENT_RECORD', 'INVENTORY_EXPIRY_WRITE_OFF'])),
    );
    server.use(
      http.get('*/api/v1/branches/:branchId/inventory/alerts', () => HttpResponse.json(alerts())),
    );
    renderRoutes(routes, '/branch/stock/alerts');
    expect(
      await screen.findByRole('heading', { name: 'Expired, not written off (1)' }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole('heading', { name: 'Expiring within 4 hours (1)' }),
    ).toBeInTheDocument();
    expect(screen.getByText('Milk Bun – Single: 2 left (threshold 10)')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Write off expired stock' })).toHaveAttribute(
      'href',
      '/branch/stock/write-off',
    );
    expect(screen.getByRole('link', { name: 'See my pending adjustments' })).toBeInTheDocument();
    expect(await screen.findByRole('link', { name: 'Stock alerts: 4' })).toHaveAttribute(
      'href',
      '/branch/stock/alerts',
    );
  });
});

describe('AdjustmentFormPage', () => {
  beforeEach(() => {
    authStore.setSession(session('t', inventoryStaff(['INVENTORY_ADJUSTMENT_RECORD'])));
  });

  it('offers only reasons that fit the direction and reports a pending adjustment', async () => {
    let body: unknown = null;
    server.use(
      http.post('*/api/v1/branches/:branchId/inventory/adjustments', async ({ request }) => {
        body = await request.json();
        return HttpResponse.json(adjustment({ quantity: 8 }), { status: 201 });
      }),
    );
    const user = userEvent.setup();
    renderRoutes(routes, '/branch/stock/adjust?batchId=901');
    const reason = await screen.findByLabelText('Reason');
    expect(within(reason).queryByText('Found stock')).not.toBeInTheDocument();
    expect(within(reason).getByText('Quality hold')).toBeInTheDocument();
    await user.click(screen.getByLabelText('Increase'));
    expect(within(reason).getByText('Found stock')).toBeInTheDocument();
    expect(within(reason).queryByText('Quality hold')).not.toBeInTheDocument();
    await user.click(screen.getByLabelText('Decrease'));

    await user.type(screen.getByLabelText('Quantity (units)'), '8');
    await user.selectOptions(reason, 'COUNT_CORRECTION');
    await user.type(screen.getByLabelText('Comment'), 'shelf count 12');
    await user.click(screen.getByRole('button', { name: 'Record adjustment' }));
    expect(await screen.findByRole('status')).toHaveTextContent("waits for a manager's approval");
    expect(body).toEqual({
      batchId: 901,
      direction: 'DECREASE',
      quantity: 8,
      reason: 'COUNT_CORRECTION',
      comment: 'shelf count 12',
    });
  });

  it('validates the form and shows the stock error', async () => {
    server.use(
      http.post('*/api/v1/branches/:branchId/inventory/adjustments', () =>
        HttpResponse.json(
          problem(
            409,
            'INVENTORY_ADJUSTMENT_EXCEEDS_STOCK',
            'Batch TNG-261208-0001 has only 3 unit(s) available now.',
          ),
          { status: 409 },
        ),
      ),
    );
    const user = userEvent.setup();
    renderRoutes(routes, '/branch/stock/adjust?batchId=901');
    await user.click(await screen.findByRole('button', { name: 'Record adjustment' }));
    expect(await screen.findByText('Enter a whole number of units')).toBeInTheDocument();
    expect(screen.getByText('Choose a reason')).toBeInTheDocument();
    await user.type(screen.getByLabelText('Quantity (units)'), '5');
    await user.selectOptions(screen.getByLabelText('Reason'), 'COUNT_CORRECTION');
    await user.type(screen.getByLabelText('Comment'), 'recount');
    await user.click(screen.getByRole('button', { name: 'Record adjustment' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('only 3 unit(s) available');
  });
});

describe('AdjustmentsPage', () => {
  it('lets a manager approve or reject others but not their own, and never shows costs', async () => {
    authStore.setSession(session('t', inventoryManager()));
    const calls: string[] = [];
    server.use(
      http.get('*/api/v1/branches/:branchId/inventory/adjustments', () =>
        HttpResponse.json({
          content: [
            adjustment({ id: 1, requestedBy: 'STAFF:4' }),
            adjustment({ id: 2, requestedBy: 'STAFF:3', comment: 'mine' }),
            adjustment({ id: 3, requestedBy: 'STAFF:5', comment: 'third' }),
          ],
          page: { number: 0, size: 50, totalElements: 3, totalPages: 1 },
        }),
      ),
      http.post(
        '*/api/v1/branches/:branchId/inventory/adjustments/:id/:action',
        async ({ params, request }) => {
          calls.push(
            `${String(params.id)}:${String(params.action)}:${JSON.stringify(await request.json())}`,
          );
          return HttpResponse.json(adjustment({ id: Number(params.id), status: 'APPLIED' }));
        },
      ),
    );
    const user = userEvent.setup();
    renderRoutes(routes, '/branch/stock/adjustments');
    const table = await screen.findByRole('table', { name: /Stock adjustments/ });
    await within(table).findByText('third');
    const rows = within(table).getAllByRole('row');
    expect(within(rows[2]!).queryByRole('button', { name: 'Approve' })).not.toBeInTheDocument();
    expect(within(rows[2]!).getByRole('button', { name: 'Cancel' })).toBeInTheDocument();
    await user.click(within(rows[1]!).getByRole('button', { name: 'Approve' }));
    await waitFor(() => expect(calls[0]).toBe('1:approve:{"comment":null,"version":0}'));
    const reject = within(rows[3]!).getByRole('button', { name: 'Reject' });
    expect(reject).toBeDisabled();
    await user.type(within(rows[3]!).getByLabelText('Reason for rejecting'), 'no evidence');
    await user.click(reject);
    await waitFor(() => expect(calls[1]).toBe('3:reject:{"comment":"no evidence","version":0}'));
    expect(table.textContent).not.toMatch(/₹|unitCost|value/i);
  });
});

describe('WriteOffPage', () => {
  it('writes off the selected expired batches and confirms the quantities', async () => {
    authStore.setSession(session('t', inventoryStaff(['INVENTORY_EXPIRY_WRITE_OFF'])));
    let body: unknown = null;
    server.use(
      http.get('*/api/v1/branches/:branchId/inventory/alerts', () =>
        HttpResponse.json(
          alerts({
            expired: [
              batch({ id: 1, batchNumber: 'TNG-261207-0004', expired: true, expiresAt: hours(-2) }),
              batch({ id: 5, batchNumber: 'TNG-261207-0005', expired: true, expiresAt: hours(-3) }),
            ],
          }),
        ),
      ),
      http.post('*/api/v1/branches/:branchId/inventory/expiry-write-offs', async ({ request }) => {
        body = await request.json();
        return HttpResponse.json(
          [
            {
              id: 9,
              batchId: 5,
              batchNumber: 'TNG-261207-0005',
              variantId: 100,
              sku: 'CAKE-BF-500',
              productName: 'Black Forest Cake',
              variantName: '500 g',
              quantity: 8,
              createdAt: hours(0),
            },
          ],
          { status: 201 },
        );
      }),
    );
    const user = userEvent.setup();
    renderRoutes(routes, '/branch/stock/write-off');
    await user.click(await screen.findByLabelText(/TNG-261207-0004/));
    await user.click(screen.getByRole('button', { name: 'Write off 1 batch(es)' }));
    expect(await screen.findByRole('status')).toHaveTextContent(
      '8 × Black Forest Cake (TNG-261207-0005)',
    );
    expect(body).toEqual({ batchIds: [5] });
  });
});

describe('BatchListPage actions', () => {
  it('lets a manager block a batch with a reason and offers Adjust only on unexpired batches', async () => {
    authStore.setSession(session('t', inventoryManager()));
    let body: unknown = null;
    server.use(
      http.get('*/api/v1/branches/:branchId/inventory/variants/100/batches', () =>
        HttpResponse.json([
          batch({ id: 1, batchNumber: 'TNG-261207-0004', expired: true, expiresAt: hours(-2) }),
          batch({ id: 2, batchNumber: 'TNG-261208-0001', version: 3 }),
        ]),
      ),
      http.post('*/api/v1/branches/:branchId/inventory/batches/2/block', async ({ request }) => {
        body = await request.json();
        return HttpResponse.json(batch({ id: 2, status: 'BLOCKED' }));
      }),
    );
    const user = userEvent.setup();
    renderRoutes(routes, '/branch/stock/variants/100');
    const table = await screen.findByRole('table', { name: /earliest expiry first/ });
    await waitFor(() =>
      expect(within(table).getAllByRole('link', { name: 'Adjust' })).toHaveLength(1),
    );
    await user.type(screen.getByLabelText('Reason to block TNG-261208-0001'), 'cream looked off');
    await user.click(within(table).getAllByRole('button', { name: 'Block' })[1]!);
    await waitFor(() => expect(body).toEqual({ reason: 'cream looked off', version: 3 }));
  });
});
