import type { AuthSession } from './types';

/** Messages between tabs of the same origin. */
export type AuthMessage = { type: 'session'; session: AuthSession } | { type: 'signed-out' };

export interface AuthChannel {
  post(message: AuthMessage): void;
  subscribe(listener: (message: AuthMessage) => void): () => void;
}

export const AUTH_CHANNEL_NAME = 'bakeflow-staff-auth';

/**
 * BroadcastChannel wrapper (same-origin only). Used to share a refreshed session with tabs that were waiting for the
 * refresh lock, and to sign out all tabs together. Returns null where BroadcastChannel is unavailable.
 */
export function createBroadcastAuthChannel(name = AUTH_CHANNEL_NAME): AuthChannel | null {
  if (typeof BroadcastChannel === 'undefined') {
    return null;
  }
  const channel = new BroadcastChannel(name);
  return {
    post: (message) => channel.postMessage(message),
    subscribe(listener) {
      const handler = (event: MessageEvent<AuthMessage>) => listener(event.data);
      channel.addEventListener('message', handler);
      return () => channel.removeEventListener('message', handler);
    },
  };
}
