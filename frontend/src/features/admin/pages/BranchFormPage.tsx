import { zodResolver } from '@hookform/resolvers/zod';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { useNavigate, useParams } from 'react-router';
import { toApiError, type ApiError } from '../../../shared/lib/apiError';
import { adminApi } from '../api/adminApi';
import { adminKeys } from '../api/adminKeys';
import { OpeningHoursEditor } from '../components/OpeningHoursEditor';
import { ErrorNotice, Field, PageTitle, buttonClass, secondaryButtonClass } from '../components/ui';
import { defaultWeek, validateWeek } from '../openingHours';
import { branchSchema, type BranchForm } from '../schemas';
import type { Branch, BranchInput, OpeningHours } from '../types';

const EMPTY: BranchForm = {
  code: '',
  name: '',
  line1: '',
  line2: '',
  city: 'Chennai',
  pincode: '',
  phone: '+91',
  hasPickup: true,
  hasDelivery: false,
};

function toInput(form: BranchForm): BranchInput {
  return {
    name: form.name,
    address: {
      line1: form.line1,
      line2: form.line2 || null,
      city: form.city,
      pincode: form.pincode,
    },
    phone: form.phone,
    hasPickup: form.hasPickup,
    hasDelivery: form.hasDelivery,
  };
}

/**
 * Create a branch (`/admin/branches/new`) or edit one (`/admin/branches/:branchId`). The code is locked after
 * creation (ADR-045); opening hours are validated like the server (ADR-046); inactive branches are read-only except
 * for reactivation.
 */
