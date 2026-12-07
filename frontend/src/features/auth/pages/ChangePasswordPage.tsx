import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useNavigate } from 'react-router';
import { startSession, toSession } from '../../../shared/auth';
import { toApiError } from '../../../shared/lib/apiError';
import { authApi } from '../api/authApi';
import { useAuthState } from '../hooks/useAuthState';
import { changePasswordSchema, type ChangePasswordForm } from '../schemas';

/**
 * Change own password (auth-api.md §8). Forced after the first login of a bootstrap account. On success the server
 * signs out all other sessions and returns a new one.
 */
export function ChangePasswordPage() {
  const { session } = useAuthState();
  const navigate = useNavigate();
  const [serverError, setServerError] = useState<string | null>(null);
  const [policyMessages, setPolicyMessages] = useState<string[]>([]);
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<ChangePasswordForm>({ resolver: zodResolver(changePasswordSchema) });

  const onSubmit = async (values: ChangePasswordForm) => {
    setServerError(null);
    setPolicyMessages([]);
    try {
      const response = await authApi.changePassword(values.currentPassword, values.newPassword);
      startSession(toSession(response));
      await navigate('/', { replace: true });
    } catch (error) {
      const apiError = toApiError(error);
      if (apiError.code === 'AUTH_PASSWORD_POLICY_VIOLATION') {
        setPolicyMessages(apiError.fieldErrors.map((e) => `New password ${e.message}.`));
      } else {
        setServerError(apiError.message);
      }
    }
  };

  return (
    <section className="mx-auto max-w-md">
      <h1 className="text-cocoa-900 mb-2 text-2xl font-bold">Change your password</h1>
      {session?.user.passwordChangeRequired && (
        <p className="text-cocoa-700 mb-4 text-sm">
          You must choose a new password before you continue.
        </p>
      )}
      <p className="text-cocoa-700 mb-6 text-sm">
        Use at least 12 characters. A few unrelated words work well, for example “cardamom rusk for
        the night shift”.
      </p>
      <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-4">
        {(
          [
            ['currentPassword', 'Current password', 'current-password'],
            ['newPassword', 'New password', 'new-password'],
            ['confirmPassword', 'Repeat new password', 'new-password'],
          ] as const
        ).map(([name, label, autoComplete]) => (
          <div key={name}>
            <label htmlFor={name} className="text-cocoa-900 block text-sm font-medium">
              {label}
            </label>
            <input
              id={name}
              type="password"
              autoComplete={autoComplete}
              className="border-crust-400 mt-1 w-full rounded-md border px-3 py-2"
              aria-invalid={errors[name] ? true : undefined}
              {...register(name)}
            />
            {errors[name] && <p className="text-berry-600 mt-1 text-sm">{errors[name]?.message}</p>}
          </div>
        ))}
        {policyMessages.length > 0 && (
          <ul
            role="alert"
            className="bg-berry-50 text-berry-600 list-disc rounded-md p-3 pl-8 text-sm"
          >
            {policyMessages.map((message) => (
              <li key={message}>{message}</li>
            ))}
          </ul>
        )}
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
          {isSubmitting ? 'Saving…' : 'Change password'}
        </button>
      </form>
    </section>
  );
}
