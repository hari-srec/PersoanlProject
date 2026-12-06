import { httpClient } from '../../../shared/lib/httpClient';
import type { SystemInfo } from '../types';

export const systemApi = {
  async getInfo(): Promise<SystemInfo> {
    const response = await httpClient.get<SystemInfo>('/system/info');
    return response.data;
  },
};
