import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeEach, describe, expect, it } from 'vitest';
import { routes } from '../../../app/routes';
import { authStore } from '../../../shared/auth';
import { BRANCHES, problem } from '../../../test/msw/adminFixtures';
import { session } from '../../../test/msw/authFixtures';
import {
  catalogAdmin,
  catalogEditorWithoutCosts,
  catalogItem,
  catalogManager,
  catalogStaff,
  category,
  price,
  product,
} from '../../../test/msw/catalogFixtures';
import { server } from '../../../test/msw/server';
import { renderRoutes } from '../../../test/renderWithProviders';

function serveBranches() {
  server.use(
    http.get('*/api/v1/branches', () => HttpResponse.json(BRANCHES.filter((b) => b.active))),
  );
}

function serveProduct(costs: unknown[] | null = []) {
  server.use(
    http.get('*/api/v1/products/10', () => HttpResponse.json(product())),
    http.get('*/api/v1/categories', () => HttpResponse.json([category(1, 'Cakes', 0)])),
    http.get('*/api/v1/hsn-codes', () => HttpResponse.json([])),
    http.get('*/api/v1/variants/100/prices', () =>
      HttpResponse.json([
        price(2, '480.00', 'SCHEDULED', '2026-12-20T03:30:00Z'),
        price(1, '450.00', 'CURRENT', '2026-12-01T00:00:00Z', '2026-12-20T03:30:00Z'),
      ]),
    ),
  );
  if (costs !== null) {
    server.use(http.get('*/api/v1/variants/100/costs', () => HttpResponse.json(costs)));
  }
}

describe('CategoriesPage', () => {
  beforeEach(() => {
    authStore.setSession(session('t', catalogAdmin()));
    serveBranches();
  });

  it('moves a category and sends the complete new order', async () => {
    let body: unknown = null;
    server.use(
      http.get('*/api/v1/categories', () =>
        HttpResponse.json([
          category(1, 'Cakes', 0),
          category(2, 'Breads', 1),
          category(3, 'Cookies', 2),
        ]),
      ),
      http.put('*/api/v1/categories/order', async ({ request }) => {
        body = await request.json();
        return HttpResponse.json([]);
      }),
    );
    renderRoutes(routes, '/admin/catalog/categories');
    await userEvent.setup().click(await screen.findByRole('button', { name: 'Move Breads up' }));
    await waitFor(() => expect(body).toEqual({ categoryIds: [2, 1, 3] }));
  });
});

describe('ProductDetailPage', () => {
  beforeEach(() => serveBranches());

  it('never requests or shows costs without the cost permission', async () => {
    authStore.setSession(session('t', catalogEditorWithoutCosts()));
    serveProduct(null); // a costs request would hit no handler and fail the test
    renderRoutes(routes, '/admin/catalog/products/10');
    expect(await screen.findByRole('heading', { name: 'Black Forest Cake' })).toBeInTheDocument();
    expect(await screen.findByText('₹480.00')).toBeInTheDocument();
    expect(screen.queryByText(/standard cost/i)).not.toBeInTheDocument();
  });

  it('shows costs to the cost role and schedules a price from an IST time', async () => {
    authStore.setSession(session('t', catalogAdmin()));
    serveProduct([price(9, '210.00', 'CURRENT', '2026-12-01T00:00:00Z')]);
    let body: unknown = null;
    server.use(
      http.post('*/api/v1/variants/100/prices', async ({ request }) => {
        body = await request.json();
        return HttpResponse.json(price(3, '500.00', 'SCHEDULED', '2026-12-25T03:30:00Z'), {
          status: 201,
        });
      }),
    );
    const user = userEvent.setup();
    renderRoutes(routes, '/admin/catalog/products/10');
    expect(await screen.findByText('₹210.00')).toBeInTheDocument();

    await user.type(screen.getByLabelText('New price'), '500.00');
    await user.type(screen.getByLabelText('Price effective from'), '2026-12-25T09:00');
    await user.click(screen.getByRole('button', { name: 'Schedule' }));
    await waitFor(() =>
      expect(body).toEqual({ amount: '500.00', effectiveFrom: '2026-12-25T03:30:00.000Z' }),
    );
  });

  it('cancels only the latest scheduled price', async () => {
    authStore.setSession(session('t', catalogAdmin()));
    serveProduct([]);
    let cancelled: string | null = null;
    server.use(
      http.delete('*/api/v1/variants/100/prices/:priceId', ({ params }) => {
        cancelled = String(params.priceId);
        return new HttpResponse(null, { status: 204 });
      }),
    );
    renderRoutes(routes, '/admin/catalog/products/10');
    const cancelButtons = await screen.findAllByRole('button', { name: 'Cancel' });
    expect(cancelButtons).toHaveLength(1);
    await userEvent.setup().click(cancelButtons[0]!);
    await waitFor(() => expect(cancelled).toBe('2'));
  });
});

