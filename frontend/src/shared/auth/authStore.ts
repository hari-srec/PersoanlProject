import type { AuthSession } from './types';

export type AuthStatus = 'checking' | 'signed-in' | 'signed-out';

export interface AuthState {
  status: AuthStatus;
  session: AuthSession | null;
}

/**
 * The signed-in session, held in memory only (ADR-024): a page reload loses it and the app refreshes from the
 * HttpOnly cookie. Usable from React (useSyncExternalStore) and from non-React code (the HTTP client).
 */
export interface AuthStore {
  getState(): AuthState;
  getAccessToken(): string | null;
  subscribe(listener: () => void): () => void;
  setSession(session: AuthSession): void;
  signOut(): void;
  /** Back to 'checking' (tests only). */
  reset(): void;
}

export function createAuthStore(): AuthStore {
  let state: AuthState = { status: 'checking', session: null };
  const listeners = new Set<() => void>();

  const set = (next: AuthState) => {
    state = next;
    listeners.forEach((listener) => listener());
  };

  return {
    getState: () => state,
    getAccessToken: () => state.session?.accessToken ?? null,
    subscribe(listener) {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
    setSession(session) {
      set({ status: 'signed-in', session });
    },
    signOut() {
      set({ status: 'signed-out', session: null });
    },
    reset() {
      set({ status: 'checking', session: null });
    },
  };
}
