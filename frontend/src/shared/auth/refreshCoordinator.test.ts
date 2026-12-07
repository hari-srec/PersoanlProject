import { http, HttpResponse } from 'msw';
import { describe, expect, it, vi } from 'vitest';
import { SESSION_ENDED, session, tokenResponse } from '../../test/msw/authFixtures';
import { server } from '../../test/msw/server';
import { ApiError } from '../lib/apiError';
import type { AuthChannel, AuthMessage } from './authChannel';
import { createAuthStore, type AuthStore } from './authStore';
import { requestRefresh } from './index';
import { createRefreshCoordinator, type LockManagerLike } from './refreshCoordinator';

/** Web Locks stand-in shared by "tabs": callbacks for the same lock name run strictly one after another. */
function createFakeLocks(): LockManagerLike {
  const tails = new Map<string, Promise<unknown>>();
  return {
    request<T>(name: string, callback: () => Promise<T>): Promise<T> {
      const previous = tails.get(name) ?? Promise.resolve();
      const run = previous.then(callback);
      tails.set(
        name,
        run.catch(() => undefined),
      );
      return run;
    },
  };
}

/** BroadcastChannel stand-in: a message reaches every OTHER tab's channel, like the real API. */
function createFakeBus() {
  const channels: { listeners: Set<(m: AuthMessage) => void> }[] = [];
  return {
    channel(): AuthChannel {
      const self = { listeners: new Set<(m: AuthMessage) => void>() };
      channels.push(self);
      return {
        post: (message) =>
          channels.filter((c) => c !== self).forEach((c) => c.listeners.forEach((l) => l(message))),
        subscribe(listener) {
          self.listeners.add(listener);
          return () => self.listeners.delete(listener);
        },
      };
    },
  };
}

function signedInStore(accessToken: string): AuthStore {
  const store = createAuthStore();
  store.setSession(session(accessToken));
  return store;
}

/** Counts real POST /api/v1/auth/staff/refresh requests reaching the (mock) server. */
function countRefreshRequests(respond: () => Response) {
  const calls = { count: 0 };
  server.use(
    http.post('*/api/v1/auth/staff/refresh', async () => {
      calls.count += 1;
      await new Promise((resolve) => setTimeout(resolve, 20)); // keep the request open while others wait
      return respond();
    }),
  );
  return calls;
}

