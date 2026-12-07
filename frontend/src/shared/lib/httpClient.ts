import axios from 'axios';
import { toApiError } from './apiError';

export const CORRELATION_HEADER = 'X-Correlation-Id';

declare module 'axios' {
  interface AxiosRequestConfig {
    /** 'none': no Authorization header and no refresh-on-401 (login, refresh, logout). */
    bakeflowAuth?: 'none';
    /** Set on the single retry after a refresh, so a second 401 is final. */
    bakeflowRetried?: boolean;
  }
}

/** How the client gets tokens; installed by shared/auth so this module does not depend on it. */
export interface AuthHooks {
  getAccessToken(): string | null;
  /** Runs (or joins) the coordinated refresh; resolves to a fresh token or null when the session has ended. */
  refreshAfterUnauthorized(staleToken: string | null): Promise<string | null>;
}

let authHooks: AuthHooks | null = null;

export function setAuthHooks(hooks: AuthHooks | null): void {
  authHooks = hooks;
}

/**
 * The single HTTP client for the backend (coding conventions §6.3). Only feature `api/` files use it.
 * Base URL `/api/v1` is same-origin: Vite proxies it to Spring Boot in development (ADR-024).
 */
export const httpClient = axios.create({
  baseURL: '/api/v1',
  timeout: 10_000,
  headers: { Accept: 'application/json' },
});

httpClient.interceptors.request.use((config) => {
  config.headers.set(CORRELATION_HEADER, crypto.randomUUID());
  if (config.bakeflowAuth !== 'none') {
    const token = authHooks?.getAccessToken();
    if (token) {
      config.headers.set('Authorization', `Bearer ${token}`);
    }
  }
  return config;
});

httpClient.interceptors.response.use(
  (response) => response,
  async (error: unknown) => {
    if (
      axios.isAxiosError(error) &&
      error.response?.status === 401 &&
      error.config &&
      error.config.bakeflowAuth !== 'none' &&
      !error.config.bakeflowRetried &&
      authHooks
    ) {
      const sent = error.config.headers.get('Authorization');
      const staleToken =
        typeof sent === 'string' && sent.startsWith('Bearer ') ? sent.slice(7) : null;
      const fresh = await authHooks.refreshAfterUnauthorized(staleToken);
      if (fresh) {
        error.config.bakeflowRetried = true;
        return httpClient.request(error.config);
      }
    }
    return Promise.reject(toApiError(error));
  },
);
