import { zodResolver } from '@hookform/resolvers/zod';
import { useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { useForm, useWatch } from 'react-hook-form';
import { Link, useSearchParams } from 'react-router';
import { z } from 'zod';
import { useCurrentBranch } from '../../branches';
import { ErrorNotice, Field, PageTitle, buttonClass } from '../../admin/components/ui';
import { toApiError, type ApiError } from '../../../shared/lib/apiError';
import { inventoryApi } from '../api/inventoryApi';
import { inventoryKeys } from '../api/inventoryKeys';
import {
  REASONS,
  type Adjustment,
  type AdjustmentDirection,
  type AdjustmentReason,
} from '../types';

const schema = z.object({
  direction: z.enum(['INCREASE', 'DECREASE']),
  quantity: z
    .string()
    .regex(/^[1-9][0-9]{0,4}$/, 'Enter a whole number of units')
    .refine((v) => Number(v) <= 10_000, 'At most 10000 units'),
  reason: z.string().min(1, 'Choose a reason'),
  comment: z.string().trim().min(3, 'Explain the correction (at least 3 characters)').max(500),
});
type AdjustmentForm = z.infer<typeof schema>;

/**
 * Request a stock adjustment of one batch (FR-BR-11, ADR-066). Small corrections apply at once; larger ones wait for
 * a manager. Costs are never shown.
 */
export function AdjustmentFormPage() {
  const batchId = Number(useSearchParams()[0].get('batchId'));
  const { branch } = useCurrentBranch();
  const queryClient = useQueryClient();
  const [error, setError] = useState<ApiError | null>(null);
  const [result, setResult] = useState<Adjustment | null>(null);
  const {
    register,
    handleSubmit,
    control,
    reset,
    formState: { errors, isSubmitting },
  } = useForm<AdjustmentForm>({
    resolver: zodResolver(schema),
    defaultValues: { direction: 'DECREASE', quantity: '', reason: '', comment: '' },
  });
  const direction = useWatch({ control, name: 'direction' }) as AdjustmentDirection;

  if (!branch) {
    return <p role="status">Choose a branch in the header first.</p>;
  }
  if (!Number.isInteger(batchId) || batchId <= 0) {
    return <p role="alert">Open this page from a batch (Stock → product → Adjust).</p>;
  }

  const onSubmit = async (values: AdjustmentForm) => {
    setError(null);
    setResult(null);
    try {
      const adjustment = await inventoryApi.adjust(branch.id, {
        batchId,
        direction: values.direction,
        quantity: Number(values.quantity),
        reason: values.reason as AdjustmentReason,
        comment: values.comment.trim(),
      });
      setResult(adjustment);
      reset({ direction: values.direction, quantity: '', reason: '', comment: '' });
      await queryClient.invalidateQueries({ queryKey: inventoryKeys.branch(branch.id) });
    } catch (e) {
      setError(toApiError(e));
    }
  };

  const reasons = (Object.keys(REASONS) as AdjustmentReason[]).filter((r) =>
    REASONS[r].directions.includes(direction),
  );

  return (
    <section className="mx-auto max-w-lg space-y-4">
      <PageTitle>Adjust stock</PageTitle>
      <Link to="/branch/stock/adjustments" className="text-crust-600 text-sm hover:underline">
        My adjustments
      </Link>
      {result && (
        <p role="status" className="rounded-md bg-emerald-50 p-3 text-sm text-emerald-800">
          {result.status === 'APPLIED'
            ? `Applied: ${result.direction === 'INCREASE' ? '+' : '−'}${result.quantity} on batch ${result.batchNumber}.`
            : `Recorded for batch ${result.batchNumber}; it waits for a manager's approval (expires in 48 hours).`}
        </p>
      )}
      <ErrorNotice error={error} />
      <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-4">
        <fieldset>
          <legend className="text-cocoa-900 text-sm font-medium">Change</legend>
          <label className="mr-4 text-sm">
            <input type="radio" value="DECREASE" {...register('direction')} /> Decrease
          </label>
          <label className="text-sm">
            <input type="radio" value="INCREASE" {...register('direction')} /> Increase
          </label>
        </fieldset>
        <Field
          label="Quantity (units)"
          inputMode="numeric"
          error={errors.quantity?.message}
          {...register('quantity')}
        />
        <div>
          <label htmlFor="reason" className="text-cocoa-900 block text-sm font-medium">
            Reason
          </label>
          <select
            id="reason"
            className="border-crust-400 mt-1 w-full rounded-md border px-3 py-2"
            aria-invalid={errors.reason ? true : undefined}
            {...register('reason')}
          >
            <option value="">Choose a reason…</option>
            {reasons.map((r) => (
              <option key={r} value={r}>
                {REASONS[r].label}
              </option>
            ))}
          </select>
          {errors.reason && <p className="text-berry-600 mt-1 text-sm">{errors.reason.message}</p>}
          <p className="text-cocoa-700 mt-1 text-xs">
            Damaged or spoilt items are wastage, not adjustments.
          </p>
        </div>
        <Field label="Comment" error={errors.comment?.message} {...register('comment')} />
        <button type="submit" className={buttonClass} disabled={isSubmitting}>
          {isSubmitting ? 'Saving…' : 'Record adjustment'}
        </button>
      </form>
    </section>
  );
}
