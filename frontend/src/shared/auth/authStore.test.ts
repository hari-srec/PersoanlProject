import { afterEach, describe, expect, it, vi } from 'vitest';
import { session } from '../../test/msw/authFixtures';
import { createAuthStore } from './authStore';

describe('auth store', () => {
  afterEach(() => {
    localStorage.clear();
    sessionStorage.clear();
  });

  it('starts checking, notifies subscribers, and signs out', () => {
    const store = createAuthStore();
    const listener = vi.fn();
    store.subscribe(listener);
    expect(store.getState().status).toBe('checking');

    store.setSession(session('t1'));
    expect(store.getState().status).toBe('signed-in');
    expect(store.getAccessToken()).toBe('t1');

    store.signOut();
    expect(store.getState()).toEqual({ status: 'signed-out', session: null });
    expect(listener).toHaveBeenCalledTimes(2);
  });

  it('never writes the session to localStorage or sessionStorage (ADR-024)', () => {
    const setItem = vi.spyOn(Storage.prototype, 'setItem');
    const store = createAuthStore();
    store.setSession(session('secret-access-token'));
    expect(setItem).not.toHaveBeenCalled();
    expect(JSON.stringify({ ...localStorage, ...sessionStorage })).not.toContain(
      'secret-access-token',
    );
  });
});
