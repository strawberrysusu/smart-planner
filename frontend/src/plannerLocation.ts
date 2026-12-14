// 이 파일 한눈에 보기: plannerLocation.ts
// 브라우저 주소창을 읽고 첫 주소를 /calendar 로 맞추는, window 를 쓰는 부분만 모았어요.
// 주소를 해석하는 순수 규칙은 plannerRoute.ts 에 있어요. 그래야 Node 테스트에서 window 없이 확인할 수 있어요.

import { todayKey } from './dates.ts'
import { CALENDAR_PATH, defaultPlannerRoute, parsePlannerRoute, TASKS_PATH, type PlannerRoute } from './plannerRoute.ts'

// 지금 브라우저 주소를 화면 상태로 읽어요. window 가 없는 곳(테스트 준비 단계)에서는 기본값을 써요.
export function readPlannerRoute(today = todayKey()): PlannerRoute {
  if (typeof window === 'undefined') return defaultPlannerRoute(today)
  return parsePlannerRoute(window.location.pathname + window.location.search, today)
}

// 첫 화면 주소를 /calendar 로 맞춰요. '/'·'/calendar/'·'/task' 로 들어와도 한 모양으로 통일해요.
// 주소를 새 기록으로 쌓지 않고 바꿔치기(replaceState)해서 뒤로 가기에 빈 기록이 남지 않게 해요.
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
