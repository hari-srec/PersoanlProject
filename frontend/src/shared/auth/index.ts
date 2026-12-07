import { httpClient, setAuthHooks } from '../lib/httpClient';
import { createBroadcastAuthChannel, type AuthChannel } from './authChannel';
import { createAuthStore, type AuthStore } from './authStore';
import {
  browserLocks,
  createRefreshCoordinator,
  type RefreshCoordinator,
} from './refreshCoordinator';
import { toSession, type AuthSession, type AuthTokenResponse } from './types';

export type { AuthState, AuthStatus, AuthStore } from './authStore';
export type { AuthChannel, AuthMessage } from './authChannel';
export type { AuthSession, AuthTokenResponse, RoleInfo, StaffProfile } from './types';
export { toSession } from './types';

/** POST /auth/staff/refresh with the HttpOnly cookie (sent automatically; same origin). */
export async function requestRefresh(): Promise<AuthSession> {
  const response = await httpClient.post<AuthTokenResponse>('/auth/staff/refresh', null, {
    bakeflowAuth: 'none',
  });
  return toSession(response.data);
}

/** The app-wide session, channel and refresh coordinator (one per page). */
export const authStore: AuthStore = createAuthStore();
export const authChannel: AuthChannel | null = createBroadcastAuthChannel();
export const refreshCoordinator: RefreshCoordinator = createRefreshCoordinator({
  store: authStore,
  requestRefresh,
  locks: browserLocks(),
  channel: authChannel,
});

setAuthHooks({
  getAccessToken: () => authStore.getAccessToken(),
  refreshAfterUnauthorized: (staleToken) => refreshCoordinator.refresh(staleToken),
});

/** Stores a session from login or password change and shares it with other tabs. */
export function startSession(session: AuthSession): void {
  authStore.setSession(session);
  authChannel?.post({ type: 'session', session });
}

/** Clears the session in this tab and tells other tabs to do the same. */
export function endSession(): void {
  authStore.signOut();
  authChannel?.post({ type: 'signed-out' });
}

let startupCheck: Promise<void> | null = null;

/**
 * Restores the session after a page load from the refresh cookie. Runs once per page, even though React StrictMode
 * runs effects twice in development.
 */
export function checkSessionOnStartup(): Promise<void> {
  startupCheck ??= refreshCoordinator.refresh(null).then(() => undefined);
  return startupCheck;
}

/** Test helper: forget that the start-up check ran. */
export function resetStartupCheckForTests(): void {
  startupCheck = null;
}
