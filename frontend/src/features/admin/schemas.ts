import { z } from 'zod';

const required = (label: string, max: number) =>
  z.string().trim().min(1, `Enter the ${label}`).max(max, `At most ${max} characters`);

/** Mirrors organization-api.md §4; the server re-validates (GSTIN check digit is server-side). */
export const organizationSchema = z.object({
  legalName: required('legal name', 200),
  displayName: required('display name', 150),
  gstin: z
    .string()
    .trim()
    .toUpperCase()
    .regex(
      /^33[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$/,
      'Enter a Tamil Nadu GSTIN (15 characters, starting 33)',
    ),
  line1: required('address', 150),
  line2: z.string().trim().max(150),
  city: required('city', 80),
  pincode: z.string().regex(/^[1-9][0-9]{5}$/, 'Six digits, not starting with 0'),
  phone: z
    .string()
    .trim()
    .regex(/^\+[1-9][0-9]{7,14}$/, 'E.164 format, for example +914423456789'),
  email: z.string().trim().email('Enter a valid email address').max(254),
});
export type OrganizationForm = z.infer<typeof organizationSchema>;

export const branchSchema = z.object({
  code: z.string().regex(/^[A-Z]{3}$/, 'Exactly three capital letters, for example ANN'),
  name: required('name', 100),
  line1: required('address', 150),
  line2: z.string().trim().max(150),
  city: required('city', 80),
  pincode: z.string().regex(/^[1-9][0-9]{5}$/, 'Six digits, not starting with 0'),
  phone: z
    .string()
    .trim()
    .regex(/^\+[1-9][0-9]{7,14}$/, 'E.164 format, for example +914426161234'),
  hasPickup: z.boolean(),
  hasDelivery: z.boolean(),
});
export type BranchForm = z.infer<typeof branchSchema>;

export const staffCreateSchema = z.object({
  username: z
    .string()
    .trim()
    .regex(/^[A-Za-z0-9][A-Za-z0-9._-]{2,49}$/, '3–50 letters, digits, “.”, “_” or “-”'),
  fullName: required('full name', 150),
  email: z.union([z.literal(''), z.string().trim().email('Enter a valid email address').max(254)]),
});
export type StaffCreateForm = z.infer<typeof staffCreateSchema>;

export const settingsSchema = z
  .object({
    adjustmentApprovalQtyThreshold: z.coerce.number().int().min(0).max(10_000),
    adjustmentApprovalValueThreshold: z
      .string()
      .regex(/^\d{1,7}(\.\d{1,2})?$/, 'Amount in ₹, up to two decimals'),
    checkoutReservationMinutes: z.coerce.number().int().min(5).max(60),
    onlineSaleCutoffMinutes: z.coerce.number().int().min(0).max(1440),
    nearExpiryHours: z.coerce.number().int().min(1).max(72),
    noShowRefundPolicy: z.enum(['FULL_REFUND', 'PARTIAL_REFUND', 'NO_REFUND']),
    noShowRefundPercent: z.string(),
  })
  .superRefine((value, ctx) => {
    if (value.noShowRefundPolicy === 'PARTIAL_REFUND') {
      const percent = Number(value.noShowRefundPercent);
      if (
        !/^\d{1,2}(\.\d{1,2})?$/.test(value.noShowRefundPercent) ||
        percent <= 0 ||
        percent >= 100
      ) {
        ctx.addIssue({
          code: 'custom',
          path: ['noShowRefundPercent'],
          message: 'Between 0 and 100 (exclusive)',
        });
      }
    }
  });
export type SettingsFormInput = z.input<typeof settingsSchema>;
export type SettingsForm = z.output<typeof settingsSchema>;