describe('BranchCatalogPage', () => {
  beforeEach(() => {
    window.localStorage.clear();
    serveBranches();
  });

  it('lets a manager switch a variant on with the row version and shows the not-sellable message', async () => {
    authStore.setSession(session('t', catalogManager()));
    const bodies: unknown[] = [];
    server.use(
      http.get('*/api/v1/branches/:branchId/catalog', () =>
        HttpResponse.json([
          catalogItem(),
          catalogItem({ variantId: 101, sku: 'CAKE-PA-500', sellable: false, currentPrice: null }),
        ]),
      ),
      http.put(
        '*/api/v1/branches/:branchId/catalog/variants/:variantId',
        async ({ request, params }) => {
          bodies.push(await request.json());
          if (params.variantId === '101') {
            return HttpResponse.json(
              problem(
                409,
                'CATALOG_VARIANT_NOT_SELLABLE',
                'Variant CAKE-PA-500 needs a current price and a current GST rate before it can be sold.',
              ),
              { status: 409 },
            );
          }
          return HttpResponse.json(catalogItem({ availablePos: true, version: 0 }));
        },
      ),
    );
    const user = userEvent.setup();
    renderRoutes(routes, '/branch/catalog');
    await user.click(await screen.findByLabelText('CAKE-BF-500 at the counter'));
    await waitFor(() =>
      expect(bodies[0]).toEqual({
        availablePos: true,
        availableOnline: false,
        lowStockThreshold: 0,
        version: null,
      }),
    );
    await user.click(screen.getByLabelText('CAKE-PA-500 at the counter'));
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'needs a current price and a current GST rate',
    );
  });

  it('is read-only for branch staff', async () => {
    authStore.setSession(session('t', catalogStaff()));
    server.use(
      http.get('*/api/v1/branches/:branchId/catalog', () =>
        HttpResponse.json([catalogItem({ availablePos: true })]),
      ),
    );
    renderRoutes(routes, '/branch/catalog');
    const checkbox = await screen.findByLabelText('CAKE-BF-500 at the counter');
    expect(checkbox).toBeChecked();
    expect(checkbox).toBeDisabled();
  });
});

describe('TaxPage', () => {
  beforeEach(() => {
    authStore.setSession(session('t', catalogAdmin()));
    serveBranches();
  });

  it('schedules a rate for a date and shows the back-dating error', async () => {
    let body: unknown = null;
    server.use(
      http.get('*/api/v1/hsn-codes', () =>
        HttpResponse.json([
          {
            id: 5,
            code: '9901',
            description: 'Bakery goods',
            currentRate: {
              id: 1,
              rate: '5.00',
              effectiveFrom: '2026-12-01',
              effectiveTo: null,
              status: 'CURRENT',
            },
            rates: [
              {
                id: 1,
                rate: '5.00',
                effectiveFrom: '2026-12-01',
                effectiveTo: null,
                status: 'CURRENT',
              },
            ],
            version: 0,
          },
        ]),
      ),
      http.post('*/api/v1/hsn-codes/5/gst-rates', async ({ request }) => {
        body = await request.json();
        return HttpResponse.json(
          problem(
            422,
            'CATALOG_EFFECTIVE_DATE_IN_PAST',
            'The change cannot take effect in the past; choose now or a later time.',
          ),
          { status: 422 },
        );
      }),
    );
    const user = userEvent.setup();
    renderRoutes(routes, '/admin/catalog/tax');
    const section = (await screen.findByText(/9901 – Bakery goods/)).closest('div')!;
    await user.type(within(section).getByLabelText('New rate for 9901'), '12.00');
    await user.type(within(section).getByLabelText('Rate start for 9901'), '2027-04-01');
    await user.click(within(section).getByRole('button', { name: 'Schedule rate' }));
    await waitFor(() => expect(body).toEqual({ rate: '12.00', effectiveFrom: '2027-04-01' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('cannot take effect in the past');
  });
});

describe('branch area', () => {
  it('is a lazy route', () => {
    const shell = routes[0]!.children!.find((r) => r.children?.some((c) => c.path === 'branch/*'))!;
    expect(shell.children!.find((c) => c.path === 'branch/*')!.lazy).toBeTypeOf('function');
  });
});
