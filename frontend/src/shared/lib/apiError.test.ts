import { AxiosError, AxiosHeaders, type AxiosResponse } from 'axios';
import { describe, expect, it } from 'vitest';
import { ApiError, NETWORK_ERROR_CODE, UNKNOWN_ERROR_CODE, toApiError } from './apiError';

function axiosErrorWith(
  status: number,
  data: unknown,
  headers: Record<string, string> = {},
): AxiosError {
  const config = { headers: new AxiosHeaders() };
  const response = { status, data, headers, config, statusText: '' } as unknown as AxiosResponse;
  return new AxiosError('Request failed', 'ERR_BAD_RESPONSE', config, null, response);
}

describe('toApiError', () => {
  it('reads the standard Problem Details body', () => {
    const error = toApiError(
      axiosErrorWith(400, {
        type: 'urn:bakeflow:problem:shared-validation-failed',
        title: 'Validation failed',
        status: 400,
        detail: 'One or more fields are invalid.',
        instance: '/api/v1/things',
        code: 'SHARED_VALIDATION_FAILED',
        traceId: 'trace-abc',
        errors: [{ field: 'name', message: 'must not be blank' }],
      }),
    );

    expect(error).toBeInstanceOf(ApiError);
    expect(error.status).toBe(400);
    expect(error.code).toBe('SHARED_VALIDATION_FAILED');
    expect(error.title).toBe('Validation failed');
    expect(error.message).toBe('One or more fields are invalid.');
    expect(error.traceId).toBe('trace-abc');
    expect(error.fieldErrors).toEqual([{ field: 'name', message: 'must not be blank' }]);
  });

  it('handles a response that is not Problem Details, keeping the correlation header', () => {
    const error = toApiError(
      axiosErrorWith(502, '<html>Bad gateway</html>', { 'x-correlation-id': 'corr-9' }),
    );
    expect(error.status).toBe(502);
    expect(error.code).toBe(UNKNOWN_ERROR_CODE);
    expect(error.traceId).toBe('corr-9');
  });

  it('turns a missing response into a network error', () => {
    const error = toApiError(new AxiosError('Network Error', 'ERR_NETWORK'));
    expect(error.status).toBe(0);
    expect(error.code).toBe(NETWORK_ERROR_CODE);
  });

  it('wraps non-Axios errors', () => {
    const error = toApiError(new Error('boom'));
    expect(error.code).toBe(UNKNOWN_ERROR_CODE);
    expect(error.message).toBe('boom');
  });
});
