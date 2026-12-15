import { eventZone, storageZone } from './calendarTimeZone.ts'
import type { CalendarEvent } from '../types/calendar.ts'
import { eventEndDate, originalEndTime } from './eventDay.ts'
import { tr } from '../../i18n.ts'

export function eventText(event: CalendarEvent, includeAddress = false): string {
  const last = eventEndDate(event)
  const end = originalEndTime(event)
  const sameDay = last === event.date
  let when: string
  if (event.isAllDay) {
    when = tr('{0} · 종일', sameDay ? event.date : `${event.date} ~ ${last}`)
  } else {
    const start = `${event.date} ${event.startTime}`
    when = end ? `${start} ~ ${sameDay ? '' : last + ' '}${end}` : tr('{0} (종료 미정)', start)
  }
  if (eventZone(event) !== storageZone) when += ` (${eventZone(event)})`
  const place = includeAddress && event.address?.trim()
  return `${event.title}\n${when}` + (place ? tr('\n장소: {0}', place) : '')
}

export async function copyEventText(text: string): Promise<boolean> {
  try {
    if (typeof navigator === 'undefined' || !('clipboard' in navigator)) return false
    const clipboard = navigator.clipboard
    if (!clipboard || typeof clipboard !== 'object' || !('writeText' in clipboard) || typeof clipboard.writeText !== 'function') return false
    await clipboard.writeText(text)
    return true
  } catch {
    return false
  }
}
