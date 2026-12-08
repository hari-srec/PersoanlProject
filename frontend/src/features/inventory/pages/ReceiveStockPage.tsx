import { zodResolver } from '@hookform/resolvers/zod';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { useForm, useWatch } from 'react-hook-form';
import { Link } from 'react-router';
import { useCurrentBranch } from '../../branches';
import { ErrorNotice, Field, PageTitle, buttonClass } from '../../admin/components/ui';
import { catalogApi } from '../../catalog/api/catalogApi';
import { catalogKeys } from '../../catalog/api/catalogKeys';
import { istLocalToInstant } from '../../catalog/time';
import type { BranchCatalogItem } from '../../catalog/types';
import { toApiError, type ApiError } from '../../../shared/lib/apiError';
import { inventoryApi } from '../api/inventoryApi';
import { inventoryKeys } from '../api/inventoryKeys';
import { receiptSchema, type ReceiptForm } from '../schemas';
import { formatIst, istNowLocal } from '../time';
import type { Batch } from '../types';

/**
 * Receive stock into a new batch at the current branch (FR-BR-05). Only variants switched on at the branch are
 * offered. Times are entered in IST; the expiry may be left empty, then the server uses the suggestion
 * (manufactured time + the product's shelf life).
 */
export function ReceiveStockPage() {
  const { branch } = useCurrentBranch();
  const branchId = branch?.id ?? 0;
  const queryClient = useQueryClient();
  const [error, setError] = useState<ApiError | null>(null);
  const [created, setCreated] = useState<Batch | null>(null);
  const catalog = useQuery<BranchCatalogItem[], ApiError>({
    queryKey: catalogKeys.branchCatalog(branchId),
    queryFn: () => catalogApi.branchCatalog(branchId),
    enabled: branch !== null,
  });
  const {
    register,
    handleSubmit,
    control,
    reset,
    formState: { errors, isSubmitting },
  } = useForm<ReceiptForm>({
    resolver: zodResolver(receiptSchema),
    defaultValues: {
      variantId: '',
      quantity: '',
      manufacturedAt: istNowLocal(),
      expiresAt: '',
      supplierLot: '',
    },
  });
  const [variantId, manufacturedAt] = useWatch({ control, name: ['variantId', 'manufacturedAt'] });

  if (!branch) {
    return <p role="status">Choose a branch in the header to receive stock.</p>;
  }

  const stocked = (catalog.data ?? []).filter((i) => i.availablePos || i.availableOnline);
  const selected = stocked.find((i) => String(i.variantId) === variantId);
  const manufactured = istLocalToInstant(manufacturedAt);
  const suggestion =
    selected && manufactured
      ? new Date(
          new Date(manufactured).getTime() + selected.defaultShelfLifeHours * 3_600_000,
        ).toISOString()
      : null;

  const onSubmit = async (values: ReceiptForm) => {
    setError(null);
    setCreated(null);
    try {
      const batch = await inventoryApi.receive(branch.id, {
        variantId: Number(values.variantId),
        quantity: Number(values.quantity),
        manufacturedAt: istLocalToInstant(values.manufacturedAt) ?? '',
        expiresAt: istLocalToInstant(values.expiresAt),
        supplierLot: values.supplierLot || null,
      });
      setCreated(batch);
      reset({ ...values, quantity: '', expiresAt: '', supplierLot: '' });
      await queryClient.invalidateQueries({ queryKey: inventoryKeys.branch(branch.id) });
    } catch (e) {
      setError(toApiError(e));
    }
  };

  return (
    <section className="mx-auto max-w-lg space-y-4">
      <PageTitle>Receive stock at {branch.name}</PageTitle>
      <Link to="/branch/stock" className="text-crust-600 text-sm hover:underline">
        ← Stock overview
      </Link>
      {created && (
        <p role="status" className="rounded-md bg-emerald-50 p-3 text-sm text-emerald-800">
          Batch {created.batchNumber} received: {created.quantities.received} ×{' '}
          {created.productName} – {created.variantName}, expires {formatIst(created.expiresAt)}.{' '}
          <Link
            to={`/branch/stock/variants/${created.variantId}`}
            className="font-medium underline"
          >
            View batches
          </Link>
        </p>
      )}
      <ErrorNotice error={error ?? catalog.error} />
      <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-4">
        <div>
          <label htmlFor="variantId" className="text-cocoa-900 block text-sm font-medium">
            Product
          </label>
          <select
            id="variantId"
            className="border-crust-400 mt-1 w-full rounded-md border px-3 py-2"
            aria-invalid={errors.variantId ? true : undefined}
            {...register('variantId')}
          >
            <option value="">Choose a product…</option>
            {stocked.map((i) => (
              <option key={i.variantId} value={String(i.variantId)}>
                {i.productName} – {i.variantName} ({i.sku})
              </option>
            ))}
          </select>
          {errors.variantId && (
            <p className="text-berry-600 mt-1 text-sm">{errors.variantId.message}</p>
          )}
          {catalog.data && stocked.length === 0 && (
            <p className="text-cocoa-700 mt-1 text-sm">
              No products are switched on at this branch yet (branch catalog).
            </p>
          )}
        </div>
        <Field
          label="Quantity (units)"
          inputMode="numeric"
          error={errors.quantity?.message}
          {...register('quantity')}
        />
        <Field
          label="Made at (IST)"
          type="datetime-local"
          error={errors.manufacturedAt?.message}
          {...register('manufacturedAt')}
        />
        <div>
          <Field
            label="Expires at (IST, optional)"
            type="datetime-local"
            error={errors.expiresAt?.message}
            {...register('expiresAt')}
          />
          <p className="text-cocoa-700 mt-1 text-sm">
            {suggestion && selected
              ? `Leave empty to use ${formatIst(suggestion)} (made + ${selected.defaultShelfLifeHours} h shelf life).`
              : 'Leave empty to use the product’s shelf life.'}
          </p>
        </div>
        <Field
          label="Supplier lot (optional)"
          error={errors.supplierLot?.message}
          {...register('supplierLot')}
        />
        <button type="submit" className={buttonClass} disabled={isSubmitting}>
          {isSubmitting ? 'Saving…' : 'Receive stock'}
        </button>
      </form>
    </section>
  );
}
