import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeEach, describe, expect, it } from 'vitest';
import { routes } from '../../../app/routes';
import { authStore } from '../../../shared/auth';
import { session, staffProfile, tokenResponse } from '../../../test/msw/authFixtures';
import { server } from '../../../test/msw/server';
import { renderRoutes } from '../../../test/renderWithProviders';

async function submit(current: string, next: string, confirm = next) {
  const user = userEvent.setup();
  await user.type(screen.getByLabelText('Current password'), current);
  await user.type(screen.getByLabelText('New password'), next);
  await user.type(screen.getByLabelText('Repeat new password'), confirm);
  await user.click(screen.getByRole('button', { name: 'Change password' }));
}

describe('ChangePasswordPage', () => {
  beforeEach(() =>
    authStore.setSession(session('old', staffProfile({ passwordChangeRequired: true }))),
  );

  it('keeps a user who must change the password on this page', async () => {
    const { router } = renderRoutes(routes, '/');
    await waitFor(() => expect(router.state.location.pathname).toBe('/account/password'));
    expect(
      screen.getByText('You must choose a new password before you continue.'),
    ).toBeInTheDocument();
  });

  it('checks that the two new passwords match', async () => {
    renderRoutes(routes, '/account/password');
    await submit('warm bread at dawn', 'cardamom rusk for night', 'something else entirely');
    expect(await screen.findByText('The two new passwords do not match')).toBeInTheDocument();
  });

  it('shows every policy rule the server reports', async () => {
    server.use(
      http.post('*/api/v1/auth/staff/me/password', () =>
        HttpResponse.json(
          {
            status: 400,
            code: 'AUTH_PASSWORD_POLICY_VIOLATION',
            title: 'Password does not meet the policy',
            detail: 'The new password does not meet the password rules.',
            errors: [
              { field: 'newPassword', message: 'must be at least 12 characters' },
              { field: 'newPassword', message: 'must not be one character repeated' },
            ],
          },
          { status: 400 },
        ),
      ),
    );
    renderRoutes(routes, '/account/password');
    await submit('warm bread at dawn', 'aaaa');
    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('New password must be at least 12 characters.');
    expect(alert).toHaveTextContent('New password must not be one character repeated.');
  });

  it('on success stores the new session (no longer forced) and goes home', async () => {
    server.use(
      http.post('*/api/v1/auth/staff/me/password', () =>
        HttpResponse.json(tokenResponse('after-change')),
      ),
    );
    const { router } = renderRoutes(routes, '/account/password');
    await submit('warm bread at dawn', 'cardamom rusk for the night shift');
    await waitFor(() => expect(router.state.location.pathname).toBe('/'));
    expect(authStore.getAccessToken()).toBe('after-change');
    expect(authStore.getState().session?.user.passwordChangeRequired).toBe(false);
  });
});
