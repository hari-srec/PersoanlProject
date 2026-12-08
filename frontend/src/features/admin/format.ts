import { formatDateTimeIst } from '../../shared/lib/dates';

/** IST display of an optional instant (shared/lib/dates); "—" when missing. */
export function formatInstant(iso: string | null): string {
  return iso ? formatDateTimeIst(iso) : '—';
}
