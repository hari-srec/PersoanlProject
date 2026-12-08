/**
 * Effective times are entered in IST (the business time zone) and sent as UTC instants. An empty value means "now"
 * for prices and costs.
 */
export function istLocalToInstant(local: string): string | null {
  if (!local) {
    return null;
  }
  const withSeconds = local.length === 16 ? `${local}:00` : local;
  return new Date(`${withSeconds}+05:30`).toISOString();
}

/** Today's IST date as YYYY-MM-DD. */
export function istToday(now: Date = new Date()): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata' }).format(now);
}

export function formatRupees(amount: string | null): string {
  return amount === null ? '—' : `₹${amount}`;
}
