import type { EventDaySlice } from './eventDay.ts'

interface TimedCard {
  slice: EventDaySlice
  column: number
  columns: number
  limit: number
}

// slicesForDay가 시작 순서로 정렬한 하루 구간을 받아요. 끝 분은 포함하지 않으므로
// 10:00에 끝난 열은 10:00부터 다시 쓸 수 있어요. 종일 일정은 위쪽 전용 줄에 남겨요.
export function timeLanes(slices: readonly EventDaySlice[]) {
  const cards: TimedCard[] = []
  const lanes: TimedCard[] = []
  // 시작과 끝이 같은 옛 일정도 최소 1분은 선택 영역을 확보해요.
  const endOf = (slice: EventDaySlice) => Math.max(slice.endMinute, slice.startMinute + 1)
  let first = 0
  let end = 0

  // 이어서 겹치는 한 묶음은 최대 동시 일정 수로 같은 폭을 나눠요.
  function finish(nextStart: number) {
    for (let i = first; i < cards.length; i++) cards[i].columns = lanes.length
    // 짧은 카드의 최소 높이 때문에 다음 일정이 가려지지 않게 해요.
    for (const last of lanes) last.limit = nextStart
    first = cards.length
    lanes.length = 0
  }

  for (const slice of slices) {
    if (slice.event.isAllDay) continue
    if (slice.startMinute >= end) finish(slice.startMinute)
    const free = lanes.findIndex(card => endOf(card.slice) <= slice.startMinute)
    const column = free < 0 ? lanes.length : free
    if (free >= 0) lanes[free].limit = slice.startMinute
    const card = { slice, column, columns: 1, limit: 1440 }
    cards.push(card)
    lanes[column] = card
    end = Math.max(end, endOf(slice))
  }
  finish(1440)
  return cards
}

// 단독 카드는 기존 좌우 여백을 쓰고, 겹친 카드 사이에는 2px을 남겨요.
export function laneInsets(column: number, columns: number) {
  if (columns === 1) return {}
  return {
    left: `calc(${100 * column / columns}% + 1px)`,
    right: `calc(${100 * (columns - column - 1) / columns}% + 1px)`,
  }
}
