import { zodResolver } from '@hookform/resolvers/zod';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { useForm, useWatch } from 'react-hook-form';
import { useAuthState } from '../../auth';
import { toApiError, type ApiError } from '../../../shared/lib/apiError';
import { adminApi } from '../api/adminApi';
import { adminKeys } from '../api/adminKeys';
import { ErrorNotice, Field, PageTitle, buttonClass } from '../components/ui';
import { PERMISSIONS } from '../permissions';
import { settingsSchema, type SettingsForm, type SettingsFormInput } from '../schemas';
import type { OrganizationSettings } from '../types';

function toForm(settings: OrganizationSettings): SettingsFormInput {
  return {
    adjustmentApprovalQtyThreshold: settings.adjustmentApprovalQtyThreshold,
    adjustmentApprovalValueThreshold: settings.adjustmentApprovalValueThreshold,
    checkoutReservationMinutes: settings.checkoutReservationMinutes,
    onlineSaleCutoffMinutes: settings.onlineSaleCutoffMinutes,
    nearExpiryHours: settings.nearExpiryHours,
    noShowRefundPolicy: settings.noShowRefundPolicy,
    noShowRefundPercent: settings.noShowRefundPercent ?? '',
  };
}

/** Organization settings (organization-api.md §6, ADR-044). The refund percent appears only for a partial refund. */
export function SettingsPage() {
  const { session } = useAuthState();
  const canEdit = session?.user.permissions.includes(PERMISSIONS.settingsManage) ?? false;
  const queryClient = useQueryClient();
  const query = useQuery<OrganizationSettings, ApiError>({
    queryKey: adminKeys.settings(),
    queryFn: adminApi.settings,
  });
  const [error, setError] = useState<ApiError | null>(null);
  const [saved, setSaved] = useState(false);
  const form = useForm<SettingsFormInput, unknown, SettingsForm>({
    resolver: zodResolver(settingsSchema),
  });
  const { reset, register, control } = form;
  const policy = useWatch({ control, name: 'noShowRefundPolicy' });
  const errors = form.formState.errors;

  useEffect(() => {
    if (query.data) {
      reset(toForm(query.data));
    }
  }, [query.data, reset]);

  if (query.error) {
    return <ErrorNotice error={query.error} />;
  }
  if (!query.data) {
    return <p>Loading…</p>;
  }
  const settings = query.data;
  const partial = policy === 'PARTIAL_REFUND';

  const onSubmit = async (values: SettingsForm) => {
    setError(null);
    setSaved(false);
    try {
      const updated = await adminApi.updateSettings(
        {
          ...values,
          noShowRefundPercent:
            values.noShowRefundPolicy === 'PARTIAL_REFUND' ? values.noShowRefundPercent : null,
        },
        settings.version,
      );
      queryClient.setQueryData(adminKeys.settings(), updated);
      setSaved(true);
    } catch (e) {
      setError(toApiError(e));
    }
  };

  return (
    <section>
      <PageTitle>Settings</PageTitle>
      <form onSubmit={form.handleSubmit(onSubmit)} noValidate className="max-w-xl space-y-4">
        <Field
          label="Stock adjustment approval above (units)"
          type="number"
          readOnly={!canEdit}
          error={errors.adjustmentApprovalQtyThreshold?.message}
          {...register('adjustmentApprovalQtyThreshold')}
        />
        <Field
          label="… or above value (₹)"
          readOnly={!canEdit}
          error={errors.adjustmentApprovalValueThreshold?.message}
          {...register('adjustmentApprovalValueThreshold')}
        />
        <Field
          label="Checkout reservation (minutes)"
          type="number"
          readOnly={!canEdit}
          error={errors.checkoutReservationMinutes?.message}
          {...register('checkoutReservationMinutes')}
        />
        <Field
          label="Online sale cut-off before expiry (minutes)"
          type="number"
          readOnly={!canEdit}
          error={errors.onlineSaleCutoffMinutes?.message}
          {...register('onlineSaleCutoffMinutes')}
        />
        <Field
          label="Near-expiry alert window (hours)"
          type="number"
          readOnly={!canEdit}
          error={errors.nearExpiryHours?.message}
          {...register('nearExpiryHours')}
        />
        <div>
          <label htmlFor="noShowRefundPolicy" className="text-cocoa-900 block text-sm font-medium">
            Refund when a pickup order is not collected
          </label>
          <select
            id="noShowRefundPolicy"
            disabled={!canEdit}
            className="border-crust-400 mt-1 w-full rounded-md border px-3 py-2"
            {...register('noShowRefundPolicy')}
          >
            <option value="FULL_REFUND">Full refund</option>
            <option value="PARTIAL_REFUND">Partial refund</option>
            <option value="NO_REFUND">No refund</option>
          </select>
        </div>
        {partial && (
          <Field
            label="Refund percent"
            readOnly={!canEdit}
            error={errors.noShowRefundPercent?.message}
            {...register('noShowRefundPercent')}
          />
        )}
        <ErrorNotice
          error={error}
          onReload={() => void query.refetch().then(() => setError(null))}
        />
        {saved && <p className="text-sm text-green-700">Saved.</p>}
        {canEdit && (
          <button type="submit" className={buttonClass} disabled={form.formState.isSubmitting}>
            Save settings
          </button>
        )}
      </form>
    </section>
  );
}
