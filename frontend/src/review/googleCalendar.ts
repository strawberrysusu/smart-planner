import type { IcsRow } from './ics.ts'
import { REMIND_CHOICES } from '../reminders.ts'

type Time = { date?: string; dateTime?: string }
type Reminder = { method?: string; minutes?: number }
export type GoogleEvent = {
  id?: string; iCalUID?: string; recurringEventId?: string; status?: string
  start?: Time; end?: Time; summary?: string
  description?: string; location?: string; hangoutLink?: string; colorId?: string
  conferenceData?: { entryPoints?: { entryPointType?: string; uri?: string }[] }
  reminders?: { useDefault?: boolean; overrides?: Reminder[] }
  defaultReminders?: Reminder[]
}

export type GoogleRow = IcsRow & {
  memo?: string; address?: string; meetingUrl?: string; eventColor?: string; remindMinutes?: number
}

// Google 일정 색상 ID 1~11을 펜타스크에서 지원하는 가까운 색으로 표시한다.
const colors = ['', 'blue', 'green', 'purple', 'orange', 'yellow', 'orange', 'teal', 'gray', 'blue', 'green', 'orange']
const day = 86400000
const iso = (ms: number) => new Date(ms).toISOString().slice(0, 10)
const zone = new Intl.DateTimeFormat('sv-SE', {
  timeZone: 'Asia/Seoul', year: 'numeric', month: '2-digit', day: '2-digit',
  hourCycle: 'h23', hour: '2-digit', minute: '2-digit',
})

export function validGoogleRange(month: string, endMonth = month) {
  const valid = /^(?:19|2\d)\d\d-(?:0[1-9]|1[012])$/
  if (!valid.test(month) || !valid.test(endMonth)) return false
  const index = (key: string) => Number(key.slice(0, 4)) * 12 + Number(key.slice(5))
  return month <= endMonth && index(endMonth) - index(month) < 12
}

export function googleRange(month: string, endMonth = month) {
  if (!validGoogleRange(month, endMonth)) throw Error()
  const next = new Date(endMonth + '-01T00:00:00Z')
  next.setUTCMonth(next.getUTCMonth() + 1)
  return { timeMin: month + '-01T00:00:00+09:00', timeMax: iso(next.getTime()) + 'T00:00:00+09:00' }
}

