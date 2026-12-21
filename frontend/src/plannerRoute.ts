// 이 파일 한눈에 보기: plannerRoute.ts
// 주소창의 /calendar, /task/ 와 ?month=, ?week=, ?day=, ?agenda=, ?search= 를 읽고 만들어요.
// 화면(PlannerApp)은 이 값을 기준으로 달력/할 일, 보기 방식, 선택한 날짜, 검색 창을 맞춰요.
// 사이드 메뉴의 팀·설정·목표 화면은 주소에 넣지 않아요. 위쪽 주 메뉴만 주소에 반영해요.
// 순수 함수라서 Node 테스트(tests/plannerRoute.test.ts)에서 바로 확인할 수 있어요.
//
// [주소 모양]
// 기본:        /calendar
// 월간 이동:   /calendar?month=2027-01&selected=2027-01-01
// 주간:        /calendar?week=2026-12-14
// 일간:        /calendar?day=2026-12-14
// 목록:        /calendar?agenda=2026-12
// 할 일:       /task/
// 검색:        /calendar?search=면접  (값이 비어 있어도 검색 창이 열린 상태예요)

import { todayKey } from './dates.ts'
import type { AppSection, ViewMode } from './ui/types/calendar.ts'

export const FEATURE_PAGES = ['kokedama', 'shop', 'showcase'] as const
export type FeaturePage = typeof FEATURE_PAGES[number]

export type PlannerRoute = {
  section: AppSection
  view: ViewMode
  // '2026-12-14' 모양의 선택 날짜예요. 월간 주소에는 달만 적혀 있어도 이 날짜로 채워요.
  date: string
  // null = 검색 닫힘, '' = 검색어 없이 열림, 그 밖 = 입력한 검색어
  search: string | null
  // 이끼풀·상점·진열장처럼 따로 주소를 쓰는 화면. 다른 화면에는 넣지 않는다
  page?: FeaturePage
}

export const CALENDAR_PATH = '/calendar'
export const TASKS_PATH = '/task/'
export const FEATURE_PATHS: Record<FeaturePage, string> = {
  kokedama: '/kokedama',
  shop: '/shop',
  showcase: '/showcase',
}

export const VIEW_ORDER: readonly ViewMode[] = ['day', '2day', '3day', 'week', 'month', 'schedule']

export function parseFeaturePage(pathname: string): FeaturePage | null {
  const path = pathname.replace(/\/+$/, '').toLowerCase() || '/'
  if (path === '/moss-ball' || path === '/mossball' || path === '/moss_ball') return 'kokedama'
  return FEATURE_PAGES.find((page) => FEATURE_PATHS[page] === path) ?? null
}

const DAY_TEXT = /^(\d{4})-(\d{2})-(\d{2})$/
const MONTH_TEXT = /^(\d{4})-(\d{2})$/

function pad(n: number) {
  return String(n).padStart(2, '0')
}

// 그 달의 마지막 날. Date.UTC 의 다음 달 0일을 쓰면 윤년·2월까지 자동으로 맞아요.
function lastDayOfMonth(year: number, month: number) {
  return new Date(Date.UTC(year, month, 0)).getUTCDate()
}

// '2026-12-14'가 실제로 있는 날인지 확인해요. 없으면 null.
export function validDay(value: string | null): string | null {
  const matched = value === null ? null : DAY_TEXT.exec(value)
  if (!matched) return null
  const year = Number(matched[1])
  const month = Number(matched[2])
  const day = Number(matched[3])
  if (year < 1900 || year > 2999 || month < 1 || month > 12) return null
  if (day < 1 || day > lastDayOfMonth(year, month)) return null
  return value
}

// '2026-12'이나 '2026-12-14'를 날짜로 바꿔요. 달만 있으면 오늘의 일(日)을 같은 달 안에서 맞춰요.
// 예를 들어 오늘이 31일이고 2월 주소를 열면 2월 28일(윤년 29일)이 돼요.
function dayFromMonth(value: string, today: string): string | null {
  const full = validDay(value)
  if (full) return full
  const matched = MONTH_TEXT.exec(value)
  if (!matched) return null
  const year = Number(matched[1])
  const month = Number(matched[2])
  if (year < 1900 || year > 2999 || month < 1 || month > 12) return null
  const day = Math.min(Number(today.slice(8, 10)), lastDayOfMonth(year, month))
  return `${value}-${pad(day)}`
}

export function defaultPlannerRoute(today = todayKey()): PlannerRoute {
  return { section: 'calendar', view: 'month', date: today, search: null }
}

// 현재 주소(또는 테스트에서 넘긴 주소)를 화면 상태로 바꿔요.
// /task 와 /tasks 도 /task/ 처럼 받아 주고, 모르는 경로는 기본 달력으로 봐요.
export function parsePlannerRoute(input: string, today = todayKey()): PlannerRoute {
  const fallback = defaultPlannerRoute(today)
  let url: URL
  try {
    url = new URL(input, 'http://smart-planner.local')
  } catch {
    return fallback
  }

  const path = url.pathname.replace(/\/+$/, '') || '/'
  const section: AppSection = path === '/task' || path === '/tasks' ? 'tasks' : 'calendar'
  const page = parseFeaturePage(path)
  const params = url.searchParams

  const legacyAgenda = params.get('agenda')
  if (legacyAgenda !== null && !params.has('schedule')) params.set('schedule', legacyAgenda)

  let view = fallback.view
  let date = fallback.date
  for (const mode of VIEW_ORDER) {
    if (!params.has(mode)) continue
    view = mode
    const raw = params.get(mode) ?? ''
    const resolved = mode === 'month' || mode === 'schedule'
      ? dayFromMonth(raw, fallback.date)
      : validDay(raw)
    const selected = mode === 'month' ? validDay(params.get('selected')) : null
    if (resolved) date = selected && selected.slice(0, 7) === raw ? selected : resolved
    break
  }

  const search = params.has('search') ? (params.get('search') ?? '') : null
  return page ? { section, view, date, search, page } : { section, view, date, search }
}

// 화면 상태를 주소로 바꿔요. 기본 달력(오늘 월간, 검색 닫힘)은 /calendar 만 써서 가장 짧게 둬요.
// 할 일 화면은 /task/ 만 써요. 사이드 메뉴에서 고른 목록·팀 같은 값은 주소에 넣지 않아요.
export function plannerUrl(route: PlannerRoute, today = todayKey()): string {
  if (route.page) return FEATURE_PATHS[route.page]
  const base = route.section === 'tasks' ? TASKS_PATH : CALENDAR_PATH
  const params = new URLSearchParams()

  if (route.section === 'calendar') {
    const defaultMonth = route.view === 'month' && route.date === today
    if (!defaultMonth) {
      const value = route.view === 'month'
        ? route.date.slice(0, 7)
        : route.date
      params.set(route.view, value)
      if (route.view === 'month') params.set('selected', route.date)
    }
  }

  if (route.search !== null) params.set('search', route.search)

  const query = params.toString()
  return query === '' ? base : `${base}?${query}`
}
