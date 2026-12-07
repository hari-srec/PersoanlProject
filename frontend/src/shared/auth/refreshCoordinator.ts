import { ApiError } from '../lib/apiError';
import type { AuthChannel } from './authChannel';
import type { AuthStore } from './authStore';
import type { AuthSession } from './types';

/** Name of the Web Lock that serialises refreshes across all tabs of this origin. */
export const REFRESH_LOCK_NAME = 'bakeflow-staff-refresh';

/** The subset of the Web Locks API we use (navigator.locks), injectable for tests. */
export interface LockManagerLike {
  request<T>(name: string, callback: () => Promise<T>): Promise<T>;
}

export interface RefreshCoordinatorOptions {
  store: AuthStore;
  /** Calls POST /auth/staff/refresh; rejects with ApiError on failure. */
  requestRefresh: () => Promise<AuthSession>;
  locks: LockManagerLike | null;
  channel: AuthChannel | null;
}

export interface RefreshCoordinator {
  /**
   * Returns a valid access token, or null when the session has ended (or the server cannot be reached).
   *
   * @param staleToken the token the caller used and got a 401 for (null at start-up). If the store already holds a
   *     different token, someone else refreshed meanwhile and that token is reused without another request.
   */
  refresh(staleToken: string | null): Promise<string | null>;
  dispose(): void;
}

/**
 * ADR-037: the server treats a second use of the same refresh token as theft and revokes the session. So:
 * - within one page, concurrent callers share a single in-flight refresh;
 * - across tabs, refreshes run one at a time under the Web Lock {@link REFRESH_LOCK_NAME};
 * - the lock holder broadcasts the new session, so a tab that was waiting reuses it instead of refreshing again.
 */
export function createRefreshCoordinator(options: RefreshCoordinatorOptions): RefreshCoordinator {
  const { store, requestRefresh, locks, channel } = options;
  let inFlight: Promise<string | null> | null = null;

  const unsubscribe =
    channel?.subscribe((message) => {
      if (message.type === 'session') {
        store.setSession(message.session);
      } else {
        store.signOut();
      }
    }) ?? (() => {});

  async function refreshHoldingTheLock(staleToken: string | null): Promise<string | null> {
    const current = store.getAccessToken();
    if (current !== null && current !== staleToken) {
      // The lock holder before us (another tab, or this page earlier) already refreshed: reuse its token.
      return current;
    }
    try {
      const session = await requestRefresh();
      store.setSession(session);
      channel?.post({ type: 'session', session });
      return session.accessToken;
    } catch (error) {
      const sessionEnded = error instanceof ApiError && error.status === 401;
      if (sessionEnded || store.getState().status === 'checking') {
        store.signOut();
      }
      if (sessionEnded) {
        channel?.post({ type: 'signed-out' });
      }
      return null;
    }
  }

  return {
    refresh(staleToken) {
      if (inFlight) {
        return inFlight; // one refresh per page
      }
      const run = () => refreshHoldingTheLock(staleToken);
      inFlight = (locks ? locks.request(REFRESH_LOCK_NAME, run) : run()).finally(() => {
        inFlight = null;
      });
      return inFlight;
    },
    dispose: unsubscribe,
  };
}

/** navigator.locks when the browser supports the Web Locks API, otherwise null (single-flight per page only). */
export function browserLocks(): LockManagerLike | null {
  const locks = typeof navigator !== 'undefined' ? navigator.locks : undefined;
  if (!locks) {
    return null;
  }
  return { request: (name, callback) => locks.request(name, callback) };
}
