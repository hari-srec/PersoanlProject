import { useQuery } from '@tanstack/react-query';
import type { ApiError } from '../../../shared/lib/apiError';
import { systemApi } from '../api/systemApi';
import { systemKeys } from '../api/systemKeys';
import type { SystemInfo } from '../types';

export function useSystemInfoQuery() {
  return useQuery<SystemInfo, ApiError>({
    queryKey: systemKeys.info(),
    queryFn: () => systemApi.getInfo(),
  });
}