export function BranchFormPage() {
  const { branchId } = useParams();
  const id = branchId === undefined ? null : Number(branchId);
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const query = useQuery<Branch, ApiError>({
    queryKey: adminKeys.branch(id ?? 0),
    queryFn: () => adminApi.branch(id ?? 0),
    enabled: id !== null,
  });
  const branch = query.data ?? null;
  const [week, setWeek] = useState<OpeningHours[]>(defaultWeek());
  const [weekError, setWeekError] = useState<string | null>(null);
  const [error, setError] = useState<ApiError | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const form = useForm<BranchForm>({ resolver: zodResolver(branchSchema), defaultValues: EMPTY });
  const { reset } = form;
  const errors = form.formState.errors;

  useEffect(() => {
    if (branch) {
      reset({
        code: branch.code,
        name: branch.name,
        line1: branch.address.line1,
        line2: branch.address.line2 ?? '',
        city: branch.address.city,
        pincode: branch.address.pincode,
        phone: branch.phone,
        hasPickup: branch.hasPickup,
        hasDelivery: branch.hasDelivery,
      });
    }
  }, [branch, reset]);

  if (id !== null && query.error) {
    return <ErrorNotice error={query.error} />;
  }
  if (id !== null && !branch) {
    return <p>Loading…</p>;
  }
  const readOnly = branch !== null && !branch.active;

  const refresh = (updated: Branch) => {
    queryClient.setQueryData(adminKeys.branch(updated.id), updated);
    void queryClient.invalidateQueries({ queryKey: adminKeys.all });
  };

  const run = async (action: () => Promise<void>) => {
    setError(null);
    setMessage(null);
    try {
      await action();
    } catch (e) {
      setError(toApiError(e));
    }
  };

  const onSubmit = (values: BranchForm) =>
    run(async () => {
      if (branch) {
        refresh(await adminApi.updateBranch(branch.id, toInput(values), branch.version));
        setMessage('Saved.');
        return;
      }
      const problem = validateWeek(week);
      setWeekError(problem);
      if (problem) {
        return;
      }
      const created = await adminApi.createBranch({
        ...toInput(values),
        code: values.code,
        openingHours: week,
      });
      refresh(created);
      await navigate(`/admin/branches/${created.id}`, { replace: true });
    });

  const setActive = (active: boolean) =>
    run(async () => {
      if (branch) {
        refresh(await adminApi.setBranchActive(branch.id, active, branch.version));
      }
    });

  return (
    <section className="space-y-6">
      <PageTitle
        actions={
          branch && (
            <button
              type="button"
              className={secondaryButtonClass}
              onClick={() => void setActive(!branch.active)}
            >
              {branch.active ? 'Deactivate' : 'Reactivate'}
            </button>
          )
        }
      >
        {branch ? `${branch.name} (${branch.code})` : 'New branch'}
      </PageTitle>
      {readOnly && (
        <p className="bg-cream-100 rounded-md p-3 text-sm">
          This branch is inactive. Its data can be viewed; changes are possible after reactivation.
        </p>
      )}
      <form onSubmit={form.handleSubmit(onSubmit)} noValidate className="space-y-4">
        <div className="grid gap-4 sm:grid-cols-2">
          <Field
            label="Code"
            readOnly={branch !== null}
            aria-describedby="code-help"
            error={errors.code?.message}
            {...form.register('code')}
          />
          <Field
            label="Name"
            readOnly={readOnly}
            error={errors.name?.message}
            {...form.register('name')}
          />
          <Field
            label="Address line 1"
            readOnly={readOnly}
            error={errors.line1?.message}
            {...form.register('line1')}
          />
          <Field
            label="Address line 2"
            readOnly={readOnly}
            error={errors.line2?.message}
            {...form.register('line2')}
          />
          <Field
            label="City"
            readOnly={readOnly}
            error={errors.city?.message}
            {...form.register('city')}
          />
          <Field
            label="PIN code"
            readOnly={readOnly}
            error={errors.pincode?.message}
            {...form.register('pincode')}
          />
          <Field
            label="Phone"
            readOnly={readOnly}
            error={errors.phone?.message}
            {...form.register('phone')}
          />
        </div>
        <p id="code-help" className="text-cocoa-700 text-xs">
          The code is printed on invoices and can never be changed or reused.
        </p>
        <div className="flex gap-6 text-sm">
          <label className="flex items-center gap-2">
            <input type="checkbox" disabled={readOnly} {...form.register('hasPickup')} /> Pickup
            orders
          </label>
          <label className="flex items-center gap-2">
            <input type="checkbox" disabled={readOnly} {...form.register('hasDelivery')} /> Delivery
          </label>
        </div>
        {!branch && <OpeningHoursEditor week={week} onChange={setWeek} />}
        {!readOnly && (
          <button type="submit" className={buttonClass} disabled={form.formState.isSubmitting}>
            {branch ? 'Save details' : 'Create branch'}
          </button>
        )}
      </form>
      {branch && (
        <ExistingBranchHours
          key={branch.id}
          branch={branch}
          readOnly={readOnly}
          onSave={(hours) =>
            run(async () => {
              const problem = validateWeek(hours);
              setWeekError(problem);
              if (!problem) {
                refresh(await adminApi.updateOpeningHours(branch.id, hours, branch.version));
                setMessage('Opening hours saved.');
              }
            })
          }
        />
      )}
      {weekError && (
        <p role="alert" className="text-berry-600 text-sm">
          {weekError}
        </p>
      )}
      <ErrorNotice error={error} onReload={() => void query.refetch().then(() => setError(null))} />
      {message && <p className="text-sm text-green-700">{message}</p>}
    </section>
  );
}

/** Weekly schedule of an existing branch; local edits start from the saved schedule (remounted per branch). */
function ExistingBranchHours({
  branch,
  readOnly,
  onSave,
}: {
  branch: Branch;
  readOnly: boolean;
  onSave: (week: OpeningHours[]) => Promise<void>;
}) {
  const [week, setWeek] = useState<OpeningHours[]>(branch.openingHours);
  return (
    <div className="space-y-3">
      <h2 className="text-cocoa-900 text-lg font-semibold">Opening hours (IST)</h2>
      <OpeningHoursEditor week={week} onChange={setWeek} readOnly={readOnly} />
      {!readOnly && (
        <button type="button" className={buttonClass} onClick={() => void onSave(week)}>
          Save opening hours
        </button>
      )}
    </div>
  );
}