function meetingLink(value?: string) {
  if (!value || !/^https:\/\//i.test(value) || /[\s\p{Cc}\p{Cf}\\]|%(?![0-9a-f]{2})/iu.test(value)) return
  try {
    const url = new URL(value)
    if (url.username || url.password || url.href.length > 2048 || /[{}|^\x60]/.test(url.href) || !/^[a-z0-9.-]+$/i.test(url.hostname)) return
    if (url.hostname.split('.').some(part => !part || part.startsWith('-') || part.endsWith('-'))) return
    if (!url.pathname.includes('[') && !url.pathname.includes(']') && !url.hash.slice(1).includes('#')) return url.href
  } catch { /* 지원하지 않는 회의 링크만 제외한다. */ }
}

function plainDescription(value: string) {
  const parts = value.split(/(<\/?[a-z][^<>]*>)/gi)
  const text = parts.map((part, i) => {
    if (i % 2 === 0) return part
    return /^<(br|\/p|\/div|\/li)\b/i.test(part) ? '\n' : ''
  }).join('')
  // 태그 조각이 합쳐지거나 문자 참조가 풀려도 새 태그가 되지 않도록 한다.
  return text
    .replace(/&nbsp;/gi, ' ').replace(/&quot;/gi, '"').replace(/&apos;|&#39;/gi, "'")
    .replace(/&lt;/gi, '<').replace(/&gt;/gi, '>').replace(/&amp;/gi, '&')
    .replace(/<(?=[a-z/!?])/gi, '＜').trim()
}

function bounded(value: string, max: number) {
  return value.replace(/\r\n?/g, '\n').replace(/\p{Cc}/gu, c => c === '\n' || c === '\t' ? c : ' ')
    .trim().slice(0, max).replace(/\p{Cs}/gu, '').trimEnd()
}

function details(event: GoogleEvent, fullTitle: string): Partial<GoogleRow> {
  const fields: Partial<GoogleRow> = {}
  const memo = bounded([fullTitle, plainDescription(event.description ?? '')].filter(Boolean).join('\n\n'), 2000)
  const address = bounded(event.location ?? '', 300)
  const url = meetingLink(event.hangoutLink) ??
    meetingLink(event.conferenceData?.entryPoints?.find(p => p.entryPointType === 'video')?.uri)
  const color = colors[Number(event.colorId)]
  const reminders = event.reminders?.useDefault ? event.defaultReminders : event.reminders?.overrides
  const reminder = REMIND_CHOICES.find(c => c.minutes != null && c.minutes > 0 &&
    reminders?.some(item => item.method === 'popup' && item.minutes === c.minutes))
  if (memo) fields.memo = memo
  if (address) fields.address = address
  if (url) fields.meetingUrl = url
  if (color) fields.eventColor = color
  if (reminder?.minutes != null) fields.remindMinutes = reminder.minutes
  return fields
}

export function googleRow(event: GoogleEvent, fallback: string): GoogleRow | null {
  const { start, end } = event
  const uid = event.recurringEventId ? 'google-instance-' + event.id : event.iCalUID || 'google-' + event.id
  if (!event.id || event.status === 'cancelled' || !start || !end || /[\s\p{Cc}\p{Cs}]/u.test(uid)
    || new TextEncoder().encode(uid).length > 255) return null
  const summary = (event.summary ?? '').normalize('NFC').replace(/[\p{Cc}\p{Cf}\p{Cs}]/gu, c => c === '\u200d' ? c : ' ').trim()
  const letters = [...summary]
  const clipped = letters.length > 50
  const short = clipped ? letters.slice(0, 49).join('').trimEnd() + '…' : summary
  const title = /[^\p{Z}\p{C}\p{Mn}\p{Me}\u3164\u115f\u1160\uffa0\u2800]/u.test(short) ? short : fallback
  if (!title) return null
  const row = { uid, title, ...details(event, clipped ? summary : '') }
  if (start.date && end.date) {
    const a = Date.parse(start.date), b = Date.parse(end.date)
    if (!(b > a) || iso(a) !== start.date || iso(b) !== end.date || b - a > 366 * day
      || start.date < '1900-01-01' || end.date > '3000-01-01') return null
    return { ...row, date: start.date, endDate: iso(b - day), allDay: true, startTime: '00:00', endTime: '23:59' }
  }
  if (!start.dateTime || !end.dateTime || ![start.dateTime, end.dateTime].every(t => /(?:Z|[+-]\d\d:\d\d)$/.test(t))) return null
  const a = Date.parse(start.dateTime), b = Date.parse(end.dateTime)
  if (!(b > a) || a % 60000 || b % 60000) return null
  const [date, startTime] = zone.format(a).split(' ')
  const [endDate, endTime] = zone.format(b).split(' ')
  if (date < '1900-01-01' || endDate > '2999-12-31' || Date.parse(endDate) - Date.parse(date) >= 366 * day
    || (date === endDate && startTime >= endTime)) return null
  return { ...row, date, endDate, startTime, endTime, allDay: false }
}

export class GoogleCalendarAccessError extends Error {}

export async function readGoogleMonth(month: string, access: string, signal: AbortSignal, endMonth = month) {
  const events: GoogleEvent[] = []
  const params = new URLSearchParams({ ...googleRange(month, endMonth), singleEvents: 'true', orderBy: 'startTime',
    showDeleted: 'false', maxResults: '500', timeZone: 'Asia/Seoul',
    fields: 'nextPageToken,defaultReminders(method,minutes),items(id,iCalUID,recurringEventId,status,summary,start,end,description,location,colorId,' +
      'hangoutLink,conferenceData(entryPoints(entryPointType,uri)),reminders(useDefault,overrides(method,minutes)))' })
  for (let page = 0; page < 10; page++) {
    const response = await fetch('https://www.googleapis.com/calendar/v3/calendars/primary/events?' + params, {
      headers: { Authorization: 'Bearer ' + access }, credentials: 'omit', redirect: 'error', cache: 'no-store', signal,
    })
    if (response.status === 401 || response.status === 403) throw new GoogleCalendarAccessError()
    if (response.status === 401 || response.status === 403) throw new GoogleCalendarAccessError()
    if (!response.ok) throw Error()
    const data = await response.json() as { items?: GoogleEvent[]; nextPageToken?: string; defaultReminders?: Reminder[] }
    for (const event of data.items ?? []) {
      if (event.reminders?.useDefault) event.defaultReminders = data.defaultReminders
      events.push(event)
    }
    if (events.length > 500) break
    if (!data.nextPageToken) return events
    params.set('pageToken', data.nextPageToken)
  }
  throw new RangeError()
}
