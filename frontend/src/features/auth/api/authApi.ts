import type { AuthTokenResponse, StaffProfile } from '../../../shared/auth';
import { httpClient } from '../../../shared/lib/httpClient';

const BASE = '/auth/staff';

/** Staff auth endpoints (auth-api.md). Login and logout never carry a bearer token or trigger a refresh. */
export const authApi = {
  async login(username: string, password: string): Promise<AuthTokenResponse> {
    const response = await httpClient.post<AuthTokenResponse>(
      `${BASE}/login`,
      { username, password },
      { bakeflowAuth: 'none' },
    );
    return response.data;
  },

  async logout(): Promise<void> {
    await httpClient.post(`${BASE}/logout`, null, { bakeflowAuth: 'none' });
  },

  async me(): Promise<StaffProfile> {
    const response = await httpClient.get<StaffProfile>(`${BASE}/me`);
    return response.data;
  },

  async changePassword(currentPassword: string, newPassword: string): Promise<AuthTokenResponse> {
    const response = await httpClient.post<AuthTokenResponse>(`${BASE}/me/password`, {
      currentPassword,
      newPassword,
    });
    return response.data;
  },
};
