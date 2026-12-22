import { todayKey } from './dates.ts'
import { CALENDAR_PATH, defaultPlannerRoute, FEATURE_PATHS, parseFeaturePage, parsePlannerRoute, TASKS_PATH, type PlannerRoute } from './plannerRoute.ts'

export type PlannerAction = 'new-event' | 'team'

type LocationWindow = {
  location: { pathname: string; href: string }
  history: { state: unknown; replaceState(data: unknown, unused: string, url?: string): void }
}

let pendingAction: PlannerAction | null = null

function locationWindow(): LocationWindow | undefined {
  return (globalThis as { window?: LocationWindow }).window
}

export function normalizePlannerEntry() {
  const win = locationWindow()
  if (!win) return
  const { pathname } = win.location
  const url = new URL(win.location.href)
  let changed = false
  if (url.searchParams.get('action') === 'new-event') {
    pendingAction = 'new-event'
    url.searchParams.delete('action')
    changed = true
  }
  let next = ''
  const page = parseFeaturePage(pathname)
  if (page) next = FEATURE_PATHS[page]
  else if (pathname === '/' || pathname === '/calendar/') next = CALENDAR_PATH
  else if (pathname === '/task' || pathname === '/tasks' || pathname === '/tasks/') next = TASKS_PATH
  if (next !== '' && next !== pathname) {
    changed = true
  } else {
    next = pathname
  }
  if (changed) {
    win.history.replaceState(win.history.state, '', next + url.search + url.hash)
  }
}

export function queuePlannerAction(action: PlannerAction) {
  pendingAction = action
}

export function takePlannerAction(): PlannerAction | null {
  const action = pendingAction
  pendingAction = null
  return action
}

export function readPlannerRoute(today = todayKey()): PlannerRoute {
  const win = locationWindow()
  if (!win) return defaultPlannerRoute(today)
  return parsePlannerRoute(win.location.pathname + new URL(win.location.href).search, today)
}
