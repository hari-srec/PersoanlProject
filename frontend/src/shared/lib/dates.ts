/** Display helpers: instants arrive in UTC and are shown in India Standard Time (ADR-005, NFR-49). */
const IST_DATE_TIME = new Intl.DateTimeFormat('en-IN', {
  timeZone: 'Asia/Kolkata',
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
  second: '2-digit',
  hour12: true,
});

/** Formats an ISO-8601 instant as `DD-MM-YYYY hh:mm:ss AM/PM` in IST, for example `06-12-2026 03:30:00 PM`. */
export function formatDateTimeIst(isoInstant: string): string {
  const parts = Object.fromEntries(
    IST_DATE_TIME.formatToParts(new Date(isoInstant)).map((part) => [part.type, part.value]),
  );
  return `${parts.day}-${parts.month}-${parts.year} ${parts.hour}:${parts.minute}:${parts.second} ${String(
    parts.dayPeriod,
  ).toUpperCase()}`;
}
