import { useEffect } from 'react';
import { checkSessionOnStartup } from '../../../shared/auth';

/** Restores the session from the refresh cookie once per page load (safe under StrictMode). Renders nothing. */
export function SessionStartup() {
  useEffect(() => {
    void checkSessionOnStartup();
  }, []);
  return null;
}
