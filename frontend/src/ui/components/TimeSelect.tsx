import React from 'react';
import { formatTime12h, minutesToTime } from '../utils/calendarUtils';

const quarters = Array.from({ length: 96 }, (_, index) => minutesToTime(index * 15));

export function TimeSelect({ value, onChange, empty, label }: {
  value: string;
  onChange: (value: string) => void;
  empty?: string;
  label: string;
}): React.JSX.Element | null {
  // Keep imported minute-precision times until the user changes them.
  const options = value && !quarters.includes(value) ? [...quarters, value].sort() : quarters;
  return (
    <select data-time="" aria-label={label} value={value} onChange={e => onChange(e.target.value)}
      className="w-full min-w-0 rounded border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container-low px-2 py-2 text-body-md tabular-nums">
      {empty && <option value="">{empty}</option>}
      {options.map(time => <option key={time} value={time}>{formatTime12h(time)}</option>)}
    </select>
  );
}
