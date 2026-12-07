import type { AuthSession, AuthTokenResponse, StaffProfile } from '../../shared/auth';

export function staffProfile(overrides: Partial<StaffProfile> = {}): StaffProfile {
  return {
    id: 12,
    username: 'karthik.tn',
    fullName: 'Karthik Raman',
    email: null,
    organizationId: 1,
    role: { code: 'BRANCH_MANAGER', name: 'Branch manager', scope: 'BRANCH' },
    permissions: ['AUTH_PASSWORD_CHANGE_OWN', 'AUTH_PROFILE_VIEW_OWN'],
    passwordChangeRequired: false,
    ...overrides,
  };
}

export function tokenResponse(
  accessToken: string,
  user: StaffProfile = staffProfile(),
): AuthTokenResponse {
  return {
    accessToken,
    tokenType: 'Bearer',
    expiresIn: 900,
    accessTokenExpiresAt: '2026-12-07T10:15:00Z',
    sessionExpiresAt: '2026-12-07T22:00:00Z',
    user,
  };
}

export function session(accessToken: string, user: StaffProfile = staffProfile()): AuthSession {
  const response = tokenResponse(accessToken, user);
  return {
    accessToken: response.accessToken,
    accessTokenExpiresAt: response.accessTokenExpiresAt,
    sessionExpiresAt: response.sessionExpiresAt,
    user: response.user,
  };
}

export const SESSION_ENDED = {
  type: 'urn:bakeflow:problem:auth-refresh-token-invalid',
  title: 'Session ended',
  status: 401,
  detail: 'Your session has ended. Please sign in again.',
  code: 'AUTH_REFRESH_TOKEN_INVALID',
  traceId: 'trace-1',
  errors: [],
};
