// 이 파일 한눈에 보기: holidayStore.ts
// 서버(GET /api/holidays)가 알려 준 "내 접속 IP 의 나라" 공휴일을 화면 전체가 같이 쓰도록 보관해요.
// 예를 들어 미국에서 접속하면 2026-07-03 이 Independence Day 로 빨갛게 보여요.
// 달력 부품들은 getCalendarDay(date)만 부르면 되고, 서버 답이 늦게 와도 화면이 멈추지 않아요.
//
// [앞뒤로 이어지는 파일]
// PlannerApp.tsx → ensureHolidayYear (이 파일) → api.ts → HolidayController.java
// MonthView, WeekTimeGrid, AgendaView, MobileDayView, SidebarContent, MonthGrid → getCalendarDay (이 파일)
//
// [서버가 잠시 안 될 때]
// 서버 답을 한 번도 못 받았으면 예전에 화면에 들어 있던 한국 공휴일 표(krHolidayData.ts)를 써요.
// 답을 받은 뒤에는 서버가 준 나라의 표만 써요. (일본·미국 사용자에게 한국 공휴일을 섞지 않기 위해)

import { useSyncExternalStore } from 'react'
import { api } from './api.ts'
import { trPreset } from './i18n.ts'
import { koreanHolidayOn } from './krHolidayData.ts'

// 서버가 돌려주는 답의 모양이에요. HolidayResponses.java 의 HolidayCalendar 와 이름이 같아야 해요.
export type HolidayCalendarResponse = {
  ip: string
  country: string
  countryName: string
  detected: boolean
  fromYear: number
  toYear: number
  holidays: Record<string, string>
}

// 달력 한 칸의 계산 결과예요. isWeekend = 토·일요일, isSaturday = 토요일,
// holiday = 공휴일 이름(없으면 null), isRed = 빨간 글씨로 그릴지 (주말이거나 공휴일이면 참)예요.
export type CalendarDay = { isWeekend: boolean; isSaturday: boolean; holiday: string | null; isRed: boolean }

// 서버에서 받은 날짜별 이름 표예요. 예: { '2026-01-01': '신정' }
let names: Record<string, string> = {}
// 지금까지 받아 둔 기간이에요. 이 범위 안의 해는 서버에 다시 묻지 않아요.
let loadedFromYear = Number.POSITIVE_INFINITY
let loadedToYear = Number.NEGATIVE_INFINITY
// 마지막으로 받은 서버 답이에요. 나라가 바뀌었는지, 서버 답을 한 번이라도 받았는지 확인할 때 써요.
let calendar: HolidayCalendarResponse | null = null
// 같은 순간에 여러 요청이 겹치지 않게 지금 진행 중인 약속을 담아 둬요.
let loading: Promise<boolean> | null = null
// 화면이 다시 그려져야 하는지 알려 주는 번호예요.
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

// 이 번호가 바뀌면 useSyncExternalStore 가 화면을 다시 그려요.
function currentRevision() {
  return revision
}

// 달력 부품이 구독하는 작은 고리예요. PlannerApp 에서 한 번만 불러요.
export function useHolidayRevision() {
  return useSyncExternalStore(subscribe, currentRevision, currentRevision)
}

function covered(year: number) {
  return year >= loadedFromYear && year <= loadedToYear
}

// 서버 답이 우리가 기대한 모양인지 확인해요. 엉뚱한 답(HTML 화면 등)이면 쓰지 않아요.
function isHolidayCalendar(value: HolidayCalendarResponse | null): value is HolidayCalendarResponse {
  if (!value || typeof value !== 'object') return false
  if (typeof value.country !== 'string' || typeof value.countryName !== 'string') return false
  if (typeof value.fromYear !== 'number' || typeof value.toYear !== 'number') return false
  if (typeof value.holidays !== 'object' || value.holidays === null || Array.isArray(value.holidays)) return false
  return Object.values(value.holidays).every(name => typeof name === 'string')
}

