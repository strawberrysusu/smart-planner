import type { EventDaySlice } from './eventDay.ts'

interface TimedCard {
  slice: EventDaySlice
  column: number
  columns: number
  limit: number
}

export function timeLanes(slices: readonly EventDaySlice[]) {
  const cards: TimedCard[] = []
  const lanes: TimedCard[] = []
  const endOf = (slice: EventDaySlice) => Math.max(slice.endMinute, slice.startMinute + 1)
  let first = 0
  let end = 0

  function finish(nextStart: number) {
    for (let i = first; i < cards.length; i++) cards[i].columns = lanes.length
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

export function laneInsets(column: number, columns: number) {
  if (columns === 1) return {}
  return {
    left: `calc(${100 * column / columns}% + 1px)`,
    right: `calc(${100 * (columns - column - 1) / columns}% + 1px)`,
  }
}
