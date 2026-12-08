import { zodResolver } from '@hookform/resolvers/zod';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { useAuthState } from '../../auth';
import { toApiError, type ApiError } from '../../../shared/lib/apiError';
import { adminApi } from '../api/adminApi';
import { adminKeys } from '../api/adminKeys';
import { OrganizationFields } from '../components/OrganizationFields';
import { ErrorNotice, PageTitle, buttonClass } from '../components/ui';
import { toOrganizationForm, toOrganizationInput } from '../organizationForm';
import { PERMISSIONS } from '../permissions';
import { organizationSchema, type OrganizationForm } from '../schemas';
import type { Organization } from '../types';

/** Own organization profile (organization-api.md §5): read for all staff with the view permission, edit for ORG_ADMIN. */
export function OrganizationPage() {
  const { session } = useAuthState();
  const canEdit = session?.user.permissions.includes(PERMISSIONS.profileManage) ?? false;
  const queryClient = useQueryClient();
  const query = useQuery<Organization, ApiError>({
    queryKey: adminKeys.organization(),
    queryFn: adminApi.organization,
  });
  const [error, setError] = useState<ApiError | null>(null);
  const [saved, setSaved] = useState(false);
  const form = useForm<OrganizationForm>({ resolver: zodResolver(organizationSchema) });
  const { reset } = form;

  useEffect(() => {
    if (query.data) {
      reset(toOrganizationForm(query.data));
    }
  }, [query.data, reset]);

  if (query.error) {
    return <ErrorNotice error={query.error} />;
  }
  if (!query.data) {
    return <p>Loading…</p>;
  }
  const organization = query.data;

  const onSubmit = async (values: OrganizationForm) => {
    setError(null);
    setSaved(false);
    try {
      const updated = await adminApi.updateOrganization(
        toOrganizationInput(values),
        organization.version,
      );
      queryClient.setQueryData(adminKeys.organization(), updated);
      setSaved(true);
    } catch (e) {
      setError(toApiError(e));
    }
  };

  return (
    <section>
      <PageTitle>Organization</PageTitle>
      <form onSubmit={form.handleSubmit(onSubmit)} noValidate className="space-y-4">
        <OrganizationFields
          register={form.register}
          errors={form.formState.errors}
          readOnly={!canEdit}
        />
        <p className="text-cocoa-700 text-sm">
          State: {organization.stateName} ({organization.stateCode})
        </p>
        <ErrorNotice
          error={error}
          onReload={() => void query.refetch().then(() => setError(null))}
        />
        {saved && <p className="text-sm text-green-700">Saved.</p>}
        {canEdit && (
          <button type="submit" className={buttonClass} disabled={form.formState.isSubmitting}>
            Save
          </button>
        )}
      </form>
    </section>
  );
}
