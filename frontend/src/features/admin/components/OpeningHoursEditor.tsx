import type { OpeningHours } from '../types';
import { DAY_NAMES } from '../openingHours';
/** Seven rows: closed checkbox and two time inputs (IST). */
export function OpeningHoursEditor({
  week,
  onChange,
  readOnly = false,
}: {
  week: OpeningHours[];
  onChange: (week: OpeningHours[]) => void;
  readOnly?: boolean;
}) {
  const update = (index: number, patch: Partial<OpeningHours>) =>
    onChange(week.map((day, i) => (i === index ? { ...day, ...patch } : day)));
  return (
    <table className="w-full text-sm">
      <thead>
        <tr className="text-cocoa-700 text-left">
          <th className="py-1">Day</th>
          <th>Closed</th>
          <th>Opens</th>
          <th>Closes</th>
        </tr>
      </thead>
      <tbody>
        {week.map((day, index) => {
          const name = DAY_NAMES[day.dayOfWeek - 1] ?? String(day.dayOfWeek);
          return (
            <tr key={day.dayOfWeek}>
              <td className="py-1">{name}</td>
              <td>
                <input
                  type="checkbox"
                  aria-label={`${name} closed`}
                  checked={day.closed}
                  disabled={readOnly}
                  onChange={(e) =>
                    update(
                      index,
                      e.target.checked
                        ? { closed: true, opensAt: null, closesAt: null }
                        : { closed: false, opensAt: '07:00', closesAt: '21:00' },
                    )
                  }
                />
              </td>
              <td>
                <input
                  type="time"
                  aria-label={`${name} opens`}
                  value={day.opensAt ?? ''}
                  disabled={readOnly || day.closed}
                  onChange={(e) => update(index, { opensAt: e.target.value || null })}
                />
              </td>
              <td>
                <input
                  type="time"
                  aria-label={`${name} closes`}
                  value={day.closesAt ?? ''}
                  disabled={readOnly || day.closed}
                  onChange={(e) => update(index, { closesAt: e.target.value || null })}
                />
              </td>
            </tr>
          );
        })}
      </tbody>
    </table>
  );
}
