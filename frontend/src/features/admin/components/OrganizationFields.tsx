import type { FieldErrors, UseFormRegister } from 'react-hook-form';
import type { OrganizationForm } from '../schemas';
import { Field } from './ui';

/** The organization profile inputs, shared by "own organization" and the platform pages. */
export function OrganizationFields({
  register,
  errors,
  readOnly,
}: {
  register: UseFormRegister<OrganizationForm>;
  errors: FieldErrors<OrganizationForm>;
  readOnly: boolean;
}) {
  const field = (
    name: keyof OrganizationForm,
    label: string,
    extra: Record<string, string> = {},
  ) => (
    <Field
      label={label}
      readOnly={readOnly}
      error={errors[name]?.message}
      {...extra}
      {...register(name)}
    />
  );
  return (
    <div className="grid gap-4 sm:grid-cols-2">
      {field('legalName', 'Legal name')}
      {field('displayName', 'Display name')}
      {field('gstin', 'GSTIN')}
      {field('phone', 'Phone', { type: 'tel' })}
      {field('email', 'Email', { type: 'email' })}
      {field('line1', 'Address line 1')}
      {field('line2', 'Address line 2')}
      {field('city', 'City')}
      {field('pincode', 'PIN code', { inputMode: 'numeric' })}
    </div>
  );
}
