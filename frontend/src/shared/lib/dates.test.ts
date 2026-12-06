import { describe, expect, it } from 'vitest';
import { formatDateTimeIst } from './dates';

describe('formatDateTimeIst', () => {
  it('converts UTC to IST as DD-MM-YYYY hh:mm:ss AM/PM', () => {
    expect(formatDateTimeIst('2026-12-06T10:00:00Z')).toBe('06-12-2026 03:30:00 PM');
  });

  it('moves to the next day after 18:30 UTC', () => {
    expect(formatDateTimeIst('2026-12-05T18:45:00Z')).toBe('06-12-2026 12:15:00 AM');
  });
});
