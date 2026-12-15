import type { CalendarEvent } from '../types/calendar.ts'

const DAY = 1440
const DAY_MS = 86400000

export interface EventDaySlice {
  event: CalendarEvent
  date: string
  startMinute: number
  endMinute: number
}

// sourceEndTime이 null이면 '종료 미정'이므로 화면에서 임시로 채운 시각을 실제 종료로 쓰지 않아요.
export function originalEndTime(event: CalendarEvent) {
  return event.sourceEndTime === undefined ? event.endTime || null : event.sourceEndTime
}

function minute(clock: string) {
  const [h, m] = clock.split(':')
  return Number(h) * 60 + Number(m)
}

export function eventEndDate(event: CalendarEvent): string {
  const end = originalEndTime(event)
  if (!event.isAllDay && !end) return event.date
  if (event.endDate) return event.endDate
  if (!event.isAllDay && end && minute(end) < minute(event.startTime)) {
    const next = new Date(`${event.date}T00:00:00Z`)
    next.setUTCDate(next.getUTCDate() + 1)
    return next.toISOString().slice(0, 10)
  }
  return event.date
}

export function eventSliceOnDay(event: CalendarEvent, iso: string): EventDaySlice | null {
  if (iso < event.date) return null
  const last = eventEndDate(event)
  if (iso > last) return null
  if (event.isAllDay) return { event, date: iso, startMinute: 0, endMinute: DAY }
  const startMinute = iso === event.date ? minute(event.startTime) : 0
  const end = originalEndTime(event)
  const endMinute = iso < last ? DAY : end ? minute(end) : Math.min(DAY, startMinute + 60)
  if (endMinute <= startMinute && iso !== event.date) return null
  return { event, date: iso, startMinute, endMinute: Math.max(startMinute, endMinute) }
}

export function eventsForDay(events: readonly CalendarEvent[], iso: string): CalendarEvent[] {
  return events.filter(event => eventSliceOnDay(event, iso) !== null)
}

export function slicesForDay(events: readonly CalendarEvent[], iso: string): EventDaySlice[] {
  const result: EventDaySlice[] = []
  for (const event of events) {
    const slice = eventSliceOnDay(event, iso)
    if (slice) result.push(slice)
  }
  return result.sort((a, b) => Number(!!b.event.isAllDay) - Number(!!a.event.isAllDay) || a.startMinute - b.startMinute)
}

export function spoonsForSlice(slice: EventDaySlice): number {
  const { event, date, startMinute, endMinute } = slice
  if (event.isAllDay) return 0
  const last = eventEndDate(event)
  if (last === event.date) return event.spoons
  const initial = minute(event.startTime)
  const firstMs = Date.parse(event.date)
  const duration = (Date.parse(last) - firstMs) / DAY_MS * DAY + minute(originalEndTime(event)!) - initial
  const before = (Date.parse(date) - firstMs) / DAY_MS * DAY + startMinute - initial
  const rounded = (minutes: number) => Math.round(Math.abs(event.spoons) * 10 * minutes / duration)
  return Math.sign(event.spoons) * (rounded(before + endMinute - startMinute) - rounded(before)) / 10
}

export function minuteClock(value: number) {
  return `${String(Math.floor(value / 60)).padStart(2, '0')}:${String(value % 60).padStart(2, '0')}`
}

export function isMonthQuery(query: string): boolean {
  return /^\d{4}-(0[1-9]|1[0-2])$/.test(query)
}

export function occupiedMonthDate(event: CalendarEvent, month: string): string | null {
  const first = month + '-01'
  const candidate = event.date > first ? event.date : first
  return candidate.startsWith(month + '-') && eventSliceOnDay(event, candidate) ? candidate : null
}

export function matchesOccupiedDate(event: CalendarEvent, query: string): boolean {
  if (isMonthQuery(query)) return occupiedMonthDate(event, query) !== null
  if (/^\d{4}-\d{2}-\d{2}$/.test(query)) {
    const dt = new Date(query + 'T00:00:00Z')
    return !Number.isNaN(dt.getTime()) && dt.toISOString().startsWith(query) && !!eventSliceOnDay(event, query)
  }
  const match = /^(\d{1,2})[월月]\s*(\d{1,2})[일日]$/.exec(query)
  if (!match) return false
  const month = match[1].padStart(2, '0'), day = match[2].padStart(2, '0')
  const firstYear = Number(event.date.slice(0, 4)), lastYear = Number(eventEndDate(event).slice(0, 4))
  for (let year = firstYear; year <= Math.min(lastYear, firstYear + 8); year++) {
    const iso = `${String(year).padStart(4, '0')}-${month}-${day}`
    const dt = new Date(`${iso}T00:00:00Z`)
    if (!Number.isNaN(dt.getTime()) && dt.toISOString().startsWith(iso) && eventSliceOnDay(event, iso)) return true
  }
  return false
}
