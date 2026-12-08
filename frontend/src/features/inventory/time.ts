const IST = new Intl.DateTimeFormat('en-IN', {
  timeZone: 'Asia/Kolkata',
  day: 'numeric',
  month: 'short',
  hour: '2-digit',
  minute: '2-digit',
  hour12: false,
});

/** A UTC instant shown in IST, for example "10 Dec, 14:30". */
export function formatIst(instant: string): string {
  return IST.format(new Date(instant));
}

/** The current IST time as a datetime-local value (YYYY-MM-DDTHH:mm). */
export function istNowLocal(now: Date = new Date()): string {
  const shifted = new Date(now.getTime() + 330 * 60_000);
  return shifted.toISOString().slice(0, 16);
}

/** Hours from now until the instant (negative when past), rounded down. */
export function hoursUntil(instant: string, now: Date = new Date()): number {
  return Math.floor((new Date(instant).getTime() - now.getTime()) / 3_600_000);
}
