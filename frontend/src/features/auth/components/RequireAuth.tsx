import { Navigate, Outlet, useLocation } from 'react-router';
import { useAuthState } from '../hooks/useAuthState';

export const CHANGE_PASSWORD_PATH = '/account/password';

/**
 * Guards protected routes: waits for the start-up session check, sends signed-out users to the login page (with a
 * return link), and keeps users who must change their password on the change-password page.
 */
export function RequireAuth() {
  const { status, session } = useAuthState();
  const location = useLocation();

  if (status === 'checking') {
    return (
      <p role="status" className="text-cocoa-700">
        Checking your session…
      </p>
    );
  }
  if (status === 'signed-out' || !session) {
    const returnTo = encodeURIComponent(location.pathname + location.search);
    return <Navigate to={`/login?returnTo=${returnTo}`} replace />;
  }
  if (session.user.passwordChangeRequired && location.pathname !== CHANGE_PASSWORD_PATH) {
    return <Navigate to={CHANGE_PASSWORD_PATH} replace />;
  }
  return <Outlet />;
}
