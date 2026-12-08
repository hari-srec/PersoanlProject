import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeEach, describe, expect, it } from 'vitest';
import { routes } from '../../../app/routes';
import { authStore } from '../../../shared/auth';
import { BRANCHES, problem } from '../../../test/msw/adminFixtures';
import { session } from '../../../test/msw/authFixtures';
import { catalogItem, catalogStaff } from '../../../test/msw/catalogFixtures';
import {
  batch,
  hours,
  inventoryStaff,
  movement,
  stockSummary,
} from '../../../test/msw/inventoryFixtures';
import { server } from '../../../test/msw/server';
import { renderRoutes } from '../../../test/renderWithProviders';

beforeEach(() => {
  window.localStorage.clear();
  server.use(
    http.get('*/api/v1/branches', () => HttpResponse.json(BRANCHES.filter((b) => b.active))),
  );
});

describe('StockOverviewPage', () => {
  it('shows stock per variant, the expiring list with expiry badges and the receive button', async () => {
    authStore.setSession(session('t', inventoryStaff()));
    server.use(
      http.get('*/api/v1/branches/:branchId/inventory/stock', () =>
        HttpResponse.json([stockSummary()]),
      ),
      http.get('*/api/v1/branches/:branchId/inventory/expiring', ({ request }) => {
        expect(new URL(request.url).searchParams.get('withinHours')).toBe('24');
        return HttpResponse.json([
          batch({ id: 1, batchNumber: 'TNG-261207-0004', expired: true, expiresAt: hours(-2) }),
          batch({ id: 2, batchNumber: 'TNG-261208-0002', expiresAt: hours(1) }),
        ]);
      }),
    );
    renderRoutes(routes, '/branch/stock');
    const table = await screen.findByRole('table', { name: 'Stock per product' });
    const row = await within(table).findByRole('row', { name: /Black Forest Cake/ });
    expect(
      within(row)
        .getAllByRole('cell')
        .map((c) => c.textContent),
    ).toEqual(expect.arrayContaining(['12', '8', '1', '3']));
    expect(await screen.findByText(/^Expired \d/)).toBeInTheDocument();
    expect(screen.getByText(/Expires soon/)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Receive stock' })).toHaveAttribute(
      'href',
      '/branch/stock/receive',
    );
  });

  it('hides the receive button without the receive permission', async () => {
    authStore.setSession(session('t', inventoryStaff([])));
    server.use(
      http.get('*/api/v1/branches/:branchId/inventory/stock', () => HttpResponse.json([])),
      http.get('*/api/v1/branches/:branchId/inventory/expiring', () => HttpResponse.json([])),
    );
    renderRoutes(routes, '/branch/stock');
    expect(await screen.findByText('No stock yet.')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Receive stock' })).not.toBeInTheDocument();
  });

  it('refuses the stock screens without the inventory permission', async () => {
    authStore.setSession(session('t', catalogStaff()));
    renderRoutes(routes, '/branch/stock');
    expect(await screen.findByRole('alert')).toHaveTextContent('You do not have access');
  });
});

describe('ReceiveStockPage', () => {
  beforeEach(() => {
    authStore.setSession(session('t', inventoryStaff()));
    server.use(
      http.get('*/api/v1/branches/:branchId/catalog', () =>
        HttpResponse.json([
          catalogItem({ availablePos: true, defaultShelfLifeHours: 48 }),
          catalogItem({ variantId: 101, sku: 'CAKE-PA-500', productName: 'Pineapple Cake' }),
        ]),
      ),
    );
  });

  it('offers only switched-on variants, suggests the expiry and sends IST times as UTC', async () => {
    let body: Record<string, unknown> | null = null;
    server.use(
      http.post('*/api/v1/branches/:branchId/inventory/receipts', async ({ request }) => {
        body = (await request.json()) as Record<string, unknown>;
        return HttpResponse.json(batch({ batchNumber: 'TNG-261208-0003' }), { status: 201 });
      }),
    );
    const user = userEvent.setup();
    renderRoutes(routes, '/branch/stock/receive');
    const select = await screen.findByLabelText('Product');
    await waitFor(() => expect(within(select).getAllByRole('option')).toHaveLength(2));
    expect(within(select).queryByText(/Pineapple/)).not.toBeInTheDocument();
    await user.selectOptions(select, '100');
    await user.type(screen.getByLabelText('Quantity (units)'), '24');
    const made = screen.getByLabelText('Made at (IST)');
    await user.clear(made);
    await user.type(made, '2026-12-08T07:00');
    expect(screen.getByText(/made \+ 48 h shelf life/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Receive stock' }));

    expect(await screen.findByRole('status')).toHaveTextContent('Batch TNG-261208-0003 received');
    expect(body).toEqual({
      variantId: 100,
      quantity: 24,
      manufacturedAt: '2026-12-08T01:30:00.000Z',
      expiresAt: null,
      supplierLot: null,
    });
  });

  it('validates the form and shows server rule violations', async () => {
    server.use(
      http.post('*/api/v1/branches/:branchId/inventory/receipts', () =>
        HttpResponse.json(
          problem(
            422,
            'INVENTORY_MANUFACTURED_AT_OUT_OF_RANGE',
            'The manufactured time must not be in the future or more than 180 days ago.',
          ),
          { status: 422 },
        ),
      ),
    );
    const user = userEvent.setup();
    renderRoutes(routes, '/branch/stock/receive');
    await user.click(await screen.findByRole('button', { name: 'Receive stock' }));
    expect(await screen.findByText('Choose a product')).toBeInTheDocument();
    expect(screen.getByText('Enter a whole number of units')).toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText('Product'), '100');
    await user.type(screen.getByLabelText('Quantity (units)'), '5');
    await user.click(screen.getByRole('button', { name: 'Receive stock' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('180 days');
  });
});

describe('BatchListPage', () => {
  it('lists batches in server (FEFO) order and asks for sold-out batches on request', async () => {
    authStore.setSession(session('t', inventoryStaff()));
    const requested: string[] = [];
    server.use(
      http.get('*/api/v1/branches/:branchId/inventory/variants/100/batches', ({ request }) => {
        const includeClosed = new URL(request.url).searchParams.get('includeClosed') ?? '';
        requested.push(includeClosed);
        return HttpResponse.json([
          batch({ id: 1, batchNumber: 'TNG-261207-0004', expired: true, expiresAt: hours(-2) }),
          batch({ id: 2, batchNumber: 'TNG-261208-0001' }),
          ...(includeClosed === 'true'
            ? [batch({ id: 3, batchNumber: 'TNG-261206-0001', status: 'DEPLETED' as const })]
            : []),
        ]);
      }),
    );
    const user = userEvent.setup();
    renderRoutes(routes, '/branch/stock/variants/100');
    const table = await screen.findByRole('table', { name: /earliest expiry first/ });
    await waitFor(() =>
      expect(
        within(table)
          .getAllByRole('link')
          .map((l) => l.textContent),
      ).toEqual(['TNG-261207-0004', 'TNG-261208-0001']),
    );
    expect(within(table).getByText(/Expired/)).toBeInTheDocument();
    await user.click(screen.getByLabelText('Show sold-out batches'));
    expect(await within(table).findByText('sold out')).toBeInTheDocument();
    expect(requested).toEqual(['false', 'true']);
  });
});

describe('MovementHistoryPage', () => {
  it('filters by batch from the URL, by type from the select, and pages', async () => {
    authStore.setSession(session('t', inventoryStaff()));
    const urls: URLSearchParams[] = [];
    server.use(
      http.get('*/api/v1/branches/:branchId/inventory/movements', ({ request }) => {
        const params = new URL(request.url).searchParams;
        urls.push(params);
        return HttpResponse.json({
          content: [
            movement({
              id: 2,
              type: 'SALE_OUT',
              availableDelta: -2,
              quantity: 2,
              availableAfter: 8,
            }),
            movement(),
          ],
          page: { number: Number(params.get('page')), size: 50, totalElements: 120, totalPages: 3 },
        });
      }),
    );
    const user = userEvent.setup();
    renderRoutes(routes, '/branch/stock/movements?batchId=901');
    expect(await screen.findByText('Sold at counter')).toBeInTheDocument();
    expect(urls[0]?.get('batchId')).toBe('901');

    await user.selectOptions(screen.getByLabelText('Type'), 'SALE_OUT');
    await waitFor(() => expect(urls.at(-1)?.get('type')).toBe('SALE_OUT'));
    await user.click(screen.getByRole('button', { name: 'Older' }));
    await waitFor(() => expect(urls.at(-1)?.get('page')).toBe('1'));
    expect(await screen.findByText('Page 2 of 3')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Show all batches' }));
    await waitFor(() => expect(urls.at(-1)?.get('batchId')).toBeNull());
  });
});
