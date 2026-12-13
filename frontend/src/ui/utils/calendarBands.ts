import { addDays } from '../../dates.ts'
import type { CalendarEvent } from '../types/calendar.ts'
import { eventEndDate, originalEndTime } from './eventDay.ts'

export type CalendarBand = {
  event: CalendarEvent
  first: number
  last: number
  lane: number
  fromPrevious: boolean
  intoNext: boolean
}

// 12일 00:00에 끝나는 일정은 11일까지만 점유해요. 종일은 끝 날짜도 포함해요.
export function lastCalendarDay(event: CalendarEvent) {
  const end = eventEndDate(event)
  return !event.isAllDay && end > event.date && originalEndTime(event) === '00:00' ? addDays(end, -1) : end
}

// 월간은 여러 날 일정만, 주간의 종일 줄은 하루짜리도 포함해요.
// 제목이 같더라도 원본이 다르면 별도 막대예요. 주 단위로만 끊고 주 안에서는 같은 줄을 유지해요.
export function calendarBands(events: CalendarEvent[], dates: string[], mode: 'month' | 'allDay') {
  const bands: CalendarBand[] = []
  const ids = new Set<string>()
  const firstDay = dates[0], lastDay = dates[dates.length - 1]
  for (const event of events) {
    if (event.date > lastDay || (mode === 'allDay' && !event.isAllDay) || ids.has(event.id)) continue
    const end = lastCalendarDay(event)
    if (end < firstDay || (mode === 'month' && end === event.date)) continue
    const first = event.date < firstDay ? 0 : dates.indexOf(event.date)
    const last = end > lastDay ? dates.length - 1 : dates.indexOf(end)
    if (first < 0 || last < first) continue
    ids.add(event.id)
    bands.push({ event, first, last, lane: 0, fromPrevious: event.date < firstDay, intoNext: end > lastDay })
  }
  bands.sort((a,b) => a.first - b.first || Number(b.fromPrevious) - Number(a.fromPrevious) ||
    b.last - a.last || a.event.startTime.localeCompare(b.event.startTime) || a.event.id.localeCompare(b.event.id))
  const ends: number[] = []
  const visible = dates.map(() => 0)
  for (const band of bands) {
    let lane = ends.findIndex(end => end < band.first)
    if (lane < 0) lane = ends.length
    ends[lane] = band.last
    band.lane = lane
    if (mode === 'month' && lane >= 3) continue
    for (let col = band.first; col <= band.last; col++) visible[col]++
  }
  return { bands: mode === 'month' ? bands.filter(band => band.lane < 3) : bands, ids, visible }
}
