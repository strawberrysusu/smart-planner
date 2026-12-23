import { useSyncExternalStore } from 'react'
import { api } from './api.ts'
import { trPreset } from './i18n.ts'
import { koreanHolidayOn } from './krHolidayData.ts'
import { getSettingsPreferences } from './settingsPreferences.ts'

export type HolidayCalendarResponse = {
  ip: string
  country: string
  countryName: string
  detected: boolean
  fromYear: number
  toYear: number
  holidays: Record<string, string>
}

export type CalendarDay = { isWeekend: boolean; isSaturday: boolean; holiday: string | null; isRed: boolean }

let names: Record<string, string> = {}
let loadedFromYear = Number.POSITIVE_INFINITY
let loadedToYear = Number.NEGATIVE_INFINITY
let calendar: HolidayCalendarResponse | null = null
let loadedCountry: string | null = null
let loading: Promise<boolean> | null = null
let revision = 0
const listeners = new Set<() => void>()

function emit() {
  revision++
  listeners.forEach(listener => listener())
}

function subscribe(listener: () => void) {
  listeners.add(listener)
  return () => {
    listeners.delete(listener)
  }
}

function currentRevision() {
  return revision
}

export function useHolidayRevision() {
  return useSyncExternalStore(subscribe, currentRevision, currentRevision)
}

// 나라를 바꾼 뒤 조회가 실패하면 예전 나라의 자료로 치지 않고 다음에 다시 받는다.
function currentCountry() {
  return loadedCountry === getSettingsPreferences().publicHolidays
}

function covered(year: number) {
  return currentCountry() && year >= loadedFromYear && year <= loadedToYear
}

function isHolidayCalendar(value: HolidayCalendarResponse | null): value is HolidayCalendarResponse {
  if (!value || typeof value !== 'object') return false
  if (typeof value.country !== 'string' || typeof value.countryName !== 'string') return false
  if (typeof value.fromYear !== 'number' || typeof value.toYear !== 'number') return false
  if (typeof value.holidays !== 'object' || value.holidays === null || Array.isArray(value.holidays)) return false
  return Object.values(value.holidays).every(name => typeof name === 'string')
}

async function load(year: number): Promise<boolean> {
  const fromYear = year - 1
  const toYear = year + 1
  const country = getSettingsPreferences().publicHolidays
  const result = await api<HolidayCalendarResponse>(
    'GET',
    `/api/holidays?country=${country}&fromYear=${fromYear}&toYear=${toYear}`,
    undefined,
    { background: true },
  )
  // 기다리는 동안 나라를 바꿨으면 예전 나라의 응답은 쓰지 않는다.
  if (country !== getSettingsPreferences().publicHolidays) return false
  if (!result.ok || !isHolidayCalendar(result.data)) {
    return false
  }

  const data = result.data
  if (calendar !== null && (calendar.country !== data.country || loadedCountry !== country)) {
    names = {}
    loadedFromYear = Number.POSITIVE_INFINITY
    loadedToYear = Number.NEGATIVE_INFINITY
  }
  names = { ...names, ...data.holidays }
  loadedFromYear = Math.min(loadedFromYear, data.fromYear)
  loadedToYear = Math.max(loadedToYear, data.toYear)
  calendar = data
  loadedCountry = country
  emit()
  return true
}

export async function ensureHolidayYear(year: number, force = false) {
  if (!force && covered(year)) return

  if (loading !== null) {
    await loading
    if (!force && covered(year)) return
  }
  if (!force && covered(year)) return

  const task = load(year)
  loading = task
  try {
    await task
  } finally {
    if (loading === task) loading = null
  }
}

export function getCalendarDay(iso: string, showHolidays = true): CalendarDay {
  if (iso.length === 10 && /^\d{4}-\d{2}-\d{2}$/.test(iso)) {
    const date = new Date(`${iso}T00:00:00Z`)
    if (Number.isFinite(date.getTime()) && date.toISOString().slice(0, 10) === iso) {
      const weekday = date.getUTCDay()
      const isWeekend = weekday === 0 || weekday === 6
      const isSaturday = weekday === 6
      const holiday = showHolidays ? holidayOn(iso) : null
      return { isWeekend, isSaturday, holiday, isRed: isWeekend || holiday !== null }
    }
  }
  return { isWeekend: false, isSaturday: false, holiday: null, isRed: false }
}

export type CalendarDateTone = { isRed: boolean; isBlue: boolean }

export function calendarDateTone(day: CalendarDay, saturdayBlue: boolean): CalendarDateTone {
  const isBlue = saturdayBlue && day.isSaturday && day.holiday === null
  return { isRed: day.isRed && !isBlue, isBlue }
}

export function dateToneClass(day: CalendarDay, saturdayBlue: boolean, filled = false): string {
  const { isRed, isBlue } = calendarDateTone(day, saturdayBlue)
  if (isRed) return filled ? 'kr-red-date kr-red-date-filled' : 'kr-red-date'
  if (isBlue) return filled ? 'kr-blue-date kr-blue-date-filled' : 'kr-blue-date'
  return ''
}

function holidayOn(iso: string): string | null {
  const ready = calendar !== null && currentCountry()
  const name = ready ? names[iso] : undefined
  if (name) return trPreset(name)
  const korean = !ready && getSettingsPreferences().publicHolidays === 'KR' ? koreanHolidayOn(iso) : null
  return korean === null ? null : trPreset(korean)
}

export function getHolidayInfo() {
  return calendar === null
    ? null
    : { ip: calendar.ip, country: calendar.country, countryName: calendar.countryName, detected: calendar.detected }
}

export function resetHolidayStoreForTest() {
  names = {}
  loadedFromYear = Number.POSITIVE_INFINITY
  loadedToYear = Number.NEGATIVE_INFINITY
  calendar = null
  loading = null
  emit()
}
