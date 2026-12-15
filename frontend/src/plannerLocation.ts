import { todayKey } from './dates.ts'
import { CALENDAR_PATH, defaultPlannerRoute, parsePlannerRoute, TASKS_PATH, type PlannerRoute } from './plannerRoute.ts'

export function readPlannerRoute(today = todayKey()): PlannerRoute {
  if (typeof window === 'undefined') return defaultPlannerRoute(today)
  return parsePlannerRoute(window.location.pathname + window.location.search, today)
}

export function normalizePlannerEntry() {
  if (typeof window === 'undefined') return
  const { pathname, search, hash } = window.location
  let next = ''
  if (pathname === '/' || pathname === '/calendar/') next = CALENDAR_PATH
  else if (pathname === '/task' || pathname === '/tasks' || pathname === '/tasks/') next = TASKS_PATH
  if (next !== '' && next !== pathname) {
    window.history.replaceState(window.history.state, '', next + search + hash)
  }
}
