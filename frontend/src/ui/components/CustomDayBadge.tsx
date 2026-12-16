import { colorOf } from '../../labelColors';
import type { Label } from '../../types';

export function CustomDayBadge({ label }: { label: Pick<Label, 'name' | 'color'> }) {
  const { bg, fg } = colorOf(label.color);
  return (
    <span
      title={label.name}
      style={{ backgroundColor: bg, color: fg }}
      className="block w-fit max-w-full shrink-0 rounded-md px-1 sm:px-1.5 py-0.5 font-label text-[0.625rem] sm:text-[0.6875rem] font-semibold leading-tight break-all"
    >
      {label.name}
    </span>
  );
}
