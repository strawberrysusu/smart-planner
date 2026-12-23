import { useEffectEvent, useLayoutEffect, useRef, useState } from 'react'
import { canLeavePage } from './leaveGuard'
import { readPlannerRoute } from './plannerLocation'
import { DEFAULT_DAY_COUNT, FEATURE_PAGES, plannerUrl, validDay, validDayCount, VIEW_ORDER, type FeaturePage, type PlannerRoute } from './plannerRoute'

const panels = [
  'settings', 'settings-account', 'settings-interview', 'account', 'profile',
  'goals', 'interview', 'team', 'recommend', 'kokedama', 'shop', 'showcase', 'background', 'tools', 'google', 'drawer', 'inspector', 'event', 'task',
] as const
export type Panel = typeof panels[number]
export const showsSnow = (panel: Panel | null) => panel === 'settings' || panel === 'goals'
const isFeaturePage = (value: unknown): value is FeaturePage =>
  FEATURE_PAGES.includes(value as FeaturePage)
const isFeaturePanel = (value: Panel | null): value is FeaturePage =>
  isFeaturePage(value)
function withoutPage(route: PlannerRoute): PlannerRoute {
  if (!route.page) return route
  const { page: _, ...rest } = route
  return rest
}
type Scope = 'personal' | 'team'
type Screen = {
  index: number
  route: PlannerRoute
  scope: Scope
  panel: Panel | null
  searchEntry: boolean
}

function readScreen(owner: number, initial = false): Screen {
  const route = readPlannerRoute()
  const saved = window.history.state?.planner
  if (saved?.owner !== owner || !Number.isSafeInteger(saved.index) || saved.index < 0) {
    return { index: 0, route, scope: 'personal', panel: route.page ?? null, searchEntry: false }
  }
  const view = saved.view === 'agenda' ? 'schedule' : saved.view
  if (VIEW_ORDER.includes(view) && validDay(saved.date)) {
    route.view = view
    route.date = saved.date
    if (view === 'days') route.dayCount = validDayCount(saved.dayCount) ?? DEFAULT_DAY_COUNT
    else delete route.dayCount
  }
  const savedPanel = panels.includes(saved.panel) ? saved.panel as Panel : null
  // 주소에 페이지가 없는 예전 기록은 저장된 패널로 복원한다.
  if (!route.page && isFeaturePanel(savedPanel)) route.page = savedPanel
  const panel = route.page ?? (savedPanel !== null && !isFeaturePanel(savedPanel) ? savedPanel : null)
  const temporary = panel === 'drawer' || panel === 'inspector' || panel === 'profile'
  return {
    index: saved.index, route, scope: saved.scope === 'team' ? 'team' : 'personal',
    panel: initial && temporary ? null : panel,
    searchEntry: route.search !== null && saved.searchEntry === true,
  }
}

// 날짜나 달력 종류가 달라지면 닫힌 창의 기록을 재사용하지 않는다.
function sameBase(a: Screen, b: Screen | null) {
  return b !== null && a.panel === null && b.panel === null && a.scope === b.scope
    && a.route.section === b.route.section && a.route.view === b.route.view
    && a.route.date === b.route.date && a.route.dayCount === b.route.dayCount && a.route.search === b.route.search
    && a.route.page === b.route.page
}

// 직접 진입하거나 기록이 바뀐 경우에는 주소가 같아도 추가로 이동하지 않아요.
function isDuplicateBack(owner: number, from: Screen, to: Screen, previous: Screen | null) {
  if (!previous || from.index !== previous.index + 1 || !sameBase(from, previous) || !sameBase(to, previous)) return false
  const saved = window.history.state?.planner
  return saved?.owner === owner && saved.index === previous.index && saved.panel === null
    && saved.date === previous.route.date && saved.view === previous.route.view
    && saved.dayCount === previous.route.dayCount
    && saved.scope === previous.scope && saved.searchEntry === previous.searchEntry
}

function writeScreen(owner: number, next: Screen, push: boolean, url?: string) {
  const { index, route: { date, view, dayCount }, scope, searchEntry } = next
  const panel = next.panel === 'task' || next.panel === 'event' ? null : next.panel
  const state = { planner: { owner, index, date, view, scope, panel, searchEntry, ...(view === 'days' ? { dayCount } : {}) } }
  if (push) window.history.pushState(state, '', url)
  else window.history.replaceState(state, '', url)
}

