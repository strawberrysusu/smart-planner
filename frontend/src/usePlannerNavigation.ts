import { useEffectEvent, useLayoutEffect, useRef, useState } from 'react'
import { canLeavePage } from './leaveGuard'
import { readPlannerRoute } from './plannerLocation'
import { plannerUrl, validDay, type PlannerRoute } from './plannerRoute'

const panels = [
  'settings', 'settings-account', 'settings-interview', 'account', 'profile',
  'goals', 'interview', 'team', 'recommend', 'tools', 'drawer', 'inspector', 'event', 'task',
] as const
type Panel = typeof panels[number]
type Scope = 'personal' | 'team'
type Screen = {
  index: number
  route: PlannerRoute
  scope: Scope
  panel: Panel | null
  searchEntry: boolean
}

// 공유 주소에는 기존 달력·할 일·검색 규칙을 그대로 사용해요. 같은 주소로도 열 수 있는
// 메뉴와 목록에서 선택한 날짜만 방문 기록에 보충해요. 입력 내용이나 인증 정보는 넣지 않아요.
function readScreen(owner: number, initial = false): Screen {
  const route = readPlannerRoute()
  const saved = window.history.state?.planner
  if (saved?.owner !== owner || !Number.isSafeInteger(saved.index) || saved.index < 0) {
    return { index: 0, route, scope: 'personal', panel: null, searchEntry: false }
  }
  if (['day', 'week', 'month', 'agenda'].includes(saved.view) && validDay(saved.date)) {
    route.view = saved.view
    route.date = saved.date
  }
  const panel = panels.includes(saved.panel) ? saved.panel as Panel : null
  const temporary = panel === 'drawer' || panel === 'inspector' || panel === 'profile'
  return {
    index: saved.index, route, scope: saved.scope === 'team' ? 'team' : 'personal',
    panel: initial && temporary ? null : panel,
    searchEntry: route.search !== null && saved.searchEntry === true,
  }
}

// 닫힌 임시 창 자리가 바로 전 화면과 같다면 다음 이동 때 그 칸을 재사용해요.
// 날짜나 달력 종류가 달라졌으면 서로 다른 기록으로 유지해요.
function sameBase(a: Screen, b: Screen | null) {
  return b !== null && a.panel === null && b.panel === null && a.scope === b.scope
    && a.route.section === b.route.section && a.route.view === b.route.view
    && a.route.date === b.route.date && a.route.search === b.route.search
}

function writeScreen(owner: number, next: Screen, push: boolean, url?: string) {
  const { index, route: { date, view }, scope, searchEntry } = next
  // 작성창을 위한 뒤로 가기 한 칸은 남기되, 저장·삭제한 항목의 옛 편집본을
  // 앞으로 가기나 새로고침으로 다시 열 수 없도록 기록에는 바탕 화면만 담아요.
  const panel = next.panel === 'task' || next.panel === 'event' ? null : next.panel
  const state = { planner: { owner, index, date, view, scope, panel, searchEntry } }
  if (push) window.history.pushState(state, '', url)
  else window.history.replaceState(state, '', url)
}

