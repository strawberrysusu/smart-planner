import type { TimeZoneId } from '../../settingsPreferences.ts'
import { eventZone, storageZone, storedEvent, wallInstant, zonedClock } from './calendarTimeZone.ts'
import { countLetters } from '../../letters.ts'
import type { CalendarEvent } from '../types/calendar.ts'
import { eventEndDate, originalEndTime } from './eventDay.ts'
import { tr } from '../../i18n.ts'

const dayMs = 86_400_000
const hourMs = 3_600_000
function stamp(ms: number) {
  return new Date(ms).toISOString().replace(/[-:]/g, '').replace('.000Z', 'Z')
}

function validDate(value: string) {
  if (typeof value !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(value) || value < '1900-01-01' || value > '2999-12-31') return false
  const ms = Date.parse(value + 'T00:00:00Z')
  return Number.isFinite(ms) && new Date(ms).toISOString().startsWith(value)
}

function validTime(value: string) {
  return typeof value === 'string' && /^(?:[01]\d|2[0-3]):[0-5]\d$/.test(value)
}

function validText(value: string, max: number) {
  return typeof value === 'string' && value.length <= max * 2 && countLetters(value) <= max
    && !/[\p{Cc}\p{Cs}\p{Zl}\p{Zp}\p{Bidi_Control}]/u.test(value) && /[^\s\p{Cf}\p{M}]/u.test(value)
}

type CalendarDraft = { url: string; defaultEnd: string | null } | { error: string }

// 새 창을 열거나 데이터를 저장하지 않아요. null이면 Google 추가 자체를 제공하지 않아요.
export function googleCalendarDraft(input: CalendarEvent, includeAddress = false, zone: TimeZoneId = eventZone(input)): CalendarDraft | null {
  const event = storedEvent(input)
  if (typeof event?.id !== 'string' || !/^s-[1-9]\d*$/.test(event.id) || event.isHoliday
    || (event.privateToMe !== undefined && event.privateToMe !== false)) return null
  if (!validText(event.title, 50)) return { error: tr('일정 제목을 확인해 주세요.') }
  const address = includeAddress === true ? event.address : undefined
  if (address !== undefined && (typeof address !== 'string' || (address.trim() && !validText(address, 300)))) {
    return { error: tr('장소를 확인하거나 장소 포함을 해제해 주세요.') }
  }

  const invalid = { error: tr('일정의 날짜와 시각을 확인해 주세요.') }
  const { date, endDate, startTime, isAllDay } = event
  if (!validDate(date) || (isAllDay !== undefined && typeof isAllDay !== 'boolean')) return invalid
  if (endDate != null && (!validDate(endDate) || endDate < date || Date.parse(endDate) - Date.parse(date) >= 366 * dayMs)) return invalid

  let dates: string
  let defaultEnd: string | null = null
  if (isAllDay) {
    // 플래너는 마지막 날을 포함하지만 Google은 그 다음 날을 종료 경계로 써요.
    const exclusive = new Date(Date.parse(endDate ?? date) + dayMs).toISOString().slice(0, 10)
    dates = `${date}/${exclusive}`.replaceAll('-', '')
  } else {
    const endTime = originalEndTime(event)
    if (!validTime(startTime) || (endTime !== null && !validTime(endTime))) return invalid
    if (endTime === null && (event.sourceEndTime !== null || (endDate != null && endDate !== date))) return invalid
    const start = wallInstant(date, startTime, storageZone)
    if (start === null) return invalid
    // 명시적인 종료 미정만 1시간으로 채워요. 원본이나 복사할 텍스트는 바꾸지 않아요.
    const last = eventEndDate(event)
    if (!validDate(last)) return invalid
    const end = endTime === null ? start + hourMs : wallInstant(last, endTime, storageZone)
    if (end === null || end <= start) return invalid
    if (endTime === null) defaultEnd = zonedClock(end, zone).slice(0, 16).replace('T', ' ')
    dates = `${stamp(start)}/${stamp(end)}`
  }

  const url = new URL('https://calendar.google.com/calendar/r/eventedit')
  url.search = new URLSearchParams({ action: 'TEMPLATE', dates, stz: zone, etz: zone, text: event.title }).toString()
  if (address?.trim()) url.searchParams.set('location', address.trim())
  return { url: url.href, defaultEnd }
}
