import { useSyncExternalStore } from 'react';
import { authStore, type AuthState } from '../../../shared/auth';

/** The current session state; re-renders on login, refresh, sign-out (also from other tabs). */
export function useAuthState(): AuthState {
  return useSyncExternalStore(authStore.subscribe, authStore.getState, authStore.getState);
}
