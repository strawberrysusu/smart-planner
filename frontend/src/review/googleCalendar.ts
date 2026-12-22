import type { IcsRow } from './ics.ts'

type Time = { date?: string; dateTime?: string }
export type GoogleEvent = {
  id?: string; iCalUID?: string; recurringEventId?: string; status?: string
  start?: Time; end?: Time; summary?: string
}

const day = 86400000
const iso = (ms: number) => new Date(ms).toISOString().slice(0, 10)
const zone = new Intl.DateTimeFormat('sv-SE', {
  timeZone: 'Asia/Seoul', year: 'numeric', month: '2-digit', day: '2-digit',
  hourCycle: 'h23', hour: '2-digit', minute: '2-digit',
})

export function googleRange(month: string) {
  if (!/^\d{4}-(0[1-9]|1[012])$/.test(month)) throw Error()
  const next = new Date(month + '-01T00:00:00Z')
  next.setUTCMonth(next.getUTCMonth() + 1)
  return { timeMin: month + '-01T00:00:00+09:00', timeMax: iso(next.getTime()) + 'T00:00:00+09:00' }
}

export function googleRow(event: GoogleEvent, fallback: string): IcsRow | null {
  const { start, end } = event
  const uid = event.recurringEventId ? 'google-instance-' + event.id : event.iCalUID || 'google-' + event.id
  if (!event.id || event.status === 'cancelled' || !start || !end || /\s/.test(uid)
    || new TextEncoder().encode(uid).length > 255) return null
  const title = event.summary?.replace(/[\p{Cc}\p{Cf}]/gu, ' ').trim() || fallback
  if ([...title].length > 50) return null
  if (start.date && end.date) {
    const a = Date.parse(start.date), b = Date.parse(end.date)
    if (!(b > a) || iso(a) !== start.date || iso(b) !== end.date) return null
    return { uid, title, date: start.date, endDate: iso(b - day), allDay: true, startTime: '00:00', endTime: '23:59' }
  }
  if (!start.dateTime || !end.dateTime || ![start.dateTime, end.dateTime].every(t => /(?:Z|[+-]\d\d:\d\d)$/.test(t))) return null
  const a = Date.parse(start.dateTime), b = Date.parse(end.dateTime)
  if (!(b > a) || a % 60000 || b % 60000) return null
  const [date, startTime] = zone.format(a).split(' ')
  const [endDate, endTime] = zone.format(b).split(' ')
  return { uid, title, date, endDate, startTime, endTime, allDay: false }
}

export class GoogleCalendarAccessError extends Error {}

export async function readGoogleMonth(month: string, access: string, signal: AbortSignal) {
  const events: GoogleEvent[] = []
  const params = new URLSearchParams({ ...googleRange(month), singleEvents: 'true', orderBy: 'startTime',
    showDeleted: 'false', maxResults: '500', timeZone: 'Asia/Seoul',
    fields: 'nextPageToken,items(id,iCalUID,recurringEventId,status,summary,start,end)' })
  for (let page = 0; page < 10; page++) {
    const response = await fetch('https://www.googleapis.com/calendar/v3/calendars/primary/events?' + params, {
      headers: { Authorization: 'Bearer ' + access }, credentials: 'omit', redirect: 'error', cache: 'no-store', signal,
    })
    if (response.status === 401 || response.status === 403) throw new GoogleCalendarAccessError()
    if (!response.ok) throw Error()
    const data = await response.json() as { items?: GoogleEvent[]; nextPageToken?: string }
    events.push(...(data.items ?? []))
    if (events.length > 500) break
    if (!data.nextPageToken) return events
    params.set('pageToken', data.nextPageToken)
  }
  throw new RangeError()
}
