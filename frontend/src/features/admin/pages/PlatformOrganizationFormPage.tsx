import { zodResolver } from '@hookform/resolvers/zod';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link, useNavigate, useParams } from 'react-router';
import { toApiError, type ApiError } from '../../../shared/lib/apiError';
import { adminApi } from '../api/adminApi';
import { adminKeys } from '../api/adminKeys';
import { OrganizationFields } from '../components/OrganizationFields';
import { ErrorNotice, PageTitle, buttonClass, secondaryButtonClass } from '../components/ui';
import {
  EMPTY_ORGANIZATION_FORM,
  toOrganizationForm,
  toOrganizationInput,
} from '../organizationForm';
import { organizationSchema, type OrganizationForm } from '../schemas';
import type { Organization } from '../types';

/** SUPER_ADMIN: create or edit an organization; deactivation signs out all of its staff (OQ-46). */
export function PlatformOrganizationFormPage() {
  const { organizationId } = useParams();
  const id = organizationId === undefined ? null : Number(organizationId);
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const query = useQuery<Organization, ApiError>({
    queryKey: adminKeys.platformOrganization(id ?? 0),
    queryFn: () => adminApi.platformOrganization(id ?? 0),
    enabled: id !== null,
  });
  const organization = query.data ?? null;
  const [error, setError] = useState<ApiError | null>(null);
  const form = useForm<OrganizationForm>({
    resolver: zodResolver(organizationSchema),
    defaultValues: EMPTY_ORGANIZATION_FORM,
  });
  const { reset } = form;

  useEffect(() => {
    if (organization) {
      reset(toOrganizationForm(organization));
    }
  }, [organization, reset]);

  const save = async (values: OrganizationForm) => {
    setError(null);
    try {
      const saved = organization
        ? await adminApi.updatePlatformOrganization(
            organization.id,
            toOrganizationInput(values),
            organization.version,
          )
        : await adminApi.createOrganization(toOrganizationInput(values));
      queryClient.setQueryData(adminKeys.platformOrganization(saved.id), saved);
      void queryClient.invalidateQueries({ queryKey: adminKeys.platformOrganizations() });
      if (!organization) {
        await navigate(`/admin/platform/organizations/${saved.id}`, { replace: true });
      }
    } catch (e) {
      setError(toApiError(e));
    }
  };

  const toggle = async () => {
    if (!organization) {
      return;
    }
    setError(null);
    try {
      const saved = await adminApi.setOrganizationActive(
        organization.id,
        !organization.active,
        organization.version,
      );
      queryClient.setQueryData(adminKeys.platformOrganization(saved.id), saved);
    } catch (e) {
      setError(toApiError(e));
    }
  };

  if (id !== null && !organization) {
    return query.error ? <ErrorNotice error={query.error} /> : <p>Loading…</p>;
  }
  return (
    <section className="space-y-4">
      <PageTitle
        actions={
          organization && (
            <>
              <Link
                to={`/admin/staff/new?organizationId=${organization.id}`}
                className={secondaryButtonClass}
              >
                Add organization admin
              </Link>
              <button type="button" className={secondaryButtonClass} onClick={() => void toggle()}>
                {organization.active ? 'Deactivate' : 'Reactivate'}
              </button>
            </>
          )
        }
      >
        {organization ? organization.displayName : 'New organization'}
      </PageTitle>
      {organization && !organization.active && (
        <p className="bg-cream-100 rounded-md p-3 text-sm">Inactive: its staff cannot sign in.</p>
      )}
      <form onSubmit={form.handleSubmit(save)} noValidate className="space-y-4">
        <OrganizationFields
          register={form.register}
          errors={form.formState.errors}
          readOnly={false}
        />
        <ErrorNotice
          error={error}
          onReload={() => void query.refetch().then(() => setError(null))}
        />
        <button type="submit" className={buttonClass} disabled={form.formState.isSubmitting}>
          {organization ? 'Save' : 'Create organization'}
        </button>
      </form>
    </section>
  );
}
