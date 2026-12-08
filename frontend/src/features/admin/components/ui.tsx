import type { InputHTMLAttributes, ReactNode } from 'react';
import { forwardRef } from 'react';
import type { ApiError } from '../../../shared/lib/apiError';

export const buttonClass =
  'bg-crust-600 hover:bg-crust-500 rounded-md px-4 py-2 text-sm font-medium text-white disabled:opacity-60';
export const secondaryButtonClass =
  'border-crust-600 text-crust-600 hover:bg-cream-200 rounded-md border px-3 py-1.5 text-sm font-medium disabled:opacity-60';

type FieldProps = InputHTMLAttributes<HTMLInputElement> & {
  label: string;
  error?: string | undefined;
};

/** Labelled text input with an error line (works with react-hook-form's register). */
export const Field = forwardRef<HTMLInputElement, FieldProps>(function Field(
  { label, error, id, ...input },
  ref,
) {
  const inputId = id ?? input.name;
  return (
    <div>
      <label htmlFor={inputId} className="text-cocoa-900 block text-sm font-medium">
        {label}
      </label>
      <input
        id={inputId}
        ref={ref}
        className="border-crust-400 read-only:bg-cream-100 mt-1 w-full rounded-md border px-3 py-2"
        aria-invalid={error ? true : undefined}
        {...input}
      />
      {error && <p className="text-berry-600 mt-1 text-sm">{error}</p>}
    </div>
  );
});

export function PageTitle({ children, actions }: { children: ReactNode; actions?: ReactNode }) {
  return (
    <div className="mb-6 flex items-center gap-3">
      <h1 className="text-cocoa-900 text-2xl font-bold">{children}</h1>
      <div className="ml-auto flex gap-2">{actions}</div>
    </div>
  );
}

/**
 * Shows a server error. A stale version (409 SHARED_CONFLICT) gets the reload hint of plan §5; field errors are
 * listed. 403/422 show the server's message (for example "You cannot change your own role…").
 */
export function ErrorNotice({
  error,
  onReload,
}: {
  error: ApiError | null;
  onReload?: () => void;
}) {
  if (!error) {
    return null;
  }
  if (error.code === 'SHARED_CONFLICT') {
    return (
      <div
        role="alert"
        className="bg-berry-50 text-berry-600 flex items-center gap-3 rounded-md p-3 text-sm"
      >
        Someone else changed this; reload to see the latest version.
        {onReload && (
          <button type="button" className={secondaryButtonClass} onClick={onReload}>
            Reload
          </button>
        )}
      </div>
    );
  }
  if (error.code === 'ORGANIZATION_BRANCH_ACCESS_DENIED') {
    return (
      <p role="alert" className="bg-berry-50 text-berry-600 rounded-md p-3 text-sm">
        You are not assigned to this branch.
      </p>
    );
  }
  return (
    <div role="alert" className="bg-berry-50 text-berry-600 rounded-md p-3 text-sm">
      <p>{error.message}</p>
      {error.fieldErrors.length > 0 && (
        <ul className="mt-1 list-disc pl-5">
          {error.fieldErrors.map((f) => (
            <li key={`${f.field}-${f.message}`}>
              {f.field}: {f.message}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
