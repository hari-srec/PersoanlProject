import axios from 'axios';
import { toApiError } from './apiError';

export const CORRELATION_HEADER = 'X-Correlation-Id';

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
  return config;
});

httpClient.interceptors.response.use(
  (response) => response,
  (error: unknown) => Promise.reject(toApiError(error)),
);
