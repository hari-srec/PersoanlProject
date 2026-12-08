import type { ReactNode } from 'react';
import { Route, Routes } from 'react-router';
import { useAuthState } from '../auth';
import { INVENTORY } from '../inventory/permissions';
import { AdjustmentFormPage } from '../inventory/pages/AdjustmentFormPage';
import { AdjustmentsPage } from '../inventory/pages/AdjustmentsPage';
import { AlertsPage } from '../inventory/pages/AlertsPage';
import { BatchListPage } from '../inventory/pages/BatchListPage';
import { MovementHistoryPage } from '../inventory/pages/MovementHistoryPage';
import { ReceiveStockPage } from '../inventory/pages/ReceiveStockPage';
import { StockOverviewPage } from '../inventory/pages/StockOverviewPage';
import { WriteOffPage } from '../inventory/pages/WriteOffPage';
import { BranchCatalogPage } from './pages/BranchCatalogPage';
import { CATALOG } from './permissions';

function Denied() {
  return (
    <p role="alert" className="bg-berry-50 text-berry-600 rounded-md p-3 text-sm">
      You do not have access to this page.
    </p>
  );
}

/**
 * The branch area (ADR-026), loaded lazily: screens for the current branch chosen in the header. 3.3 adds the branch
 * catalog, 3.4 the stock screens, 3.6 alerts, adjustments and write-offs; POS follows in 3.8. Each route checks its own permission (cosmetic: the server
 * decides).
 */
export function BranchArea() {
  const { session } = useAuthState();
  const permissions = session?.user.permissions ?? [];
  const guard = (permission: string, page: ReactNode) =>
    permissions.includes(permission) ? page : <Denied />;
  return (
    <Routes>
      <Route path="catalog" element={guard(CATALOG.availabilityView, <BranchCatalogPage />)} />
      <Route path="stock" element={guard(INVENTORY.batchView, <StockOverviewPage />)} />
      <Route path="stock/receive" element={guard(INVENTORY.stockReceive, <ReceiveStockPage />)} />
      <Route
        path="stock/variants/:variantId"
        element={guard(INVENTORY.batchView, <BatchListPage />)}
      />
      <Route path="stock/movements" element={guard(INVENTORY.batchView, <MovementHistoryPage />)} />
      <Route path="stock/alerts" element={guard(INVENTORY.batchView, <AlertsPage />)} />
      <Route
        path="stock/adjust"
        element={guard(INVENTORY.adjustmentRecord, <AdjustmentFormPage />)}
      />
      <Route
        path="stock/adjustments"
        element={guard(INVENTORY.adjustmentRecord, <AdjustmentsPage />)}
      />
      <Route path="stock/write-off" element={guard(INVENTORY.expiryWriteOff, <WriteOffPage />)} />
      <Route path="*" element={<p>Page not found.</p>} />
    </Routes>
  );
}
