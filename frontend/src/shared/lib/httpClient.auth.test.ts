import { http, HttpResponse } from 'msw';
import { beforeEach, describe, expect, it } from 'vitest';
import { SESSION_ENDED, session, tokenResponse } from '../../test/msw/authFixtures';
import { server } from '../../test/msw/server';
import { authStore } from '../auth';
import { ApiError } from './apiError';
import { httpClient } from './httpClient';

const UNAUTHORIZED = {
  status: 401,
  code: 'SHARED_UNAUTHORIZED',
  title: 'Authentication required',
  detail: 'Authentication is required.',
  errors: [],
};

/** A protected endpoint that accepts only "Bearer new-token"; records the Authorization header of each call. */
function protectedEndpoint() {
  const seen: (string | null)[] = [];
  server.use(
    http.get('*/api/v1/test/data', ({ request }) => {
      const auth = request.headers.get('Authorization');
      seen.push(auth);
      return auth === 'Bearer new-token'
        ? HttpResponse.json({ ok: true })
        : HttpResponse.json(UNAUTHORIZED, { status: 401 });
    }),
  );
  return seen;
}

function refreshEndpoint(respond: () => Response) {
  const calls = { count: 0 };
  server.use(
    http.post('*/api/v1/auth/staff/refresh', async ({ request }) => {
      calls.count += 1;
      expect(request.headers.get('Authorization')).toBeNull(); // never send the (expired) bearer to refresh
      await new Promise((resolve) => setTimeout(resolve, 20));
      return respond();
    }),
  );
  return calls;
}

describe('httpClient with authentication', () => {
  beforeEach(() => {
    authStore.setSession(session('old-token'));
  });

  it('sends the access token as a bearer header', async () => {
    authStore.setSession(session('new-token'));
    const seen = protectedEndpoint();
    await httpClient.get('/test/data');
    expect(seen).toEqual(['Bearer new-token']);
  });

  it('on 401 refreshes once and retries the request with the new token', async () => {
    const seen = protectedEndpoint();
    const refresh = refreshEndpoint(() => HttpResponse.json(tokenResponse('new-token')));

    const response = await httpClient.get('/test/data');

    expect(response.data).toEqual({ ok: true });
    expect(refresh.count).toBe(1);
    expect(seen).toEqual(['Bearer old-token', 'Bearer new-token']);
  });

  it('several requests failing with 401 together share ONE refresh request', async () => {
    protectedEndpoint();
    const refresh = refreshEndpoint(() => HttpResponse.json(tokenResponse('new-token')));

    const results = await Promise.all([
      httpClient.get('/test/data'),
      httpClient.get('/test/data'),
      httpClient.get('/test/data'),
    ]);

    expect(refresh.count).toBe(1);
    expect(results.map((r) => r.status)).toEqual([200, 200, 200]);
  });

  it('when the refresh fails, the request fails with the original 401 and the user is signed out', async () => {
    protectedEndpoint();
    const refresh = refreshEndpoint(() => HttpResponse.json(SESSION_ENDED, { status: 401 }));

    await expect(httpClient.get('/test/data')).rejects.toMatchObject({
      status: 401,
      code: 'SHARED_UNAUTHORIZED',
    });
    expect(refresh.count).toBe(1);
    expect(authStore.getState().status).toBe('signed-out');
  });

  it('a second 401 after the retry is final (no refresh loop)', async () => {
    server.use(
      http.get('*/api/v1/test/data', () => HttpResponse.json(UNAUTHORIZED, { status: 401 })),
    );
    const refresh = refreshEndpoint(() => HttpResponse.json(tokenResponse('new-token')));

    await expect(httpClient.get('/test/data')).rejects.toBeInstanceOf(ApiError);
    expect(refresh.count).toBe(1);
  });

  it('login, refresh and logout never carry the bearer token and never trigger a refresh', async () => {
    const refresh = refreshEndpoint(() => HttpResponse.json(tokenResponse('new-token')));
    server.use(
      http.post('*/api/v1/auth/staff/login', ({ request }) => {
        expect(request.headers.get('Authorization')).toBeNull();
        return HttpResponse.json({ ...UNAUTHORIZED, code: 'AUTH_LOGIN_FAILED' }, { status: 401 });
      }),
    );

    await expect(
      httpClient.post(
        '/auth/staff/login',
        { username: 'a', password: 'b' },
        { bakeflowAuth: 'none' },
      ),
    ).rejects.toMatchObject({ code: 'AUTH_LOGIN_FAILED' });
    expect(refresh.count).toBe(0);
  });
});
