import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { useParams } from 'react-router';
import { RequirePermission, useAuthState } from '../../auth';
import { toApiError, type ApiError } from '../../../shared/lib/apiError';
import type { BranchSummary } from '../../branches';
import { adminApi } from '../api/adminApi';
import { adminKeys } from '../api/adminKeys';
import { BranchPicker } from '../components/BranchPicker';
import { TemporaryPasswordDialog } from '../components/TemporaryPasswordDialog';
import { ErrorNotice, Field, PageTitle, buttonClass, secondaryButtonClass } from '../components/ui';
import { formatInstant } from '../format';
import { PERMISSIONS } from '../permissions';
import { grantableRoles, isBranchRole } from '../roles';
import {
  ROLE_NAMES,
  type RoleCode,
  type Staff,
  type StaffSession,
  type TemporaryPassword,
} from '../types';

/**
 * One staff member (staff-api.md): profile, role and branches, security actions and sessions. Management controls
 * appear only when the server says the caller may manage this person (`manageable`, cosmetic; every action is
 * checked on the server).
 */
export function StaffDetailPage() {
  const id = Number(useParams().staffId);
  const staffQuery = useQuery<Staff, ApiError>({
    queryKey: adminKeys.staff(id),
    queryFn: () => adminApi.staff(id),
  });
  if (staffQuery.error) {
    return <ErrorNotice error={staffQuery.error} />;
  }
  if (!staffQuery.data) {
    return <p>Loading…</p>;
  }
  return <StaffDetail key={id} staff={staffQuery.data} reload={() => staffQuery.refetch()} />;
}

