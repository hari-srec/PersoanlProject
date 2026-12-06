/** Response of GET /api/v1/system/info. `serverTime` is an ISO-8601 UTC instant. */
export interface SystemInfo {
  applicationName: string;
  version: string;
  serverTime: string;
}