describe('refresh coordinator', () => {
  it('runs only one refresh per page when several callers need one at the same time', async () => {
    const calls = countRefreshRequests(() => HttpResponse.json(tokenResponse('new-token')));
    const store = signedInStore('old-token');
    const coordinator = createRefreshCoordinator({
      store,
      requestRefresh,
      locks: createFakeLocks(),
      channel: null,
    });

    const results = await Promise.all([
      coordinator.refresh('old-token'),
      coordinator.refresh('old-token'),
      coordinator.refresh('old-token'),
    ]);

    expect(calls.count).toBe(1);
    expect(results).toEqual(['new-token', 'new-token', 'new-token']);
    expect(store.getAccessToken()).toBe('new-token');
  });

  it('two tabs needing a refresh at the same moment send exactly ONE /refresh request; the waiting tab reuses the new token', async () => {
    const calls = countRefreshRequests(() => HttpResponse.json(tokenResponse('new-token')));
    const locks = createFakeLocks(); // one origin = one lock manager
    const bus = createFakeBus();
    const tabA = signedInStore('tab-a-token');
    const tabB = signedInStore('tab-b-token');
    const coordinatorA = createRefreshCoordinator({
      store: tabA,
      requestRefresh,
      locks,
      channel: bus.channel(),
    });
    const coordinatorB = createRefreshCoordinator({
      store: tabB,
      requestRefresh,
      locks,
      channel: bus.channel(),
    });

    const [resultA, resultB] = await Promise.all([
      coordinatorA.refresh('tab-a-token'),
      coordinatorB.refresh('tab-b-token'),
    ]);

    expect(calls.count).toBe(1);
    expect(resultA).toBe('new-token');
    expect(resultB).toBe('new-token');
    expect(tabB.getAccessToken()).toBe('new-token');
  });

  it('a caller that gets the lock after another tab already refreshed reuses that token without a request', async () => {
    const calls = countRefreshRequests(() =>
      HttpResponse.json(tokenResponse('should-not-be-used')),
    );
    const bus = createFakeBus();
    const tabA = signedInStore('tab-a-token');
    const tabB = signedInStore('tab-b-token');
    createRefreshCoordinator({ store: tabA, requestRefresh, locks: null, channel: bus.channel() });
    const coordinatorB = createRefreshCoordinator({
      store: tabB,
      requestRefresh,
      locks: null,
      channel: bus.channel(),
    });
    const channelOfA = bus.channel();

    // tab A refreshed earlier and announced the new session
    channelOfA.post({ type: 'session', session: session('fresh-from-tab-a') });
    const result = await coordinatorB.refresh('tab-b-token');

    expect(result).toBe('fresh-from-tab-a');
    expect(calls.count).toBe(0);
  });

  it('serialises across tabs with the Web Lock: the second refresh starts only after the first finished', async () => {
    const order: string[] = [];
    const locks = createFakeLocks();
    let token = 0;
    const slowRefresh = vi.fn(async () => {
      const id = ++token;
      order.push(`start-${id}`);
      await new Promise((resolve) => setTimeout(resolve, 10));
      order.push(`end-${id}`);
      return session(`token-${id}`);
    });
    // no channel: each tab must refresh itself, but never at the same time
    const coordinatorA = createRefreshCoordinator({
      store: signedInStore('a'),
      requestRefresh: slowRefresh,
      locks,
      channel: null,
    });
    const coordinatorB = createRefreshCoordinator({
      store: signedInStore('b'),
      requestRefresh: slowRefresh,
      locks,
      channel: null,
    });

    await Promise.all([coordinatorA.refresh('a'), coordinatorB.refresh('b')]);

    expect(order).toEqual(['start-1', 'end-1', 'start-2', 'end-2']);
  });

  it('when the session has ended, signs out this tab and every other tab', async () => {
    countRefreshRequests(() => HttpResponse.json(SESSION_ENDED, { status: 401 }));
    const bus = createFakeBus();
    const tabA = signedInStore('a');
    const tabB = signedInStore('b');
    const coordinatorA = createRefreshCoordinator({
      store: tabA,
      requestRefresh,
      locks: null,
      channel: bus.channel(),
    });
    createRefreshCoordinator({ store: tabB, requestRefresh, locks: null, channel: bus.channel() });

    expect(await coordinatorA.refresh('a')).toBeNull();
    expect(tabA.getState().status).toBe('signed-out');
    expect(tabB.getState().status).toBe('signed-out');
  });

  it('a network error keeps a signed-in tab signed in but ends the start-up check as signed out', async () => {
    const failing = vi.fn(async () => {
      throw new ApiError({
        status: 0,
        code: 'NETWORK_ERROR',
        title: 'Network error',
        detail: 'offline',
      });
    });
    const signedIn = signedInStore('a');
    expect(
      await createRefreshCoordinator({
        store: signedIn,
        requestRefresh: failing,
        locks: null,
        channel: null,
      }).refresh('a'),
    ).toBeNull();
    expect(signedIn.getState().status).toBe('signed-in');

    const starting = createAuthStore();
    await createRefreshCoordinator({
      store: starting,
      requestRefresh: failing,
      locks: null,
      channel: null,
    }).refresh(null);
    expect(starting.getState().status).toBe('signed-out');
  });

  it('without the Web Locks API it still allows only one refresh per page', async () => {
    const calls = countRefreshRequests(() => HttpResponse.json(tokenResponse('new-token')));
    const coordinator = createRefreshCoordinator({
      store: signedInStore('old'),
      requestRefresh,
      locks: null,
      channel: null,
    });
    await Promise.all([coordinator.refresh('old'), coordinator.refresh('old')]);
    expect(calls.count).toBe(1);
  });
});
