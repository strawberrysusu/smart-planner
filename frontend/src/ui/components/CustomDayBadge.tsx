import { colorOf } from '../../labelColors';
import type { Label } from '../../types';

// 짧은 일정 카드의 제목을 가리지 않도록 날짜마다 한 번만 그려요.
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
