import { z } from 'zod';

export const loginSchema = z.object({
  username: z.string().trim().min(1, 'Enter your username').max(50, 'At most 50 characters'),
  password: z.string().min(1, 'Enter your password').max(64, 'At most 64 characters'),
});
export type LoginForm = z.infer<typeof loginSchema>;

/** Only presence and confirmation are checked here; the server applies the full password policy. */
export const changePasswordSchema = z
  .object({
    currentPassword: z.string().min(1, 'Enter your current password'),
    newPassword: z.string().min(1, 'Enter a new password'),
    confirmPassword: z.string().min(1, 'Repeat the new password'),
  })
  .refine((values) => values.newPassword === values.confirmPassword, {
    path: ['confirmPassword'],
    message: 'The two new passwords do not match',
  });
export type ChangePasswordForm = z.infer<typeof changePasswordSchema>;
