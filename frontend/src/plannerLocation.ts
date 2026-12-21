// 이 파일 한눈에 보기: plannerLocation.ts
// 브라우저 주소창을 읽고 첫 주소를 /calendar 로 맞추는, window 를 쓰는 부분만 모았어요.
// 주소를 해석하는 순수 규칙은 plannerRoute.ts 에 있어요. 그래야 Node 테스트에서 window 없이 확인할 수 있어요.

import { todayKey } from './dates.ts'
import { CALENDAR_PATH, defaultPlannerRoute, FEATURE_PATHS, parseFeaturePage, parsePlannerRoute, TASKS_PATH, type PlannerRoute } from './plannerRoute.ts'

export type PlannerAction = 'new-event'

type LocationWindow = {
  location: { pathname: string; href: string }
  history: { state: unknown; replaceState(data: unknown, unused: string, url?: string): void }
}

let pendingAction: PlannerAction | null = null

function locationWindow(): LocationWindow | undefined {
  return (globalThis as { window?: LocationWindow }).window
}

// 첫 화면 주소를 /calendar 로 맞춰요. '/'·'/calendar/'·'/task' 로 들어와도 한 모양으로 통일해요.
// 주소를 새 기록으로 쌓지 않고 바꿔치기(replaceState)해서 뒤로 가기에 빈 기록이 남지 않게 해요.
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