export function usePlannerNavigation(owner: number, onRestore: (from: Screen, to: Screen) => void) {
  const [screen, setScreen] = useState(() => readScreen(owner, true))
  const current = useRef(screen)
  const closing = useRef(false)
  const restoring = useRef(false)
  const previous = useRef<Screen | null>(null)
  const lastPushedIndex = useRef<number | null>(null)
  const overlay = useRef<(() => void) | null>(null)
  const leaveFlow = useRef<{ delta: number; next: Screen; restored: boolean; allowed: boolean | null } | null>(null)
  const leaveBypass = useRef(false)

  function commit(next: Screen, push: boolean, url?: string) {
    if (closing.current || restoring.current) return
    if (push && overlay.current) {
      // 겹친 창이 쓰던 기록을 그대로 쓴다. 다른 화면으로 가면 창도 함께 닫는다.
      push = false
      const prev = current.current
      if (next.panel !== prev.panel || next.route.section !== prev.route.section || next.route.search !== prev.route.search) {
        const finish = overlay.current
        overlay.current = null
        finish()
      }
    } else if (push && sameBase(current.current, previous.current)) push = false
    if (push) {
      previous.current = current.current
      next.index++
      lastPushedIndex.current = next.index
    }
    writeScreen(owner, next, push, url)
    current.current = next
    setScreen(next)
  }

  function applyTarget(target: Screen) {
    const prev = current.current
    writeScreen(owner, target, false, plannerUrl(target.route))
    previous.current = target.index === prev.index + 1 ? prev : null
    current.current = target
    setScreen(target)
    onRestore(prev, target)
  }

  function finishLeaveFlow() {
    const flow = leaveFlow.current
    if (!flow || !flow.restored || flow.allowed === null) return
    leaveFlow.current = null
    if (!flow.allowed) return
    if (flow.delta) {
      leaveBypass.current = true
      window.history.go(-flow.delta)
      return
    }
    applyTarget(flow.next)
  }

  const pop = useEffectEvent(() => {
    const prev = current.current
    const next = readScreen(owner)
    if (restoring.current) {
      restoring.current = false
      const flow = leaveFlow.current
      if (flow) {
        flow.restored = true
        finishLeaveFlow()
      }
      return
    }
    const onlyOverlay = overlay.current && prev.index === next.index + 1
    if (onlyOverlay) next.panel = prev.panel
    if (!onlyOverlay && !closing.current) {
      if (leaveBypass.current) {
        leaveBypass.current = false
      } else if (leaveFlow.current) {
        const delta = prev.index - next.index
        if (delta) {
          restoring.current = true
          window.history.go(delta)
        } else writeScreen(owner, prev, false, plannerUrl(prev.route))
        return
      } else {
        const result = canLeavePage()
        if (result !== true) {
          if (typeof result === 'boolean') {
            const delta = prev.index - next.index
            if (delta) {
              restoring.current = true
              window.history.go(delta)
            } else writeScreen(owner, prev, false, plannerUrl(prev.route))
            return
          }
          const flow = { delta: prev.index - next.index, next, restored: false, allowed: null as boolean | null }
          leaveFlow.current = flow
          if (flow.delta) {
            restoring.current = true
            window.history.go(flow.delta)
          } else {
            writeScreen(owner, prev, false, plannerUrl(prev.route))
            flow.restored = true
          }
          void Promise.resolve(result).then((allowed) => {
            const pending = leaveFlow.current
            if (pending !== flow) return
            pending.allowed = allowed
            finishLeaveFlow()
          })
          return
        }
      }
    }
    const skip = !closing.current && !overlay.current && prev.index === lastPushedIndex.current
      && isDuplicateBack(owner, prev, next, previous.current)
    closing.current = false
    const finish = overlay.current
    overlay.current = null
    previous.current = next.index === prev.index + 1 ? prev : null
    current.current = next
    setScreen(next)
    // 이전 기록을 먼저 비워 다음 popstate에서 연속으로 건너뛰지 않도록 한다.
    if (skip) {
      window.history.back()
      return
    }
    if (!onlyOverlay) onRestore(prev, next)
    // 겹친 창에서 고른 날짜는 창을 닫은 뒤에도 유지한다.
    else if (prev.route.date !== next.route.date) commit({ ...next, route: prev.route }, true, plannerUrl(prev.route))
    finish?.()
  })

  useLayoutEffect(() => {
    const page = current.current.route.page
    writeScreen(owner, current.current, false, page ? plannerUrl(current.current.route) : undefined)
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
    if (overlay.current || closing.current || restoring.current) return false
    commit({ ...current.current }, true)
    overlay.current = cancel
    return true
  }

  function closeOverlay(then?: () => void) {
    if (!overlay.current || closing.current) return
    if (then) overlay.current = then
    back()
  }

  function openPanel(panel: Panel) {
    const prev = current.current
    if (prev.panel === panel) return
    const route = isFeaturePage(panel) ? { ...prev.route, page: panel }
      : isFeaturePanel(prev.panel) ? withoutPage(prev.route) : prev.route
    commit(
      { ...prev, route, panel },
      prev.panel !== 'drawer' && prev.panel !== 'profile',
      route.page || isFeaturePanel(prev.panel) ? plannerUrl(route) : undefined,
    )
  }

  function closePanel(panel: Panel | null, mode: 'back' | 'replace' = 'back') {
    const prev = current.current
    if (!panel || prev.panel !== panel) return
    if (mode === 'back' && prev.index > 0) back()
    else {
      const route = isFeaturePage(panel) ? withoutPage(prev.route) : prev.route
      commit({ ...prev, route, panel: null }, false, isFeaturePage(panel) ? plannerUrl(route) : undefined)
    }
  }

  function navigate(patch: Partial<PlannerRoute>, mode: 'push' | 'replace' = 'push', syncUrl = true, scope = current.current.scope) {
    const prev = current.current
    const patchRoute = { ...prev.route, ...patch }
    const provisionalUrl = syncUrl || (patchRoute.section === 'calendar' && patchRoute.view === 'month')
      ? plannerUrl(patchRoute) : undefined
    const changed = scope !== prev.scope || (syncUrl && provisionalUrl !== window.location.pathname + window.location.search)
    const searchEntry = patchRoute.search !== null && (prev.searchEntry || prev.route.search === null)
    const push = mode === 'push' && changed && prev.panel !== 'drawer'
    const choseDate = prev.panel === 'drawer' && prev.route.date !== patchRoute.date
    const panel = changed || choseDate ? null : prev.panel
    const merged = { ...prev.route, ...patch }
    if (merged.view !== 'days') delete merged.dayCount
    else if (validDayCount(merged.dayCount) === null) merged.dayCount = DEFAULT_DAY_COUNT
    const route = isFeaturePanel(panel) ? merged : withoutPage(merged)
    const url = syncUrl || (route.section === 'calendar' && route.view === 'month') ? plannerUrl(route) : undefined
    commit({ ...prev, route, panel, scope, searchEntry }, push, url)
  }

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
