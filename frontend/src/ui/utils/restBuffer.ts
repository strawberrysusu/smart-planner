import type { CalendarEvent } from '../types/calendar'
import { eventEndDate, minuteClock, originalEndTime } from './eventDay'

/** Start at the real end of the original event, not the displayed day's clipped segment. */
export function restAfter(event: CalendarEvent) {
  const startTime = originalEndTime(event)
  if (event.isAllDay || !startTime) return null
  const date = eventEndDate(event)
  const [h, m] = startTime.split(':').map(Number)
  const until = h * 60 + m + 15
  const next = new Date(`${date}T00:00:00Z`)
  if (until >= 1440) next.setUTCDate(next.getUTCDate() + 1)
  const endDate = next.toISOString().slice(0, 10)
  if (endDate > '2999-12-31') return null
  return { date, startTime, endDate, endTime: minuteClock(until % 1440) }
}
