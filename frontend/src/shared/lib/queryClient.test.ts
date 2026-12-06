import { describe, expect, it } from 'vitest';
import { ApiError } from './apiError';
import { shouldRetry } from './queryClient';

const apiError = (status: number) => new ApiError({ status, code: 'X', title: 'x', detail: 'x' });

describe('shouldRetry', () => {
  it('retries network errors and 5xx at most twice', () => {
    expect(shouldRetry(0, apiError(0))).toBe(true);
    expect(shouldRetry(1, apiError(503))).toBe(true);
    expect(shouldRetry(2, apiError(503))).toBe(false);
  });

  it('never retries client errors', () => {
    expect(shouldRetry(0, apiError(400))).toBe(false);
    expect(shouldRetry(0, apiError(401))).toBe(false);
    expect(shouldRetry(0, apiError(404))).toBe(false);
  });
});
