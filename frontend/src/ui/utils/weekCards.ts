import type { EventDaySlice } from './eventDay.ts';
import { timeLanes } from './timeLanes.ts';

type Lane = ReturnType<typeof timeLanes>[number];
export type WeekGroup = { slices: EventDaySlice[]; end: number; limit: number };

export function weekCards(slices: EventDaySlice[], width: number) {
  const result: (Lane | WeekGroup)[] = [];
  for (const card of timeLanes(slices)) {
    // laneInsets가 각 카드의 양쪽에 1px씩 남긴다.
    if (card.columns === 1 || width / card.columns - 2 >= 24) {
      result.push(card);
      continue;
    }
    const { slice, limit } = card;
    const last = result.at(-1);
    const end = Math.max(slice.startMinute + 1, slice.endMinute);
    if (last && 'slices' in last && slice.startMinute < last.end) {
      last.slices.push(slice);
      last.end = Math.max(last.end, end);
      last.limit = Math.max(last.limit, limit);
    } else {
      result.push({ slices: [slice], end, limit });
    }
  }
  return result;
}
