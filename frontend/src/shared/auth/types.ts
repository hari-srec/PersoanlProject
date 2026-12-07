/** Shapes from the staff auth API (documentation/04-api-documentation/auth-api.md §3). */

export interface RoleInfo {
  code: string;
  name: string;
  scope: 'SYSTEM' | 'ORGANIZATION' | 'BRANCH';
}

export interface StaffProfile {
  id: number;
  username: string;
  fullName: string;
  email: string | null;
  organizationId: number | null;
  role: RoleInfo;
  /** For showing or hiding UI only; the server checks every request. */
  permissions: string[];
  passwordChangeRequired: boolean;
}

export interface AuthTokenResponse {
  accessToken: string;
  tokenType: 'Bearer';
  expiresIn: number;
  accessTokenExpiresAt: string;
  sessionExpiresAt: string;
  user: StaffProfile;
}

/** What the SPA keeps in memory after login or refresh. Never written to localStorage/sessionStorage (ADR-024). */
export interface AuthSession {
  accessToken: string;
  accessTokenExpiresAt: string;
  sessionExpiresAt: string;
  user: StaffProfile;
}

export function toSession(response: AuthTokenResponse): AuthSession {
  return {
    accessToken: response.accessToken,
    accessTokenExpiresAt: response.accessTokenExpiresAt,
    sessionExpiresAt: response.sessionExpiresAt,
    user: response.user,
  };
}
