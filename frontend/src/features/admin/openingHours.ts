import type { OpeningHours } from './types';

export const DAY_NAMES = [
  'Monday',
  'Tuesday',
  'Wednesday',
  'Thursday',
  'Friday',
  'Saturday',
  'Sunday',
];

/** Validates a week like the server (ADR-046): seven days, closed without times, open with opensAt < closesAt. */
export function validateWeek(week: OpeningHours[]): string | null {
  if (week.length !== 7) {
    return 'Enter all seven days.';
  }
  for (const day of week) {
    const name = DAY_NAMES[day.dayOfWeek - 1] ?? `Day ${day.dayOfWeek}`;
    if (!day.closed && (!day.opensAt || !day.closesAt)) {
      return `${name}: enter opening and closing times, or mark the day as closed.`;
    }
    if (!day.closed && day.opensAt && day.closesAt && day.opensAt >= day.closesAt) {
      return `${name}: closing time must be after opening time (no overnight opening).`;
    }
  }
  return null;
}

export function defaultWeek(): OpeningHours[] {
  return DAY_NAMES.map((_, i) => ({
    dayOfWeek: i + 1,
    closed: false,
    opensAt: '07:00',
    closesAt: '21:00',
  }));
}
