import { todayKey } from './dates.ts'
import type { AppSection, ViewMode } from './ui/types/calendar.ts'

export const FEATURE_PAGES = ['kokedama', 'shop', 'showcase'] as const
export type FeaturePage = typeof FEATURE_PAGES[number]

export type PlannerRoute = {
  section: AppSection
  view: ViewMode
  date: string
  search: string | null
  // 'days' 보기에서 한 화면에 펼칠 연속 날짜 수. 다른 보기에는 남기지 않는다.
  dayCount?: number
  // 이끼풀·상점·진열장처럼 따로 주소를 쓰는 화면. 다른 화면에는 넣지 않는다
  page?: FeaturePage
}

export const DEFAULT_DAY_COUNT = 7
export const MIN_DAY_COUNT = 1
export const MAX_DAY_COUNT = 31

export function validDayCount(value: unknown): number | null {
  if (typeof value === 'number') {
    return Number.isInteger(value) && value >= MIN_DAY_COUNT && value <= MAX_DAY_COUNT ? value : null
  }
  if (typeof value !== 'string' || !/^\d{1,2}$/.test(value)) return null
  const count = Number(value)
  return count >= MIN_DAY_COUNT && count <= MAX_DAY_COUNT ? count : null
}

export const CALENDAR_PATH = '/calendar'
export const TASKS_PATH = '/task/'
export const FEATURE_PATHS: Record<FeaturePage, string> = {
  kokedama: '/kokedama',
  shop: '/shop',
  showcase: '/showcase',
}

export const VIEW_ORDER: readonly ViewMode[] = ['day', '2day', '3day', 'days', 'week', 'month', 'schedule']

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

function lastDayOfMonth(year: number, month: number) {
  return new Date(Date.UTC(year, month, 0)).getUTCDate()
}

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
  let dayCount: number | undefined
  for (const mode of VIEW_ORDER) {
    if (!params.has(mode)) continue
    view = mode
    const raw = params.get(mode) ?? ''
    const resolved = mode === 'month' || mode === 'schedule'
      ? dayFromMonth(raw, fallback.date)
      : validDay(raw)
    const selected = mode === 'month' ? validDay(params.get('selected')) : null
    if (resolved) date = selected && selected.slice(0, 7) === raw ? selected : resolved
    if (mode === 'days') dayCount = validDayCount(params.get('count')) ?? DEFAULT_DAY_COUNT
    break
  }

  const search = params.has('search') ? (params.get('search') ?? '') : null
  const route: PlannerRoute = dayCount === undefined ? { section, view, date, search } : { section, view, date, search, dayCount }
  return page ? { ...route, page } : route
}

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
      if (route.view === 'days') params.set('count', String(validDayCount(route.dayCount) ?? DEFAULT_DAY_COUNT))
    }
  }

  if (route.search !== null) params.set('search', route.search)

  const query = params.toString()
  return query === '' ? base : `${base}?${query}`
}
