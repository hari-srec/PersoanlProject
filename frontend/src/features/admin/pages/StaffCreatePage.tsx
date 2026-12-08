import { zodResolver } from '@hookform/resolvers/zod';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useNavigate, useSearchParams } from 'react-router';
import { useAuthState } from '../../auth';
import { toApiError, type ApiError } from '../../../shared/lib/apiError';
import type { BranchSummary } from '../../branches';
import { adminApi } from '../api/adminApi';
import { adminKeys } from '../api/adminKeys';
import { BranchPicker } from '../components/BranchPicker';
import { TemporaryPasswordDialog } from '../components/TemporaryPasswordDialog';
import { ErrorNotice, Field, PageTitle, buttonClass } from '../components/ui';
import { grantableRoles, isBranchRole } from '../roles';
import { staffCreateSchema, type StaffCreateForm } from '../schemas';
import { ROLE_NAMES, type RoleCode, type TemporaryPassword } from '../types';

/**
 * New staff member (staff-api.md §4). The temporary password is kept only in this component's state and shown once
 * in a dialog; it is not stored in the query cache or the URL.
 */
export function StaffCreatePage() {
  const { session } = useAuthState();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [params] = useSearchParams();
  const isPlatform = session?.user.role.code === 'SUPER_ADMIN';
  const organizationId = isPlatform ? Number(params.get('organizationId')) || null : null;
  const roles = grantableRoles(session?.user.role.code);
  const [role, setRole] = useState<RoleCode>(roles[roles.length - 1] ?? 'BRANCH_STAFF');
  const [branchIds, setBranchIds] = useState<number[]>([]);
  const [issued, setIssued] = useState<TemporaryPassword | null>(null);
  const [error, setError] = useState<ApiError | null>(null);
  const branches = useQuery<BranchSummary[], ApiError>({
    queryKey: adminKeys.branches('true'),
    queryFn: () => adminApi.branches('true'),
    enabled: !isPlatform,
  });
  const form = useForm<StaffCreateForm>({
    resolver: zodResolver(staffCreateSchema),
    defaultValues: { username: '', fullName: '', email: '' },
  });
  const errors = form.formState.errors;

  const onSubmit = async (values: StaffCreateForm) => {
    setError(null);
    try {
      const result = await adminApi.createStaff({
        username: values.username,
        fullName: values.fullName,
        email: values.email || null,
        roleCode: role,
        branchIds: isBranchRole(role) ? branchIds : [],
        ...(organizationId !== null ? { organizationId } : {}),
      });
      void queryClient.invalidateQueries({ queryKey: adminKeys.all });
      setIssued(result);
    } catch (e) {
      setError(toApiError(e));
    }
  };

  return (
    <section className="max-w-xl">
      <PageTitle>New staff member</PageTitle>
      <form onSubmit={form.handleSubmit(onSubmit)} noValidate className="space-y-4">
        <Field label="Username" error={errors.username?.message} {...form.register('username')} />
        <p className="text-cocoa-700 -mt-3 text-xs">Usernames cannot be changed later.</p>
        <Field label="Full name" error={errors.fullName?.message} {...form.register('fullName')} />
        <Field
          label="Email (optional)"
          type="email"
          error={errors.email?.message}
          {...form.register('email')}
        />
        <div>
          <label htmlFor="role" className="text-cocoa-900 block text-sm font-medium">
            Role
          </label>
          <select
            id="role"
            className="border-crust-400 mt-1 w-full rounded-md border px-3 py-2"
            value={role}
            onChange={(e) => setRole(e.target.value as RoleCode)}
          >
            {roles.map((r) => (
              <option key={r} value={r}>
                {ROLE_NAMES[r]}
              </option>
            ))}
          </select>
        </div>
        {isBranchRole(role) && !isPlatform && (
          <BranchPicker
            branches={branches.data ?? []}
            selected={branchIds}
            onChange={setBranchIds}
          />
        )}
        <ErrorNotice error={error} />
        <button type="submit" className={buttonClass} disabled={form.formState.isSubmitting}>
          Create
        </button>
      </form>
      {issued && (
        <TemporaryPasswordDialog
          issued={issued}
          onClose={() => {
            const id = issued.staff.id;
            setIssued(null);
            void navigate(`/admin/staff/${id}`);
          }}
        />
      )}
    </section>
  );
}