// year 해의 앞뒤 1년까지 서버에 요청해요. 달력이 12월/1월 경계를 넘어도 빨간 날이 빠지지 않아요.
async function load(year: number): Promise<boolean> {
  const fromYear = year - 1
  const toYear = year + 1
  const result = await api<HolidayCalendarResponse>(
    'GET',
    `/api/holidays?fromYear=${fromYear}&toYear=${toYear}`,
    undefined,
    { background: true },
  )
  if (!result.ok || !isHolidayCalendar(result.data)) {
    return false
  }

  const data = result.data
  // IP 가 바뀌어 나라가 달라졌다면 예전 나라의 날짜를 지우고 새로 시작해요.
  if (calendar !== null && calendar.country !== data.country) {
    names = {}
    loadedFromYear = Number.POSITIVE_INFINITY
    loadedToYear = Number.NEGATIVE_INFINITY
  }
  // 이미 받은 해와 새로 받은 해를 합쳐요. 다른 해로 넘겼다가 돌아와도 다시 기다리지 않아요.
  names = { ...names, ...data.holidays }
  loadedFromYear = Math.min(loadedFromYear, data.fromYear)
  loadedToYear = Math.max(loadedToYear, data.toYear)
  calendar = data
  emit()
  return true
}

// year 해의 공휴일이 필요할 때 불러요. 이미 받아 둔 범위면 서버에 묻지 않아요.
// force = true 는 로그인 직후처럼 IP 가 바뀌었을 수 있을 때 새로 확인하라는 뜻이에요.
export async function ensureHolidayYear(year: number, force = false) {
  if (!force && covered(year)) return

  // 다른 화면이 이미 요청 중이면 그 답을 기다려요. (같은 요청을 두 번 보내지 않아요.)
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

// 날짜 하나를 주말·공휴일로 계산해요. 입력은 "2026-12-12"처럼 날짜만 써요.
// UTC 자정을 기준으로 요일을 구해서 기기 시간대나 서머타임이 달라도 같은 칸이 나와요.
export function getCalendarDay(iso: string, showHolidays = true): CalendarDay {
  if (iso.length === 10 && /^\d{4}-\d{2}-\d{2}$/.test(iso)) {
    const date = new Date(`${iso}T00:00:00Z`)
    // 2월 30일처럼 다른 날짜로 자동 보정된 값은 쓰지 않아요.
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

// "토요일 파란색" 설정이 켜져 있으면 공휴일이 아닌 토요일은 빨간색 대신 파란색으로 보여 줘요.
// 공휴일이 토요일과 겹치면 공휴일 이름과 날짜는 그대로 빨간색을 써요.
export type CalendarDateTone = { isRed: boolean; isBlue: boolean }

export function calendarDateTone(day: CalendarDay, saturdayBlue: boolean): CalendarDateTone {
  const isBlue = saturdayBlue && day.isSaturday && day.holiday === null
  return { isRed: day.isRed && !isBlue, isBlue }
}

// 날짜 글씨에 붙일 CSS 클래스를 골라요. filled 는 오늘처럼 진한 배경 위에 올라간 글씨예요.
export function dateToneClass(day: CalendarDay, saturdayBlue: boolean, filled = false): string {
  const { isRed, isBlue } = calendarDateTone(day, saturdayBlue)
  if (isRed) return filled ? 'kr-red-date kr-red-date-filled' : 'kr-red-date'
  if (isBlue) return filled ? 'kr-blue-date kr-blue-date-filled' : 'kr-blue-date'
  return ''
}

function holidayOn(iso: string): string | null {
  const name = names[iso]
  if (name) return trPreset(name)
  // 서버 답을 아직 한 번도 못 받았을 때만 예전 한국 표를 써요.
  // 서버가 답한 뒤에는 그 나라 표에 없는 날을 한국 공휴일로 채우지 않아요.
  const korean = calendar === null ? koreanHolidayOn(iso) : null
  return korean === null ? null : trPreset(korean)
}

// 화면에서 "지금 어느 나라 표를 쓰고 있는지" 확인하고 싶을 때 써요. (지금 화면은 쓰지 않아요.)
export function getHolidayInfo() {
  return calendar === null
    ? null
    : { ip: calendar.ip, country: calendar.country, countryName: calendar.countryName, detected: calendar.detected }
}

// 자동 테스트가 다음 검사를 위해 저장한 값을 비울 때 써요.
export function resetHolidayStoreForTest() {
  names = {}
  loadedFromYear = Number.POSITIVE_INFINITY
  loadedToYear = Number.NEGATIVE_INFINITY
  calendar = null
  loading = null
  emit()
}
