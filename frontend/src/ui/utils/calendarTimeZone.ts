import type { TimeZoneId } from '../../settingsPreferences.ts'
import type { CalendarEvent } from '../types/calendar.ts'
import { eventEndDate, originalEndTime } from './eventDay.ts'

export const storageZone = 'Asia/Seoul'
const clocks = new Map<TimeZoneId, Intl.DateTimeFormat>()
const dayMs = 86_400_000

export function zonedClock(ms: number, timeZone: TimeZoneId) {
  let clock = clocks.get(timeZone)
  if (!clock) {
    clock = new Intl.DateTimeFormat('en-GB', {
      timeZone, hourCycle: 'h23', year: 'numeric', month: '2-digit', day: '2-digit',
      hour: '2-digit', minute: '2-digit', second: '2-digit',
    })
    clocks.set(timeZone, clock)
  }
  const p = Object.fromEntries(clock.formatToParts(ms).map(({ type, value }) => [type, value]))
  return `${p.year}-${p.month}-${p.day}T${p.hour}:${p.minute}:${p.second}`
}

// 전환 전후의 오프셋을 각각 검증해 생략된 시각이나 두 번 나타나는 시각을 임의로 선택하지 않아요.
export function wallInstant(date: string, time: string, zone: TimeZoneId) {
  const local = `${date}T${time}:00`
  const reference = Date.parse(local + 'Z')
  if (!Number.isFinite(reference)) return null
  const offsets = new Set([reference - dayMs, reference + dayMs].map(ms => Date.parse(zonedClock(ms, zone) + 'Z') - ms))
  const matches = [...offsets].map(offset => reference - offset).filter(ms => zonedClock(ms, zone) === local)
  return matches.length === 1 ? matches[0] : null
}

const projection = new WeakMap<CalendarEvent, { source: CalendarEvent; zone: TimeZoneId }>()

export function storedEvent(event: CalendarEvent) {
  return projection.get(event)?.source ?? event
}

export function eventZone(event: CalendarEvent) {
  return projection.get(event)?.zone ?? storageZone
}

export function displayEventInZone(event: CalendarEvent, zone: TimeZoneId): CalendarEvent {
  if (eventZone(event) === zone) return event
  const source = storedEvent(event)
  if (zone === storageZone || source.isAllDay || source.isHoliday) return source
  const start = wallInstant(source.date, source.startTime, storageZone)
  if (start === null) return source
  const endTime = originalEndTime(source)
  const end = endTime === null ? start + 3_600_000 : wallInstant(eventEndDate(source), endTime, storageZone)
  if (end === null) return source
  const first = zonedClock(start, zone)
  const last = zonedClock(end, zone)
  const displayed = {
    ...source, date: first.slice(0, 10), startTime: first.slice(11, 16),
    endDate: endTime === null ? null : last.slice(0, 10), endTime: last.slice(11, 16),
    sourceEndTime: endTime === null ? null : last.slice(11, 16),
  }
  projection.set(displayed, { source, zone })
  return displayed
}

export function storageDateForWalk(date: string, zone: TimeZoneId) {
  if (zone === storageZone) return date
  const start = wallInstant(date, '15:30', storageZone)
  return start !== null && zonedClock(start, zone).slice(0, 10) < date
    ? new Date(Date.parse(date) + dayMs).toISOString().slice(0, 10) : date
}
