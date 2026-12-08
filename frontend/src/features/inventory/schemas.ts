import { z } from 'zod';

/** Receive-stock form (inventory-api.md §3). Inputs stay strings; the page converts them on submit. */
export const receiptSchema = z.object({
  variantId: z.string().min(1, 'Choose a product'),
  quantity: z
    .string()
    .regex(/^[1-9][0-9]{0,5}$/, 'Enter a whole number of units')
    .refine((v) => Number(v) <= 100_000, 'At most 100000 units'),
  manufacturedAt: z.string().min(1, 'Enter when it was made'),
  expiresAt: z.string(),
  supplierLot: z
    .string()
    .regex(/^([A-Za-z0-9][A-Za-z0-9 ./_-]{0,59})?$/, 'Letters, digits, spaces and . / _ - only'),
});
export type ReceiptForm = z.infer<typeof receiptSchema>;