/** The editable view; its form state starts from the loaded staff member (remounted per staff ID). */
function StaffDetail({ staff, reload }: { staff: Staff; reload: () => Promise<unknown> }) {
  const id = staff.id;
  const { session } = useAuthState();
  const queryClient = useQueryClient();
  const canSecurity = session?.user.permissions.includes(PERMISSIONS.staffSecurityManage) ?? false;
  const manageable = staff.manageable;
  const sessionsQuery = useQuery<StaffSession[], ApiError>({
    queryKey: adminKeys.sessions(id),
    queryFn: () => adminApi.sessions(id),
    enabled: manageable && canSecurity,
  });
  const branches = useQuery<BranchSummary[], ApiError>({
    queryKey: adminKeys.branches('true'),
    queryFn: () => adminApi.branches('true'),
    enabled: manageable && session?.user.role.code !== 'SUPER_ADMIN',
  });
  const [fullName, setFullName] = useState(staff.fullName);
  const [email, setEmail] = useState(staff.email ?? '');
  const [role, setRole] = useState<RoleCode>(staff.role.code);
  const [branchIds, setBranchIds] = useState<number[]>(staff.branches.map((b) => b.id));
  const [issued, setIssued] = useState<TemporaryPassword | null>(null);
  const [error, setError] = useState<ApiError | null>(null);
  const [message, setMessage] = useState<string | null>(null);

  const run = async (action: () => Promise<Staff | void>, done: string) => {
    setError(null);
    setMessage(null);
    try {
      const updated = await action();
      if (updated) {
        queryClient.setQueryData(adminKeys.staff(id), updated);
      }
      void queryClient.invalidateQueries({ queryKey: adminKeys.sessions(id) });
      void queryClient.invalidateQueries({ queryKey: ['admin', 'staff', 'list'] });
      setMessage(done);
    } catch (e) {
      setError(toApiError(e));
    }
  };

  const roles = grantableRoles(session?.user.role.code);
  const roleChanged = role !== staff.role.code;

  return (
    <section className="space-y-6">
      <PageTitle>{staff.fullName}</PageTitle>
      <dl className="text-cocoa-700 grid grid-cols-2 gap-1 text-sm sm:grid-cols-4">
        <dt>Username</dt>
        <dd className="text-cocoa-900">{staff.username}</dd>
        <dt>Status</dt>
        <dd className="text-cocoa-900">
          {staff.active ? 'Active' : 'Inactive'}
          {staff.locked ? ', locked' : ''}
          {!staff.hasActiveBranch ? ', no active branch' : ''}
        </dd>
        <dt>Last sign-in</dt>
        <dd className="text-cocoa-900">{formatInstant(staff.lastLoginAt)}</dd>
        <dt>Password</dt>
        <dd className="text-cocoa-900">
          {staff.passwordChangeRequired
            ? `Temporary, expires ${formatInstant(staff.temporaryPasswordExpiresAt)}`
            : 'Set by the user'}
        </dd>
      </dl>

      <div className="grid max-w-xl gap-4">
        <Field
          label="Full name"
          value={fullName}
          readOnly={!manageable}
          onChange={(e) => setFullName(e.target.value)}
        />
        <Field
          label="Email"
          value={email}
          readOnly={!manageable}
          onChange={(e) => setEmail(e.target.value)}
        />
        {manageable && (
          <button
            type="button"
            className={`${buttonClass} justify-self-start`}
            onClick={() =>
              void run(
                () => adminApi.updateStaff(id, fullName, email || null, staff.version),
                'Profile saved.',
              )
            }
          >
            Save profile
          </button>
        )}
      </div>

      <div className="grid max-w-xl gap-3">
        <h2 className="text-cocoa-900 text-lg font-semibold">Role and branches</h2>
        <select
          aria-label="Role"
          disabled={!manageable}
          className="border-crust-400 rounded-md border px-3 py-2"
          value={role}
          onChange={(e) => setRole(e.target.value as RoleCode)}
        >
          {!roles.includes(staff.role.code) && (
            <option value={staff.role.code}>{staff.role.name}</option>
          )}
          {roles.map((r) => (
            <option key={r} value={r}>
              {ROLE_NAMES[r]}
            </option>
          ))}
        </select>
        {isBranchRole(role) && (
          <BranchPicker
            branches={manageable ? (branches.data ?? []) : staff.branches}
            selected={branchIds}
            onChange={setBranchIds}
            disabled={!manageable}
          />
        )}
        {manageable && (
          <button
            type="button"
            className={`${buttonClass} justify-self-start`}
            onClick={() =>
              void run(
                () =>
                  roleChanged
                    ? adminApi.changeRole(
                        id,
                        role,
                        isBranchRole(role) ? branchIds : [],
                        staff.version,
                      )
                    : adminApi.changeBranches(id, branchIds, staff.version),
                roleChanged
                  ? 'Role changed; the staff member was signed out everywhere.'
                  : 'Branches saved.',
              )
            }
          >
            {roleChanged ? 'Change role' : 'Save branches'}
          </button>
        )}
      </div>

      {manageable && (
        <div className="flex flex-wrap gap-2">
          <RequirePermission permission={PERMISSIONS.staffManage}>
            <button
              type="button"
              className={secondaryButtonClass}
              onClick={() =>
                void run(
                  () => adminApi.setStaffActive(id, !staff.active, staff.version),
                  staff.active ? 'Deactivated; all sessions ended.' : 'Reactivated.',
                )
              }
            >
              {staff.active ? 'Deactivate' : 'Reactivate'}
            </button>
          </RequirePermission>
          {canSecurity && (
            <>
              {staff.locked && (
                <button
                  type="button"
                  className={secondaryButtonClass}
                  onClick={() => void run(() => adminApi.unlock(id), 'Unlocked.')}
                >
                  Unlock
                </button>
              )}
              <button
                type="button"
                className={secondaryButtonClass}
                onClick={() =>
                  void run(async () => {
                    const result = await adminApi.resetPassword(id);
                    setIssued(result);
                    return result.staff;
                  }, 'Temporary password issued; all sessions ended.')
                }
              >
                Reset password
              </button>
              <button
                type="button"
                className={secondaryButtonClass}
                onClick={() =>
                  void run(() => adminApi.revokeAllSessions(id), 'Signed out everywhere.')
                }
              >
                Sign out all sessions
              </button>
            </>
          )}
        </div>
      )}

      <ErrorNotice error={error} onReload={() => void reload().then(() => setError(null))} />
      {message && <p className="text-sm text-green-700">{message}</p>}

      {manageable && canSecurity && (
        <div>
          <h2 className="text-cocoa-900 mb-2 text-lg font-semibold">Active sessions</h2>
          {(sessionsQuery.data ?? []).length === 0 ? (
            <p className="text-cocoa-700 text-sm">No active sessions.</p>
          ) : (
            <table className="w-full text-sm">
              <thead>
                <tr className="text-cocoa-700 text-left">
                  <th>Started</th>
                  <th>Last activity</th>
                  <th>Device</th>
                  <th>Network</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {(sessionsQuery.data ?? []).map((s) => (
                  <tr key={s.id} className="border-cream-200 border-t">
                    <td className="py-1">{formatInstant(s.createdAt)}</td>
                    <td>{formatInstant(s.lastRefreshedAt)}</td>
                    <td className="max-w-48 truncate">{s.userAgent ?? '—'}</td>
                    <td>{s.clientIp ?? '—'}</td>
                    <td>
                      <button
                        type="button"
                        className={secondaryButtonClass}
                        onClick={() =>
                          void run(() => adminApi.revokeSession(id, s.id), 'Session signed out.')
                        }
                      >
                        Sign out session
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      )}

      {issued && <TemporaryPasswordDialog issued={issued} onClose={() => setIssued(null)} />}
    </section>
  );
}
