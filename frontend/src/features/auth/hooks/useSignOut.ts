import { useQueryClient } from '@tanstack/react-query';
import { useCallback } from 'react';
import { useNavigate } from 'react-router';
import { endSession } from '../../../shared/auth';
import { authApi } from '../api/authApi';

/**
 * Signs out: ends the server session, then ALWAYS clears local state (even if the request fails, so a shared
 * counter terminal never keeps the previous user's session), tells other tabs, and shows the login page.
 */
export function useSignOut(): () => Promise<void> {
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  return useCallback(async () => {
    try {
      await authApi.logout();
    } catch {
      // ignored on purpose: local sign-out must happen anyway
    } finally {
      endSession();
      queryClient.clear();
      await navigate('/login', { replace: true });
    }
  }, [queryClient, navigate]);
}
