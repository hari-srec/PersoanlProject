import type { ReactNode } from 'react';
import { useAuthState } from '../hooks/useAuthState';

/** Shows children only if the signed-in user holds the permission. Cosmetic: the server checks every request. */
export function RequirePermission({
  permission,
  children,
  fallback = null,
}: {
  permission: string;
  children: ReactNode;
  fallback?: ReactNode;
}) {
  const { session } = useAuthState();
  return session?.user.permissions.includes(permission) ? children : fallback;
}
