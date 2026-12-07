import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Navigate, useNavigate, useSearchParams } from 'react-router';
import { startSession, toSession } from '../../../shared/auth';
import { toApiError } from '../../../shared/lib/apiError';
import { authApi } from '../api/authApi';
import { CHANGE_PASSWORD_PATH } from '../components/RequireAuth';
import { useAuthState } from '../hooks/useAuthState';
import { safeReturnTo } from '../returnTo';
import { loginSchema, type LoginForm } from '../schemas';

/** Staff sign-in (auth-api.md §4). Every failure shows the server's one generic message (OQ-33). */
export function LoginPage() {
  const { status } = useAuthState();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const returnTo = safeReturnTo(params.get('returnTo'));
  const [serverError, setServerError] = useState<string | null>(null);
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<LoginForm>({ resolver: zodResolver(loginSchema) });

  if (status === 'signed-in') {
    return <Navigate to={returnTo} replace />;
  }

  const onSubmit = async (values: LoginForm) => {
    setServerError(null);
    try {
      const response = await authApi.login(values.username, values.password);
      startSession(toSession(response));
      await navigate(response.user.passwordChangeRequired ? CHANGE_PASSWORD_PATH : returnTo, {
        replace: true,
      });
    } catch (error) {
      setServerError(toApiError(error).message);
    }
  };

  return (
    <section className="mx-auto max-w-sm">
      <h1 className="text-cocoa-900 mb-6 text-2xl font-bold">Sign in</h1>
      <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-4">
        <div>
          <label htmlFor="username" className="text-cocoa-900 block text-sm font-medium">
            Username
          </label>
          <input
            id="username"
            autoComplete="username"
            autoCapitalize="none"
            className="border-crust-400 mt-1 w-full rounded-md border px-3 py-2"
            aria-invalid={errors.username ? true : undefined}
            {...register('username')}
          />
          {errors.username && (
            <p className="text-berry-600 mt-1 text-sm">{errors.username.message}</p>
          )}
        </div>
        <div>
          <label htmlFor="password" className="text-cocoa-900 block text-sm font-medium">
            Password
          </label>
          <input
            id="password"
            type="password"
            autoComplete="current-password"
            className="border-crust-400 mt-1 w-full rounded-md border px-3 py-2"
            aria-invalid={errors.password ? true : undefined}
            {...register('password')}
          />
          {errors.password && (
            <p className="text-berry-600 mt-1 text-sm">{errors.password.message}</p>
          )}
        </div>
        {serverError && (
          <p role="alert" className="bg-berry-50 text-berry-600 rounded-md p-3 text-sm">
            {serverError}
          </p>
        )}
        <button
          type="submit"
          disabled={isSubmitting}
          className="bg-crust-600 hover:bg-crust-500 w-full rounded-md px-4 py-2 font-medium text-white disabled:opacity-60"
        >
          {isSubmitting ? 'Signing in…' : 'Sign in'}
        </button>
      </form>
    </section>
  );
}
