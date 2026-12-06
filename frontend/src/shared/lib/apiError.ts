import axios from 'axios';

/** One invalid field from the backend's Problem Details `errors` list. */
export interface FieldError {
  field: string;
  message: string;
}

/** The backend's standard error body (RFC 9457 Problem Details + BakeFlow extensions, ADR-028). */
export interface ProblemDetails {
  type?: string;
  title?: string;
  status: number;
  detail?: string;
  instance?: string;
  code: string;
  traceId?: string | null;
  errors?: FieldError[];
}

export const NETWORK_ERROR_CODE = 'NETWORK_ERROR';
export const UNKNOWN_ERROR_CODE = 'UNKNOWN_ERROR';

/** Every failed API call is turned into an ApiError, so screens handle one error type only. */
export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly title: string;
  readonly traceId: string | null;
  readonly fieldErrors: FieldError[];

  constructor(params: {
    status: number;
    code: string;
    title: string;
    detail: string;
    traceId?: string | null;
    fieldErrors?: FieldError[];
  }) {
    super(params.detail);
    this.name = 'ApiError';
    this.status = params.status;
    this.code = params.code;
    this.title = params.title;
    this.traceId = params.traceId ?? null;
    this.fieldErrors = params.fieldErrors ?? [];
  }
}

export function isProblemDetails(value: unknown): value is ProblemDetails {
  return (
    typeof value === 'object' &&
    value !== null &&
    typeof (value as ProblemDetails).code === 'string' &&
    typeof (value as ProblemDetails).status === 'number'
  );
}

/** Converts anything thrown by an API call (Axios error or otherwise) into an ApiError. */
export function toApiError(error: unknown): ApiError {
  if (error instanceof ApiError) {
    return error;
  }
  if (axios.isAxiosError(error)) {
    const response = error.response;
    if (!response) {
      return new ApiError({
        status: 0,
        code: NETWORK_ERROR_CODE,
        title: 'Network error',
        detail: 'The server could not be reached. Check your connection and try again.',
      });
    }
    const traceHeader = response.headers?.['x-correlation-id'];
    if (isProblemDetails(response.data)) {
      const problem = response.data;
      return new ApiError({
        status: problem.status,
        code: problem.code,
        title: problem.title ?? 'Request failed',
        detail: problem.detail ?? 'The request could not be completed.',
        traceId: problem.traceId ?? (typeof traceHeader === 'string' ? traceHeader : null),
        fieldErrors: problem.errors ?? [],
      });
    }
    return new ApiError({
      status: response.status,
      code: UNKNOWN_ERROR_CODE,
      title: 'Request failed',
      detail: `The server responded with status ${response.status}.`,
      traceId: typeof traceHeader === 'string' ? traceHeader : null,
    });
  }
  return new ApiError({
    status: 0,
    code: UNKNOWN_ERROR_CODE,
    title: 'Unexpected error',
    detail: error instanceof Error ? error.message : 'An unexpected error occurred.',
  });
}
