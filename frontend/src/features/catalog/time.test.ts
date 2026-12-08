import { describe, expect, it } from 'vitest';
import { formatRupees, istLocalToInstant, istToday } from './time';

describe('catalog time helpers', () => {
  it('treats entered times as IST and sends UTC instants', () => {
    expect(istLocalToInstant('2026-12-15T09:00')).toBe('2026-12-15T03:30:00.000Z');
    expect(istLocalToInstant('2026-12-16T00:00')).toBe('2026-12-15T18:30:00.000Z');
    expect(istLocalToInstant('')).toBeNull();
  });

  it('computes the IST business date across the UTC day boundary', () => {
    expect(istToday(new Date('2026-12-15T18:29:59Z'))).toBe('2026-12-15');
    expect(istToday(new Date('2026-12-15T18:30:00Z'))).toBe('2026-12-16');
    expect(formatRupees('179.50')).toBe('₹179.50');
    expect(formatRupees(null)).toBe('—');
  });
});