export function usePlannerNavigation(owner: number, onRestore: (from: Screen, to: Screen) => void) {
  const [screen, setScreen] = useState(() => readScreen(owner, true))
  const current = useRef(screen)
  const closing = useRef(false)
  const restoring = useRef(false)
  const previous = useRef<Screen | null>(null)
  // 반복 범위 선택·빠른 메뉴는 편집창 위에도 떠요. DOM과 Promise는 메모리에만 둬요.
  const overlay = useRef<(() => void) | null>(null)

  function commit(next: Screen, push: boolean, url?: string) {
    if (closing.current || restoring.current) return
    if (push && sameBase(current.current, previous.current)) push = false
    if (push) {
      previous.current = current.current
      next.index++
    }
    writeScreen(owner, next, push, url)
    current.current = next
    setScreen(next)
  }

  const pop = useEffectEvent(() => {
    const prev = current.current
    const next = readScreen(owner)
    if (restoring.current) {
      restoring.current = false
      return
    }
    // 앱의 닫기 버튼은 저장 또는 확인을 이미 마쳤어요. 브라우저에서 직접 이동한
    // 경우만 물어보고, 취소하면 폼을 그대로 둔 채 방문 기록의 위치만 되돌려요.
    const onlyOverlay = overlay.current && prev.index === next.index + 1
    if (onlyOverlay) next.panel = prev.panel
    if (!onlyOverlay && !closing.current && !canLeavePage()) {
      const delta = prev.index - next.index
      if (delta) {
        restoring.current = true
        window.history.go(delta)
      } else writeScreen(owner, prev, false, plannerUrl(prev.route))
      return
    }
    closing.current = false
    const finish = overlay.current
    overlay.current = null
    previous.current = next.index === prev.index + 1 ? prev : null
    current.current = next
    setScreen(next)
    if (!onlyOverlay) onRestore(prev, next)
    finish?.()
  })

  useLayoutEffect(() => {
    writeScreen(owner, current.current, false)
    const restore = () => pop()
    window.addEventListener('popstate', restore)
    return () => window.removeEventListener('popstate', restore)
  }, [owner])

  function back() {
    if (closing.current || restoring.current) return
    closing.current = true
    window.history.back()
  }

  function openOverlay(cancel: () => void) {
    if (overlay.current || closing.current || restoring.current) return
    overlay.current = cancel
    commit({ ...current.current }, true)
  }

  function closeOverlay(then?: () => void) {
    if (!overlay.current || closing.current) return
    if (then) overlay.current = then
    back()
  }

  function openPanel(panel: Panel) {
    const prev = current.current
    if (prev.panel === panel) return
    // 모바일 메뉴·프로필은 선택한 화면으로 바로 교체해 닫힌 메뉴가 다시 열리지 않아요.
    commit({ ...prev, panel }, prev.panel !== 'drawer' && prev.panel !== 'profile')
  }

  function closePanel(panel: Panel | null, mode: 'back' | 'replace' = 'back') {
    const prev = current.current
    if (!panel || prev.panel !== panel) return
    if (mode === 'back' && prev.index > 0) back()
    else commit({ ...prev, panel: null }, false)
  }

  function navigate(patch: Partial<PlannerRoute>, mode: 'push' | 'replace' = 'push', syncUrl = true, scope = current.current.scope) {
    const prev = current.current
    const route = { ...prev.route, ...patch }
    const url = syncUrl || (route.section === 'calendar' && route.view === 'month') ? plannerUrl(route) : undefined
    const changed = scope !== prev.scope || (syncUrl && url !== window.location.pathname + window.location.search)
    const searchEntry = route.search !== null && (prev.searchEntry || prev.route.search === null)
    const push = mode === 'push' && changed && prev.panel !== 'drawer'
    const choseDate = prev.panel === 'drawer' && prev.route.date !== route.date
    const panel = changed || choseDate ? null : prev.panel
    commit({ ...prev, route, panel, scope, searchEntry }, push, url)
  }

  // 저장된 일정으로 이동할 때 작성 폼이 뒤로 가기 경로에 다시 끼지 않게 해요.
  function showSavedEvent(date: string, mobile: boolean) {
    const prev = current.current
    if (prev.panel !== 'event') return
    if (prev.route.date === date && (!mobile || previous.current?.panel === 'inspector')) {
      closePanel('event')
      return
    }
    const route = { ...prev.route, date }
    commit({ ...prev, route, panel: mobile ? 'inspector' : null }, false, plannerUrl(route))
  }

  function dismissTeam() {
    if (previous.current?.scope === 'personal' && previous.current.route.section === 'calendar') back()
    else navigate({}, 'replace', true, 'personal')
  }

  function closeSearch() {
    if (current.current.route.search === null) return
    if (current.current.searchEntry && current.current.index) back()
    else navigate({ search: null }, 'replace')
  }

  return { ...screen, navigate, openPanel, closePanel, closeSearch, openOverlay, closeOverlay, showSavedEvent, dismissTeam }
}
