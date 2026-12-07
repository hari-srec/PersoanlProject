import { render, waitFor } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { StrictMode } from 'react';
import { beforeEach, describe, expect, it } from 'vitest';
import { authStore, resetStartupCheckForTests } from '../../../shared/auth';
import { SESSION_ENDED, tokenResponse } from '../../../test/msw/authFixtures';
import { server } from '../../../test/msw/server';
import { SessionStartup } from './SessionStartup';

describe('SessionStartup', () => {
  beforeEach(() => {
    authStore.reset();
    resetStartupCheckForTests();
  });

  it('restores the session from the refresh cookie exactly once, even under StrictMode', async () => {
    let calls = 0;
    server.use(
      http.post('*/api/v1/auth/staff/refresh', () => {
        calls += 1;
        return HttpResponse.json(tokenResponse('restored-token'));
      }),
    );

    render(
      <StrictMode>
        <SessionStartup />
      </StrictMode>,
    );

    await waitFor(() => expect(authStore.getState().status).toBe('signed-in'));
    expect(authStore.getAccessToken()).toBe('restored-token');
    expect(calls).toBe(1);
  });

  it('ends as signed out when there is no valid session', async () => {
    server.use(
      http.post('*/api/v1/auth/staff/refresh', () =>
        HttpResponse.json(SESSION_ENDED, { status: 401 }),
      ),
    );
    render(<SessionStartup />);
    await waitFor(() => expect(authStore.getState().status).toBe('signed-out'));
  });
});
