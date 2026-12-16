import { lazy, Suspense, useEffect, useEffectEvent, useLayoutEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { api, type User } from './api'
import { addDays, todayKey } from './dates'
import { ensureHolidayYear, useHolidayRevision } from './holidayStore'
import { usePlannerNavigation } from './usePlannerNavigation'
import { CALENDAR_PATH } from './plannerRoute'
import { vocaLink } from './vocaLogin'
import { newRequestId, pendingRequest, type PendingRequest } from './requestIds'
import type { CompletionResult, LabelList, MonthData, Schedule, SpoonStatus, Team, TeamMonth } from './types'
import { clearSettingsProof, hasSettingsProof } from './settingsProof'
import { calendarLabels, dayLabelChange, OTHER_ID, type DayCustomization } from './dayLabelChoices'
import { ScopeDialog } from './review/OccurrenceScope'
import { memoNotice, readSeries, selectedLabel, type ScopePrompt, type SeriesView, type OccurrenceScope } from './review/seriesActions'
import { CalendarTools } from './review/CalendarTools'
import { offerTrashUndo } from './review/trashUndo'
import { BottomCapacityDock } from './ui/components/BottomCapacityDock'
import { EventQuickMenu, type QuickAction } from './ui/components/EventQuickMenu'
import { EventShareDialog } from './ui/components/EventShareDialog'
import type { OpenEventMenu } from './ui/components/useEventQuickMenu'
import { copyEventText, eventText } from './ui/utils/eventShare'
import { InspectorDrawer } from './ui/components/InspectorDrawer'
import { displayEventInZone, storedEvent, zonedClock, storageDateForWalk, wallInstant } from './ui/utils/calendarTimeZone'
import { displayEdge, withPersonalEdge, withTeamEdge } from './ui/utils/weekEdge'
import type { RepeatDraft } from './ui/utils/repeatDraft'
import DateRestore from './ui/components/DateRestore'
import { MonthView } from './ui/components/MonthView'
import { SearchModal } from './ui/components/SearchModal'
import { SidebarContent } from './ui/components/SidebarContent'
import { TopBar } from './ui/components/TopBar'
import { openPlannerStore, initialPlanner, LocalChangeConflict, type KeyResponse, type PlannerStore } from './plannerStorage'
import { SEED_TASK_LISTS, showTask, showTaskList } from './ui/data/seedTasks'
import { labelForTeam, labelOn, makeEvent } from './ui/data/serverEvents'
import {
  LEGACY_LISTS_KEY,
  LEGACY_TASK_OWNER_KEY,
  LEGACY_TASKS_KEY,
  rememberLegacyOwner,
  toTaskItem,
  toTaskList,
  toTaskPayload,
  uploadLegacyBoard,
  type ServerTask,
  type ServerTaskBoard,
} from './ui/data/serverTasks'
import { TASKS_CHANGED_EVENT } from './ui/data/taskDeadlines'
import { overdueForArchive } from './ui/utils/taskArchive'
import { calendarFilters, categoryFromLabel, memberFromUser } from './ui/data/calendarConfig'
import type {
  AppSection,
  CalendarCategoryConfig,
  CalendarEvent,
  EnergyLayer,
  MemberConfig,
  TaskItem,
  TaskList,
} from './ui/types/calendar'
import { addMonths, calculateDaySpoons, calculateWeekSpoons, filterCalendarEvents, eventsForDay, eventSliceOnDay, formatMonthDay, formatTime12h, getWeekDates, setCalendarConfig } from './ui/utils/calendarUtils'
import { restAfter } from './ui/utils/restBuffer'
import { updatePreference, useResolvedAppearance, useSettingsPreferences } from './settingsPreferences'
import { inAllLanguages, tr, trPreset } from './i18n'

function LoadingScreen() {
  return <p data-loading-screen role="status">{tr('확인 중...')}</p>
}

const EventModal = lazy(() => import('./ui/components/EventModal').then(m => ({ default: m.EventModal })))
const TaskModal = lazy(() => import('./ui/components/TaskModal').then(m => ({ default: m.TaskModal })))
const ProfileModal = lazy(() => import('./ui/components/ProfileModal').then(m => ({ default: m.ProfileModal })))
const TasksView = lazy(() => import('./ui/components/TasksView').then(m => ({ default: m.TasksView })))
const MobileDayView = lazy(() => import('./ui/components/MobileDayView').then(m => ({ default: m.MobileDayView })))
const WeekTimeGrid = lazy(() => import('./ui/components/WeekTimeGrid').then(m => ({ default: m.WeekTimeGrid })))
const AgendaView = lazy(() => import('./ui/components/AgendaView').then(m => ({ default: m.AgendaView })))
const GoalsPage = lazy(() => import('./GoalsPage'))
const InterviewPage = lazy(() => import('./InterviewPage'))
const RecommendPage = lazy(() => import('./RecommendPage'))
const SettingsPage = lazy(() => import('./SettingsPage'))
const TeamPage = lazy(() => import('./TeamPage'))
const ShopPage = lazy(() => import('./ShopPage'))
const KokedamaPage = lazy(() => import('./KokedamaPage'))
const SettingsReauth = lazy(() => import('./SettingsReauth'))

type FeaturePanel = 'team' | 'goals' | 'interview' | 'recommend' | 'kokedama' | 'shop' | 'settings' | null
type CalendarScope = 'personal' | 'team'

const sidebarQuery = '(min-width: 56rem)'
const desktopQuery = '(min-width: 64rem)'
type EventPopup = {
  id: string
  revision: number
  trigger: HTMLElement
} & ({ mode: 'menu'; x: number; y: number } | { mode: 'share' | 'copyText' | 'copying' })

type Props = {
  me: User
  onLogout: () => void
  onMeChange: (id: number, fields: Partial<Pick<User, 'nickname' | 'situation' | 'useType'>>) => void
  notificationSlot?: ReactNode
}

function PlannerApp(props: Props) {
  return <LoadPlanner key={props.me.id} {...props} />
}

function LoadPlanner(props: Props) {
  const [store, setStore] = useState<PlannerStore | null>()
  const userId = props.me.id
  useEffect(() => {
    let cancelled = false
    async function load() {
      try {
        const result = await api<KeyResponse>('GET', '/api/auth/local-key')
        if (cancelled) return
        if (!result.ok || !result.data) throw new Error(tr('저장 키를 받지 못했어요.'))
        const opened = await openPlannerStore(userId, result.data, localStorage)
        if (!cancelled) setStore(opened)
      } catch {
        if (!cancelled) setStore(null)
      }
    }
    void load()
    return () => { cancelled = true }
  }, [userId])

  if (store === undefined) return <p role="status">{tr('이 기기의 내 할 일과 메모를 여는 중이에요.')}</p>
  return <PlannerScreen {...props} store={store} />
}

function PlannerScreen({ me, onLogout, onMeChange, notificationSlot, store }: Props & { store: PlannerStore | null }) {
  const initial = store?.initial ?? initialPlanner()
  const [saveError, setSaveError] = useState('')
  const localSavePending = useRef(false)
  const [{ id: selectedEventId, fromSearch }, setEventSelection] = useState<{ id: string | null; fromSearch: boolean }>({ id: null, fromSearch: false })
  const setSelectedEventId = (id: string | null, fromSearch = false) => setEventSelection({ id, fromSearch })
  const [teamReloadKey, setTeamReloadKey] = useState(0)
  const opening = useRef(0)
  const [eventPopup, setEventPopup] = useState<EventPopup | null>(null)
  const {
    route, scope, panel, navigate, openPanel, closePanel, closeSearch,
    openOverlay, closeOverlay, showSavedEvent, dismissTeam,
  } = usePlannerNavigation(me.id, (prev, next) => {
    opening.current++
    if (prev.panel === 'team') setTeamReloadKey(n => n + 1)
    if (prev.scope !== next.scope || prev.route.date !== next.route.date || prev.route.section !== next.route.section) {
      setSelectedEventId(null)
    }
    setEventPopup(null)
  })
  const { section: activeSection, view: viewMode, date: selectedDate } = route
  const searchOpen = route.search !== null
  const eventModalOpen = panel === 'event'
  const taskModalOpen = panel === 'task'
  const profileOpen = panel === 'profile'
  const settingsOpen = panel === 'account'
  const toolsOpen = panel === 'tools'
  const featurePanel: FeaturePanel = panel === 'settings-account' || panel === 'settings-interview' ? 'settings'
    : panel === 'settings' || panel === 'goals' || panel === 'team' || panel === 'interview' || panel === 'recommend'
      || panel === 'kokedama' || panel === 'shop' ? panel : null

  const searchOpener = useRef<HTMLElement | null>(null)
  const searchToInspector = useRef(false)
  const desktopHeading = useRef<HTMLHeadingElement>(null)
  const openSearch = (e?: React.MouseEvent<HTMLElement>) => {
    if (searchOpen) return
    searchOpener.current = e?.currentTarget ?? document.activeElement as HTMLElement | null
    searchToInspector.current = false
    navigate({ search: '' })
  }

  const toggleSearch = () => {
    if (searchOpen) closeSearch()
    else openSearch()
  }

  const updateSearchQuery = (query: string) => {
    if (searchOpen) navigate({ search: query }, 'replace')
  }

  const [desktopSidebarOpen, setDesktopSidebarOpen] = useState(true)
  const [desktopPanelOpen, setDesktopPanelOpen] = useState(() =>
    typeof window === 'undefined' ? false : window.innerWidth >= 1280
  )
  const [isDesktop, setIsDesktop] = useState(() => typeof window !== 'undefined' && window.matchMedia(desktopQuery).matches)
  const [canPinSidebar, setCanPinSidebar] = useState(() => typeof window !== 'undefined' && window.matchMedia(sidebarQuery).matches)
  const drawerOpen = !canPinSidebar && panel === 'drawer'
  const sidebarPinned = canPinSidebar && desktopSidebarOpen
  const sidebarExpanded = canPinSidebar ? desktopSidebarOpen : drawerOpen
  const menuLabel = canPinSidebar
    ? (desktopSidebarOpen ? tr('사이드바 접기') : tr('사이드바 펼치기'))
    : (drawerOpen ? tr('메뉴 닫기') : tr('메뉴 열기'))
  const menuButton = useRef<HTMLButtonElement>(null)
  const drawerCloseButton = useRef<HTMLButtonElement>(null)
  const wasDrawerOpen = useRef(false)
  const rightPanelOpen = isDesktop ? desktopPanelOpen : panel === 'inspector'
  const openInspector = () => {
    if (isDesktop) setDesktopPanelOpen(true)
    else openPanel('inspector')
  }
  const panelOpener = useRef<HTMLElement | null>(null)

  const [personalMonth, setPersonal] = useState<MonthData | null>(null)
  const [sharedMonth, setTeamMonth] = useState<TeamMonth | null>(null)
  const [team, setTeam] = useState<Team | null | undefined>(undefined)
  const [loadError, setLoadError] = useState('')
  const [reloadKey, setReloadKey] = useState(0)

  const [toastMessage, setToastMessage] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const createAttempt = useRef<PendingRequest<unknown> | null>(null)
  const [editingSeries, setEditingSeries] = useState<SeriesView | null>(null)
  const [scopePrompt, setScopePrompt] = useState<ScopePrompt | null>(null)
  const seriesAttempt = useRef<PendingRequest<unknown> | null>(null)
  function askScope(view: SeriesView, deleting: boolean, notice?: string) {
    return new Promise<OccurrenceScope | null>(resolve => {
      const finish = (choice: OccurrenceScope | null) => {
        setScopePrompt(null)
        resolve(choice)
      }
      openOverlay(() => finish(null))
      setScopePrompt({ view, deleting, memoNotice: notice, resolve: finish })
    })
  }
  const editingRevision = useRef<number | null>(null)
  const [editingEvent, setEditingEvent] = useState<CalendarEvent | null>(null)
  const [duplicateFrom, setDuplicateFrom] = useState<CalendarEvent | null>(null)
  const [modalDefaultDate, setModalDefaultDate] = useState<string>(() => todayKey())
  const [modalDefaultHour, setModalDefaultHour] = useState(10)
  const [modalDefaultTitle, setModalDefaultTitle] = useState('')

  const [taskLists, setTaskLists] = useState<TaskList[]>([])
  const [tasks, setTasks] = useState<TaskItem[]>([])
  const [tasksReady, setTasksReady] = useState(false)
  const [tasksFromServer, setTasksFromServer] = useState(false)
  const [todayIso, setTodayIso] = useState<string>(() => todayKey())
  useEffect(() => {
    const timer = window.setInterval(() => setTodayIso(todayKey()), 60_000)
    return () => window.clearInterval(timer)
  }, [])
  // 보상 스푼 현황이에요. 날짜가 바뀌면 주간·월간 한도가 새로 시작할 수 있어 다시 읽어요. 못 읽으면 칸을 숨겨요.
  const [spoonStatus, setSpoonStatus] = useState<SpoonStatus | null>(null)
  useEffect(() => {
    let cancelled = false
    void api<SpoonStatus>('GET', '/api/spoons').then((result) => {
      if (!cancelled && result.ok) setSpoonStatus(result.data)
    })
    return () => { cancelled = true }
  }, [me.id, todayIso])
  // 라벨을 추가하기 전에 본인 확인 창을 띄우고, 확인했는지를 이 함수로 돌려줘요. null이면 창이 없어요.
  const [reauth, setReauth] = useState<((verified: boolean) => void) | null>(null)
  const [activeListFilter, setActiveListFilter] = useState<'all' | 'starred' | string>('all')
  const [editingTask, setEditingTask] = useState<TaskItem | null>(null)
  const [modalDefaultListId, setModalDefaultListId] = useState<string>(SEED_TASK_LISTS[0].id)
  const [modalDefaultTaskTitle, setModalDefaultTaskTitle] = useState('')

  const [visibleLayers, setVisibleLayers] = useState<Record<EnergyLayer, boolean>>({
    focus: true,
    collab: true,
    recovery: true,
  })
  const [calendarChoices, setActiveCalendars] = useState<Record<string, boolean>>({})
  const [memberChoices, setActiveMembers] = useState<Record<string, boolean>>({})
  const [showMyEvents, setShowMyEvents] = useState(true)
  const [showTeamEvents, setShowTeamEvents] = useState(true)
  const walkAdded = initial.walkAdded
  const [dailyCapacity, setDailyCapacity] = useState(initial.dailyCapacity)
  const isDark = useResolvedAppearance() === 'dark'
  const { preferences } = useSettingsPreferences()
  const weekStartsOn = preferences.weekStartsOn
  const toggleTheme = () => {
    updatePreference('appearance', isDark ? 'light' : 'dark')
  }
  const [showHolidays, setShowHolidays] = useState(initial.showHolidays)
  useHolidayRevision()
  const holidayYear = Number(selectedDate.slice(0, 4))
  const holidayLoadedOnce = useRef(false)
  useEffect(() => {
    if (!showHolidays) return
    const force = !holidayLoadedOnce.current
    holidayLoadedOnce.current = true
    void ensureHolidayYear(holidayYear, force)
  }, [holidayYear, showHolidays])
  const [hideDDay, setHideDDay] = useState<boolean>(() => Boolean(initial.hideDDay))
  const [pinnedMemo, setPinnedMemo] = useState(initial.pinnedMemo)

  const month = selectedDate.slice(0, 7)
  const weekDates = useMemo(() => getWeekDates(selectedDate, weekStartsOn), [selectedDate, weekStartsOn])
  const { language, timeZone } = useSettingsPreferences().preferences
  const edge = useMemo(() => displayEdge(viewMode === 'week' ? weekDates : null, month,
    timeZone !== 'Asia/Seoul' && timeZone !== 'Asia/Tokyo'), [weekDates, month, viewMode, timeZone])
  const adjacentMonth = edge?.month
  const [neighbor, setNeighbor] = useState<{ key: string; mine?: MonthData; shared?: TeamMonth }>()
  const edgeKey = [scope, team?.id, month, adjacentMonth, reloadKey, teamReloadKey].join(':')
  const personal = useMemo(() => {
    if (personalMonth?.month !== month) return null
    return edge && neighbor?.key === edgeKey && neighbor.mine
      ? withPersonalEdge(personalMonth, neighbor.mine, edge) : personalMonth
  }, [personalMonth, month, neighbor, edge, edgeKey])
  const teamMonth = useMemo(() => {
    if (sharedMonth?.month !== month || sharedMonth.teamId !== team?.id) return null
    return edge && neighbor?.key === edgeKey && neighbor.shared
      ? withTeamEdge(sharedMonth, neighbor.shared, edge) : sharedMonth
  }, [sharedMonth, month, team, neighbor, edge, edgeKey])

  useEffect(() => {
    let active = true
    if (!adjacentMonth || (scope === 'team' && !team)) return
    async function loadEdge() {
      const result = scope === 'personal'
        ? await api<MonthData>('GET', '/api/calendar?month=' + adjacentMonth)
        : await api<TeamMonth>('GET', '/api/teams/calendar?month=' + adjacentMonth)
      if (!active) return
      if (!result.ok || !result.data) {
        setNeighbor(undefined)
        setToastMessage(tr('인접한 달의 일정을 불러오지 못했어요. {0}', result.message))
        return
      }
      const data = result.data
      setNeighbor('teamId' in data ? { key: edgeKey, shared: data } : { key: edgeKey, mine: data })
    }
    void loadEdge()
    return () => { active = false }
  }, [scope, team, adjacentMonth, edgeKey])

  useEffect(() => {
    let cancelled = false
    async function load() {
      const result = await api<{ team: Team | null }>('GET', '/api/teams/me')
      if (cancelled) return
      if (result.ok && result.data !== null) {
        setTeam(result.data.team)
      } else {
        setTeam(null)
      }
    }
    load()
    return () => {
      cancelled = true
    }
  }, [teamReloadKey])

  useEffect(() => {
    let cancelled = false
    const post = (path: string, body: unknown) => api<unknown>('POST', path, body)
    const getBoard = () => api<ServerTaskBoard>('GET', '/api/tasks')
    async function load() {
      setTasksFromServer(false)
      const result = await getBoard()
      if (cancelled) return
      if (!result.ok || result.data === null) {
        setTaskLists(initial.taskLists)
        setTasks(initial.tasks)
        setTasksFromServer(false)
        setTasksReady(true)
        return
      }
      let board = result.data
      const serverEmpty = board.lists.length === 0 && board.tasks.length === 0
      const localHasData = initial.taskLists.length > 0 || initial.tasks.length > 0
      if (serverEmpty && localHasData) {
        const migrated = await uploadLegacyBoard(initial.taskLists, initial.tasks, post, getBoard)
        if (cancelled) return
        if (migrated !== null) board = migrated
      }
      rememberLegacyOwner(me.id)
      setTaskLists(board.lists.map(toTaskList))
      setTasks(board.tasks.map(toTaskItem))
      setTasksFromServer(true)
      setTasksReady(true)
    }
    load()
    return () => {
      cancelled = true
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [me.id])

  useEffect(() => {
    if (scope !== 'personal') return
    let cancelled = false
    async function load() {
      setLoadError('')
      const result = await api<MonthData>('GET', `/api/calendar?month=${month}`)
      if (cancelled) return
      if (result.ok && result.data !== null) {
        setPersonal(result.data)
      } else {
        setLoadError(result.message)
      }
    }
    load()
    return () => {
      cancelled = true
    }
  }, [scope, month, reloadKey])

  useEffect(() => {
    if (scope !== 'team' || !team) return
    let cancelled = false
    async function load() {
      setLoadError('')
      const result = await api<TeamMonth>('GET', `/api/teams/calendar?month=${month}`)
      if (cancelled) return
      if (result.ok && result.data !== null) {
        setTeamMonth(result.data)
      } else {
        setLoadError(result.message)
        if (result.status === 404) setTeamReloadKey((n) => n + 1)
      }
    }
    load()
    return () => {
      cancelled = true
    }
  }, [scope, month, reloadKey, team])

  useEffect(() => {
    if (!store) return
    let cancelled = false
    localSavePending.current = true
    // 서버에서 할 일을 다 읽기 전에는 기존 대비본을 그대로 두어, 빈 목록으로 덮어쓰지 않아요.
    store.save({
      tasks: tasksReady ? tasks : initial.tasks,
      taskLists: tasksReady ? taskLists : initial.taskLists,
      pinnedMemo, walkAdded, dailyCapacity, showHolidays, isDark, hideDDay,
    })
      .then(() => { if (!cancelled) setSaveError('') })
      .catch((error) => {
        if (cancelled) return
        setSaveError(error instanceof LocalChangeConflict
          ? tr('다른 탭에서 자료가 바뀌어 이 탭의 변경을 저장하지 못했어요. 필요한 내용을 복사한 뒤 새로고침해 주세요.')
          : tr('이 기기에 할 일·고정 메모·보기 설정을 저장하지 못했어요. 창을 닫기 전에 필요한 내용을 복사해 주세요.'))
      })
      .finally(() => { if (!cancelled) localSavePending.current = false })
    return () => { cancelled = true }
  }, [store, tasksReady, taskLists, tasks, walkAdded, dailyCapacity, showHolidays, pinnedMemo, isDark, hideDDay])

  useEffect(() => {
    if (!tasksReady) return
    try {
      localStorage.setItem(LEGACY_LISTS_KEY, JSON.stringify(taskLists))
      localStorage.setItem(LEGACY_TASKS_KEY, JSON.stringify(tasks))
      localStorage.setItem(LEGACY_TASK_OWNER_KEY, String(me.id))
    } catch {
    }
  }, [me.id, tasksReady, taskLists, tasks])

  useEffect(() => {
    window.dispatchEvent(new window.Event(TASKS_CHANGED_EVENT))
  }, [tasks])

  const overdueArchiveDay = useRef('')
  useEffect(() => {
    if (!tasksReady || !tasksFromServer) return
    if (overdueArchiveDay.current === todayIso) return
    overdueArchiveDay.current = todayIso
    const overdue = overdueForArchive(tasks, todayIso)
    if (overdue.length === 0) return
    const archivedAt = Date.now()
    const ids = new Set(overdue.map((task) => task.id))
    setTasks((prev) =>
      prev.map((task) => (ids.has(task.id) ? { ...task, archivedAt, archiveReason: 'overdue' } : task))
    )
    for (const task of overdue) {
      void api('PUT', `/api/tasks/${encodeURIComponent(task.id)}`, toTaskPayload({ ...task, archivedAt, archiveReason: 'overdue' }))
        .then((result) => {
          if (!result.ok) {
            setTasks((prev) =>
              prev.map((t) =>
                t.id === task.id ? { ...t, archivedAt: undefined, archiveReason: undefined } : t
              )
            )
          }
        })
    }
  }, [tasksReady, tasksFromServer, tasks, todayIso])

  useEffect(() => {
    if (!toastMessage) return
    const timer = window.setTimeout(() => setToastMessage(null), 2800)
    return () => window.clearTimeout(timer)
  }, [toastMessage])

  const discardHiddenPanel = useEffectEvent(() => {
    if ((panel === 'drawer' && canPinSidebar) || (panel === 'inspector' && isDesktop)) {
      closePanel(panel, 'replace')
    }
  })
  useLayoutEffect(() => { discardHiddenPanel() }, [panel, canPinSidebar, isDesktop])

  useEffect(() => {
    const sidebar = window.matchMedia(sidebarQuery)
    const desktop = window.matchMedia(desktopQuery)
    const syncSidebar = () => setCanPinSidebar(sidebar.matches)
    const syncDesktop = () => {
      setIsDesktop(desktop.matches)
      if (!desktop.matches) setDesktopPanelOpen(false)
    }
    sidebar.addEventListener('change', syncSidebar)
    desktop.addEventListener('change', syncDesktop)
    syncSidebar()
    syncDesktop()
    return () => {
      sidebar.removeEventListener('change', syncSidebar)
      desktop.removeEventListener('change', syncDesktop)
    }
  }, [])

  useLayoutEffect(() => {
    if (drawerOpen && !wasDrawerOpen.current) {
      drawerCloseButton.current?.focus()
    } else if (!drawerOpen && wasDrawerOpen.current && !eventModalOpen && !taskModalOpen && !searchOpen && !featurePanel) {
      menuButton.current?.focus()
    }
    wasDrawerOpen.current = drawerOpen
  }, [drawerOpen, eventModalOpen, taskModalOpen, searchOpen, featurePanel])

  useLayoutEffect(() => {
    if (featurePanel || !panelOpener.current) return
    const opener = panelOpener.current
    panelOpener.current = null
    if (opener.isConnected && !opener.closest('[inert]')) opener.focus()
    else menuButton.current?.focus()
  }, [featurePanel])

  const handleShortcut = useEffectEvent((e: KeyboardEvent) => {
    if (e.isComposing || e.keyCode === 229) return
    if (featurePanel || eventPopup || eventModalOpen || taskModalOpen || settingsOpen || document.querySelector('dialog[open]')) return
    if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
      e.preventDefault()
      toggleSearch()
    } else if (e.key === 'Escape' && drawerOpen) {
      closePanel('drawer')
    } else if (e.key === 'Escape' && searchOpen) {
      closeSearch()
    }
  })
  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => handleShortcut(event)
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [])

  const personalCategories = useMemo<CalendarCategoryConfig[]>(
    () => calendarLabels(personal).labels.map(categoryFromLabel),
    // oxlint-disable-next-line react-hooks/exhaustive-deps
    [personal, language]
  )

  const choices = useMemo(() => calendarLabels(personal), [personal])
  const categories = useMemo<CalendarCategoryConfig[]>(() => {
    if (scope === 'team') {
      if (!teamMonth) return []
      const seen = new Set<number>()
      const list: CalendarCategoryConfig[] = []
      for (const member of teamMonth.members) {
        for (const label of member.labels) {
          if (seen.has(label.id)) continue
          seen.add(label.id)
          list.push(categoryFromLabel(label))
        }
      }
      return calendarFilters(list)
    }
    return calendarFilters(choices.labels.map(categoryFromLabel))
  // oxlint-disable-next-line react-hooks/exhaustive-deps
  }, [scope, choices, teamMonth, language])

  const members = useMemo<MemberConfig[]>(() => {
    if (scope === 'team' && team) {
      return team.members.map((member, index) => memberFromUser(member, index, member.id === me.id))
    }
    return [memberFromUser(me, 0, true)]
  // oxlint-disable-next-line react-hooks/exhaustive-deps
  }, [scope, team, me, language])

  const activeCalendars = useMemo(() => Object.fromEntries(
    categories.map(({ id }) => [id, calendarChoices[id] ?? true]),
  ), [categories, calendarChoices])
  const visibleDayLabels = useMemo(() => scope === 'personal'
    ? choices.dayLabels.filter(d => activeCalendars[String(d.labelId)]) : [], [scope, choices, activeCalendars])
  const activeMembers = useMemo(() => Object.fromEntries(
    members.map(({ id }) => [id, memberChoices[id] ?? true]),
  ), [members, memberChoices])

  setCalendarConfig(categories, members)

  const storedEvents = useMemo<CalendarEvent[]>(() => {
    if (scope === 'team') {
      if (!teamMonth) return []
      const list: CalendarEvent[] = []
      for (const member of teamMonth.members) {
        for (const [position, schedule] of member.schedules.entries()) {
          const label = labelForTeam(member, schedule)
          const key = schedule.id === null ? `hidden-${schedule.date}-${schedule.startTime}-${position}` : String(schedule.id)
          list.push(makeEvent(schedule, label, String(member.userId), {}, `t-${member.userId}-${key}`))
        }
      }
      return list
    }
    if (!personal) return []
    return personal.schedules.map((schedule) => {
      const label = labelOn(choices.labels, choices.dayLabels, schedule.date)
      return makeEvent(schedule, label, String(me.id), {}, `s-${schedule.id}`, choices.normalizeLabelId, choices.labels)
    })
  // oxlint-disable-next-line react-hooks/exhaustive-deps
  }, [scope, teamMonth, personal, choices, me.id, language])

  const events = useMemo(() => storedEvents.map(ev => displayEventInZone(ev, timeZone)), [storedEvents, timeZone])

  const scopedEvents = useMemo(() => {
    if (scope !== 'team') return events
    return events.filter((ev) => {
      const isMine = ev.members?.includes(String(me.id)) ?? false
      return isMine ? showMyEvents : showTeamEvents
    })
  }, [events, scope, showMyEvents, showTeamEvents, me.id])

  const { myEventCount, teamEventCount } = useMemo(() => {
    const counts = { myEventCount: 0, teamEventCount: 0 }
    if (scope !== 'team' || sharedMonth?.month !== month || sharedMonth.teamId !== team?.id) return counts
    for (const member of sharedMonth.members) {
      const ids = new Set<number>()
      for (const { id } of member.schedules) {
        if (id !== null && ids.has(id)) continue
        if (id !== null) ids.add(id)
        if (member.userId === me.id) counts.myEventCount++
        else counts.teamEventCount++
      }
    }
    return counts
  }, [scope, sharedMonth, month, team?.id, me.id])

  const filteredEvents = useMemo(() => {
    const visible = filterCalendarEvents(scopedEvents, {
      visibleLayers, activeCalendars, activeMembers, showHolidays,
    })
    if (!rightPanelOpen || !fromSearch || !selectedEventId) return visible
    const match = events.find(ev => (ev.id === selectedEventId ||
      (selectedEventId.endsWith('-') && ev.id.startsWith(selectedEventId))) && eventSliceOnDay(ev, selectedDate))
    return match && !visible.includes(match) ? [...visible, match] : visible
  }, [scopedEvents, visibleLayers, activeCalendars, activeMembers, showHolidays,
    rightPanelOpen, fromSearch, selectedEventId, events, selectedDate])

  const weeklyStats = useMemo(
    () => calculateWeekSpoons(filteredEvents, weekDates, dailyCapacity, tasks),
    [filteredEvents, weekDates, dailyCapacity, tasks]
  )
  const selectedDaySummary = useMemo(
    () => calculateDaySpoons(filteredEvents, selectedDate, dailyCapacity, tasks),
    [filteredEvents, selectedDate, dailyCapacity, tasks]
  )
  const selectedDayEvents = useMemo(
    () => eventsForDay(filteredEvents, selectedDate),
    [filteredEvents, selectedDate]
  )
  const selectedEvent = useMemo(
    () => filteredEvents.find((ev) => ev.id === selectedEventId) ?? null,
    [filteredEvents, selectedEventId]
  )
  const inspectorModal = activeSection === 'calendar' && !isDesktop && rightPanelOpen
  useLayoutEffect(() => {
    if (searchOpen) return
    const opener = searchOpener.current
    searchOpener.current = null
    if (searchToInspector.current) {
      if (isDesktop && rightPanelOpen) desktopHeading.current?.focus({ preventScroll: true })
      searchToInspector.current = isDesktop && rightPanelOpen && !!selectedEventId && !selectedEvent
    } else if (!eventModalOpen && !taskModalOpen && opener?.isConnected && !opener.closest('[inert]')) {
      opener.focus({ preventScroll: true })
    }
  }, [searchOpen, isDesktop, rightPanelOpen, selectedEventId, selectedEvent, eventModalOpen, taskModalOpen])

  const focusCountBeforeThu = useMemo(() => {
    const earlyWeekDates = weekDates.slice(0, 4)
    return filteredEvents.filter(
      (ev) => !ev.isAllDay && ev.layer === 'focus' && earlyWeekDates.some((iso) => eventSliceOnDay(ev, iso) !== null)
    ).length
  }, [filteredEvents, weekDates])

  const dayLabelId = useMemo(() => {
    if (scope !== 'personal' || !personal) return null
    const found = choices.dayLabels.find((d) => d.date === selectedDate)
    return found ? String(found.labelId) : null
  }, [scope, personal, choices, selectedDate])

  const teamDayLabels = useMemo(() => {
    if (scope !== 'team' || !teamMonth) return []
    return teamMonth.members
      .filter((member) => (member.userId === me.id ? showMyEvents : showTeamEvents))
      .map((member) => {
      const label = labelOn(member.labels, member.dayLabels, selectedDate, 'team')
      const category = label ? categories.find((c) => c.id === String(label.id)) : undefined
      const config = members.find((m) => m.id === String(member.userId))
      return {
        userId: member.userId,
        name: member.nickname,
        label: label ? trPreset(label.name) : null,
        swatchClass: category?.swatchClass ?? '',
        avatarText: config?.avatarText,
        badgeClass: config?.badgeClass ?? '',
        }
      })
  }, [scope, teamMonth, selectedDate, categories, members, me.id, showMyEvents, showTeamEvents])
  // oxlint-disable-next-line react-hooks/exhaustive-deps
  const shownTasks = useMemo(() => tasks.map(showTask), [tasks, language])
  // oxlint-disable-next-line react-hooks/exhaustive-deps
  const shownTaskLists = useMemo(() => taskLists.map(showTaskList), [taskLists, language])

  const taskCompletedCount = useMemo(() => tasks.filter((t) => t.completed).length, [tasks])

  const handleChangeSection = (section: AppSection) => {
    navigate({ section })
    if (section === 'tasks') setSelectedEventId(null)
  }

  const handleChangeScope = (next: CalendarScope) => {
    navigate({ section: 'calendar' }, 'push', true, next)
    setSelectedEventId(null)
    if (next === 'team') {
      setShowMyEvents(true)
      setShowTeamEvents(true)
    }
  }

  const handleHome = () => {
    if (activeSection === 'tasks') {
      handleChangeSection('calendar')
      closePanel('drawer')
      return
    }
    if (busy || localSavePending.current) {
      setToastMessage(tr('저장 중이에요. 저장이 끝난 뒤 다시 눌러 주세요.'))
      return
    }
    const onlyInMemory = !store && (pinnedMemo !== initial.pinnedMemo ||
      walkAdded !== initial.walkAdded || dailyCapacity !== initial.dailyCapacity ||
      showHolidays !== initial.showHolidays || isDark !== initial.isDark ||
      hideDDay !== Boolean(initial.hideDDay))
    if ((saveError || onlyInMemory) && !window.confirm(tr('이 기기에 저장하지 못한 변경 사항이 있어요. 변경 사항을 버리고 홈으로 돌아갈까요?'))) return
    window.history.replaceState(null, '', CALENDAR_PATH)
    window.location.reload()
  }

  const handleToggleCalendar = (id: string) => {
    setActiveCalendars((prev) => ({ ...prev, [id]: !(prev[id] ?? true) }))
  }

  const handleToggleMember = (id: string) => {
    setActiveMembers((prev) => ({ ...prev, [id]: !(prev[id] ?? true) }))
  }

  const handleResetMembers = () => setActiveMembers({})

  const monthlyNavigation = viewMode === 'month' || viewMode === 'agenda'
  function jumpDate(iso: string) {
    if (iso < '1900-01-01' || iso > '2999-12-31') {
      setToastMessage(tr('1900년부터 2999년까지 이동할 수 있어요.'))
      return
    }
    navigate({ date: iso })
    setSelectedEventId(null)
    if (!isDesktop) closePanel('inspector')
  }
  const handleToday = () => jumpDate(zonedClock(Date.now(), timeZone).slice(0, 10))

  const handlePrev = () => {
    jumpDate(monthlyNavigation ? addMonths(selectedDate, -1) : addDays(selectedDate, viewMode === 'day' ? -1 : -7))
  }

  const handleNext = () => {
    jumpDate(monthlyNavigation ? addMonths(selectedDate, 1) : addDays(selectedDate, viewMode === 'day' ? 1 : 7))
  }

  const handleToggleSidebar = () => {
    if (canPinSidebar) setDesktopSidebarOpen((prev) => !prev)
    else if (drawerOpen) closePanel('drawer')
    else openPanel('drawer')
  }

  const myScheduleIdFromEvent = (eventId: string): number | null => {
    const prefix = `t-${me.id}-`
    if (!eventId.startsWith(prefix)) return null
    const rest = eventId.slice(prefix.length)
    return /^\d+$/.test(rest) ? Number(rest) : null
  }

  const openCreateModal = (dateIso = selectedDate, hour = 10, defaultTitle = '', copy?: CalendarEvent) => {
    createAttempt.current = null
    opening.current++
    setEditingSeries(null)
    editingRevision.current = null
    setEditingEvent(null)
    setSelectedEventId(null)
    setDuplicateFrom(copy ?? null)
    setModalDefaultDate(dateIso)
    setModalDefaultHour(hour)
    setModalDefaultTitle(defaultTitle)
    openPanel('event')
  }

  const openEditModal = async (event: CalendarEvent) => {
    const id = scope === 'team' ? myScheduleIdFromEvent(event.id) : Number(event.id.replace(/^s-/, ''))
    if (id === null) {
      setToastMessage(tr('팀원의 일정은 고칠 수 없어요. 내 일정만 고칠 수 있어요.'))
      return
    }
    const saved = personal?.schedules.find(s => s.id === id)
    if (!saved || !events.some(ev => ev.id === event.id)) return
    const token = ++opening.current
    const result = saved.recurring ? await readSeries(saved) : null
    if (token !== opening.current) return
    if (result && !result.view) {
      setToastMessage(result.error)
      await reloadAfterChange()
      return
    }
    setEditingSeries(result?.view ?? null)
    seriesAttempt.current = null
    editingRevision.current = saved.revision
    setDuplicateFrom(null)
    const label = labelOn(choices.labels, choices.dayLabels, saved.date)
    setEditingEvent(makeEvent(saved, label, String(me.id), {}, 's-' + id, choices.normalizeLabelId, choices.labels))
    setModalDefaultDate(saved.date)
    setModalDefaultTitle('')
    openPanel('event')
  }

  const canOpenMenu = scope === 'personal' && activeSection === 'calendar' && !busy && !eventModalOpen
    && !featurePanel && !toolsOpen && !searchOpen && !profileOpen && !settingsOpen && !drawerOpen
  const openEventMenu: OpenEventMenu = (item, x, y, trigger) => {
    if (!canOpenMenu || item.isHoliday || !item.id.startsWith('s-')) return
    const source = personal?.schedules.find(s => 's-' + s.id === item.id)
    if (!source) return
    openOverlay(() => {
      setEventPopup(null)
      if (trigger.isConnected) trigger.focus({ preventScroll: true })
    })
    setEventPopup({ id: item.id, revision: source.revision, mode: 'menu', x, y, trigger })
  }
  const popupEvent = eventPopup && canOpenMenu && personal?.schedules.some(s =>
    's-' + s.id === eventPopup.id && s.revision === eventPopup.revision)
    ? filteredEvents.find(item => item.id === eventPopup.id) : undefined
  const closeEventPopup = () => closeOverlay()
  const dismissStalePopup = useEffectEvent(closeEventPopup)
  useLayoutEffect(() => {
    if (eventPopup && !popupEvent) dismissStalePopup()
  }, [eventPopup, popupEvent])

  async function runQuickAction(action: QuickAction) {
    if (!popupEvent || eventPopup?.mode !== 'menu') return
    if (action === 'share') {
      setEventPopup({ ...eventPopup, mode: 'share' })
      return
    }
    if (action === 'copyText') {
      const pending: EventPopup = { ...eventPopup, mode: 'copying' }
      setEventPopup(pending)
      const copied = await copyEventText(eventText(popupEvent))
      if (!copied) setEventPopup(active => active === pending ? { ...pending, mode: 'copyText' } : active)
      if (copied) {
        closeEventPopup()
        setToastMessage(tr('일정 제목과 시간을 복사했어요.'))
        if (eventPopup.trigger.isConnected) eventPopup.trigger.focus({ preventScroll: true })
      }
      return
    }
    closeOverlay(() => {
      setEventPopup(null)
      if (action === 'delete') void handleDeleteEvent(popupEvent.id)
      else if (action === 'edit') void openEditModal(popupEvent)
      else if (action === 'duplicate') openCreateModal(storedEvent(popupEvent).date, 10, '', storedEvent(popupEvent))
    })
  }

  const openCreateTaskModal = (listId?: string, defaultTitle = '') => {
    const resolved =
      listId ||
      (activeListFilter !== 'all' && activeListFilter !== 'starred'
        ? activeListFilter
        : taskLists[0]?.id || 'list-focus')
    setEditingTask(null)
    setModalDefaultListId(resolved)
    setModalDefaultTaskTitle(defaultTitle)
    openPanel('task')
  }

  const openEditTaskModal = (task: TaskItem) => {
    setEditingTask(task)
    setModalDefaultListId(task.listId)
    setModalDefaultTaskTitle('')
    openPanel('task')
  }

  const handleSelectEventAndFocus = (ev: CalendarEvent | null, visibleDate?: string) => {
    if (!ev) {
      setSelectedEventId(null)
      return
    }
    navigate({ date: visibleDate ?? (eventSliceOnDay(ev, selectedDate) ? selectedDate : ev.date) }, 'replace', false)
    setSelectedEventId(ev.id)
    openInspector()
  }

  const focusCalendarEvent = (event: CalendarEvent, visibleDate: string, syncUrl: boolean) => {
    navigate(syncUrl
      ? { section: 'calendar', date: visibleDate, search: null }
      : { date: visibleDate }, 'push', syncUrl)
    if (!syncUrl || scope !== 'team') {
      if (!visibleLayers[event.layer]) setVisibleLayers((prev) => ({ ...prev, [event.layer]: true }))
      if (event.calendarId && !activeCalendars[event.calendarId]) {
        setActiveCalendars((prev) => ({ ...prev, [event.calendarId!]: true }))
      }
    }
    setSelectedEventId(event.id, syncUrl)
    openInspector()
  }

  const handleSelectSearchResult = (event: CalendarEvent, visibleDate = event.date) => {
    searchToInspector.current = true
    focusCalendarEvent(event, visibleDate, true)
  }

  const handleSelectSidebarEvent = (event: CalendarEvent) => {
    focusCalendarEvent(event, event.date, false)
  }

  const handleSelectTaskFromSearch = (task: TaskItem) => {
    navigate({ section: 'tasks', search: null })
    setActiveListFilter(task.listId)
    openEditTaskModal(task)
  }

  async function reloadAfterChange() {
    setReloadKey((n) => n + 1)
  }

  async function writeDayLabel(date: string, id: number | null, other?: DayCustomization) {
    const current = personal?.dayLabels.find(d => d.date === date)
    const change = dayLabelChange(date, current, id, other)
    return api<unknown>(change.method, change.path, change.body)
  }

  // '기타' 칸에 적은 이름과 색으로 내 라벨을 새로 만들어요. 답에 든 새 목록을 바로 반영해 창을 닫지 않고도 고를 수 있어요.
  async function handleCreateLabel(value: DayCustomization): Promise<number | string> {
    // 라벨 목록을 바꾸려면 설정과 똑같이 본인 확인이 필요해요. 여기서 확인한 표시는 라벨을 만든 뒤 바로 지워요.
    const verified = hasSettingsProof()
    if (!verified && !await new Promise<boolean>((resolve) => setReauth(() => resolve))) {
      return tr('본인 확인을 해야 라벨을 추가할 수 있어요.')
    }
    const before = new Set(personal?.labels.map((label) => label.id))
    const result = await api<LabelList>('POST', '/api/labels', { name: value.customName, color: value.customColor })
    if (!verified) clearSettingsProof()
    if (!result.ok || result.data === null) return result.message
    const labels = result.data.labels
    // 번호는 늘 커지므로, 처음 보는 라벨 가운데 번호가 가장 큰 것이 방금 만든 라벨이에요.
    const created = labels.filter((label) => !before.has(label.id)).sort((a, b) => b.id - a.id)[0]
    if (!created) return tr('라벨을 확인하지 못했어요. 새로고침한 뒤 다시 확인해 주세요.')
    setPersonal((prev) => prev && { ...prev, labels: labels.map(({ id, name, color }) => ({ id, name, color })) })
    setToastMessage(tr('\'{0}\' 라벨을 추가했어요. 완료 보상은 {1}스푼이에요.', trPreset(created.name), created.spoonReward))
    return created.id
  }

  async function handlePickLabel(categoryId: string, other?: DayCustomization) {
    if (scope !== 'personal' || !personal || busy || categoryId === 'none') return
    const id = Number(categoryId)
    const remove = !other && dayLabelId === categoryId
    if (!Number.isFinite(id) || (id === OTHER_ID && !other && !remove)) return
    setBusy(true)
    try {
      const result = await writeDayLabel(selectedDate, remove ? null : id, other)
      if (!result.ok) setToastMessage(result.message)
      else if (other) setToastMessage(tr('이 날짜에 기타 라벨을 적용했어요.'))
      await reloadAfterChange()
    } finally {
      setBusy(false)
    }
  }

  async function handleSaveEvent(data: Omit<CalendarEvent, 'id'>, existingId?: string, dayLabelPicked = false, other?: DayCustomization, repeat?: RepeatDraft): Promise<boolean | string | null> {
    const series = existingId ? editingSeries : null
    const range = series ? await askScope(series, false, memoNotice(series.schedule, data.notes ?? '', Boolean(data.memoShared))) : null
    if (series && !range) return null
    // 고른 라벨은 이 일정에만 저장하고 날짜 라벨은 바꾸지 않아요. null은 따로 정한 라벨을 뗐다는 뜻이라 번호 0을 보내요.
    const occurrenceLabel = data.occurrenceLabel === null ? { labelId: 0 } : selectedLabel(dayLabelPicked, data.calendarId, other)
    const rule = repeat && { ...repeat, occurrenceLabel }
    setBusy(true)
    setLoadError('')
    const payload = {
      date: data.date, endDate: data.endDate ?? data.date,
      startTime: data.startTime, endTime: data.endTime || null,
      title: data.title, remindMinutes: data.remindMinutes ?? null, privateToMe: Boolean(data.privateToMe),
      memo: data.notes, memoShared: Boolean(data.memoShared), address: data.address ?? '',
      meetingUrl: data.meetingUrl ?? '', eventColor: data.eventColor ?? '',
      ...(!series && !repeat && { occurrenceLabel }),
    }
    if (!existingId) createAttempt.current = pendingRequest(createAttempt.current, { payload, repeat: rule })
    const edit = series && { scope: range, version: series.version, occurrenceLabel, schedule: { ...payload, revision: editingRevision.current } }
    if (edit) seriesAttempt.current = pendingRequest(seriesAttempt.current, edit)
    const result = edit && series
      ? await api<Schedule>('PUT', `/api/calendar/repeat/${series.schedule.id}/edit`, { ...edit, requestId: seriesAttempt.current!.requestId })
      : existingId
      ? await api<Schedule>('PUT', `/api/schedules/range/${Number(existingId.replace(/^s-/, ''))}`, { ...payload, revision: editingRevision.current })
      : repeat ? await api<Schedule>('POST', '/api/schedules/series', {
          schedule: { ...payload, requestId: createAttempt.current!.requestId }, repeat: rule,
        })
      : await api<Schedule>('POST', '/api/schedules/range', {
          ...payload, requestId: createAttempt.current!.requestId, preventDuplicate: !duplicateFrom,
        })
    if (!result.ok || result.data === null) {
      setBusy(false)
      if (result.code === 'DUPLICATE_SCHEDULE') {
        await reloadAfterChange()
        return result.message
      }
      if (result.code === 'SCHEDULE_CHANGED' || result.status === 409) await reloadAfterChange()
      if (series) return result.message || tr('요청을 완료하지 못했습니다.')
      setToastMessage(result.message)
      return false
    }
    const saved = result.data
    createAttempt.current = null
    setBusy(false)
    const displayed = displayEventInZone({ ...data, id: existingId ?? String(saved.id) }, timeZone)
    const savedDate = existingId && eventSliceOnDay(displayed, selectedDate) ? selectedDate : displayed.date
    showSavedEvent(savedDate, !isDesktop)
    setSelectedEventId(scope === 'team' ? `t-${me.id}-${saved.id}` : `s-${saved.id}`)
    if (isDesktop) setDesktopPanelOpen(true)
    if (series) {
      setToastMessage(tr('{0}회 변경했습니다.', range === 'ALL' ? series.count : range === 'FOLLOWING' ? series.following : 1))
    } else if (scope === 'team') {
      setToastMessage(
        existingId ? tr('일정을 저장했어요. 팀 달력에도 반영돼요.') : tr('팀 달력에 함께 보이도록 내 일정으로 추가했어요.')
      )
    } else {
      setToastMessage(repeat ? tr('반복 일정을 추가했어요.') : existingId ? tr('일정을 저장했어요.') : duplicateFrom ? tr('일정 복사본을 저장했어요.') : tr('일정을 추가했어요.'))
    }
    await reloadAfterChange()
    return true
  }

  // 일정을 완료하거나 완료를 취소해요. 스푼은 서버가 한도를 보고 주고, 실제로 받은 개수를 알려 줘요.
  async function handleToggleComplete(event: CalendarEvent) {
    const original = personal?.schedules.find((s) => `s-${s.id}` === event.id)
    if (!original || busy) return
    setBusy(true)
    const completed = !original.completed
    const result = await api<CompletionResult>('PUT', `/api/schedules/${original.id}/completion`, { completed, revision: original.revision })
    setBusy(false)
    if (!result.ok || result.data === null) {
      setToastMessage(result.message)
      if (result.status === 404 || result.code === 'SCHEDULE_CHANGED') await reloadAfterChange()
      return
    }
    const { schedule, grantedSpoons, alreadyRewarded, spoons } = result.data
    setSpoonStatus(spoons)
    setToastMessage(
      !completed ? tr('완료를 취소했어요. 받은 스푼은 그대로예요.')
        : alreadyRewarded ? tr('일정을 완료했어요. 이 일정의 보상은 전에 이미 처리했어요.')
        : grantedSpoons > 0 ? tr('일정을 완료하고 보상 스푼 {0}개를 받았어요.', grantedSpoons)
        : schedule.spoonReward ? tr('일정을 완료했어요. 스푼 한도에 도달해 이번에는 받지 못했어요.')
        : tr('일정을 완료했어요.')
    )
    await reloadAfterChange()
  }

  async function handleDeleteEvent(eventId: string) {
    let id: number | null = null
    if (eventId.startsWith('s-')) {
      id = Number(eventId.replace(/^s-/, ''))
    } else if (scope === 'team') {
      id = myScheduleIdFromEvent(eventId)
      if (id === null) {
        setToastMessage(tr('팀원의 일정은 지울 수 없어요. 내 일정만 지울 수 있어요.'))
        return
      }
    }
    if (id === null || !Number.isFinite(id)) {
      setToastMessage(tr('일정을 찾지 못했어요.'))
      return
    }
    const original = personal?.schedules.find((s) => s.id === id)
    if (!original) {
      setToastMessage(tr('일정을 찾지 못했어요.'))
      return
    }
    if (original.recurring) {
      const token = ++opening.current
      const info = await readSeries(original)
      if (token !== opening.current) return
      if (!info.view) {
        setToastMessage(info.error)
        await reloadAfterChange()
        return
      }
      const choice = await askScope(info.view, true)
      if (!choice) return
      setBusy(true)
      const result = await api<{ affected: number }>('PUT', '/api/calendar/repeat/' + id, {
        requestId: newRequestId(), version: info.view.version, scope: choice, action: 'DELETE',
      })
      setBusy(false)
      if (!result.ok || !result.data) {
        setToastMessage(result.message)
      } else {
        setSelectedEventId(null)
        if (!isDesktop) closePanel('inspector')
        if (result.data.affected === 1) offerTrashUndo(id, original.revision + 1, () => { void reloadAfterChange() }, original)
        else setToastMessage(tr('{0}건을 휴지통으로 옮겼어요. 30일 동안 하나씩 복원할 수 있어요.', result.data.affected))
      }
      await reloadAfterChange()
      return
    }
    const period = original.endDate && original.endDate !== original.date ? tr(' ({0} ~ {1}) 전체', original.date, original.endDate) : ''
    if (!window.confirm(tr('\'{0}\'{1} 일정을 휴지통으로 옮길까요? 30일 동안 복원할 수 있어요.', original.title, period))) return
    setBusy(true)
    const result = await api<null>('DELETE', `/api/schedules/${id}?revision=${original.revision}`)
    setBusy(false)
    if (!result.ok) {
      setToastMessage(result.message)
      if (result.status === 404 || result.code === 'SCHEDULE_CHANGED') await reloadAfterChange()
      return
    }
    setSelectedEventId(null)
    if (!isDesktop) closePanel('inspector')
    offerTrashUndo(id, original.revision + 1, () => { void reloadAfterChange() }, original)
    await reloadAfterChange()
  }

  const addingWalk = useRef(false)
  async function quickAddRecovery() {
    if (addingWalk.current || hasWalk) return
    addingWalk.current = true
    const result = await api<Schedule>('POST', '/api/schedules', {
      date: walkDate,
      startTime: '15:30',
      endTime: '15:50',
      title: tr('20분 리프레시 산책'),
      remindMinutes: null,
      privateToMe: false,
      requestId: newRequestId(),
    })
    addingWalk.current = false
    if (!result.ok) {
      setToastMessage(result.message)
      return
    }
    setToastMessage(timeZone === 'Asia/Seoul' ? tr('오후 3:30에 20분 리프레시 산책을 넣었어요.') : tr('일정을 추가했어요.'))
    await reloadAfterChange()
  }

  const handleSidebarRecovery = () => {
    void quickAddRecovery()
  }

  async function handleAddRestBuffer(targetEvent: CalendarEvent) {
    if (scope === 'team' && myScheduleIdFromEvent(targetEvent.id) === null) {
      setToastMessage(tr('휴식 버퍼는 내 일정에만 붙일 수 있어요.'))
      return
    }
    const rest = restAfter(storedEvent(targetEvent))
    if (!rest) {
      setToastMessage(tr('종료 시각이 정해진 일정 뒤에 휴식을 추가할 수 있어요.'))
      return
    }
    const result = await api<Schedule>('POST', '/api/schedules/range', {
      ...rest,
      title: tr('15분 휴식 버퍼'),
      remindMinutes: null,
      privateToMe: false,
      requestId: newRequestId(),
    })
    if (!result.ok) {
      setToastMessage(result.message)
      return
    }
    setToastMessage(tr('{0} {1}에 15분 휴식 버퍼를 넣었어요.', rest.date, formatTime12h(rest.startTime)))
    await reloadAfterChange()
  }

  const persistTask = (next: TaskItem) => {
    const before = tasks.find((t) => t.id === next.id)
    setTasks((prev) => prev.map((t) => (t.id === next.id ? next : t)))
    void api<ServerTask>('PUT', `/api/tasks/${encodeURIComponent(next.id)}`, toTaskPayload(next)).then((result) => {
      if (!result.ok) {
        if (before) setTasks((prev) => prev.map((t) => (t.id === before.id ? before : t)))
        setToastMessage(result.message)
        return
      }
      if (result.data !== null) {
        const saved = toTaskItem(result.data)
        setTasks((prev) => prev.map((t) => (t.id === saved.id ? saved : t)))
      }
    })
  }

  const createTask = async (task: TaskItem) => {
    const result = await api<ServerTask>('POST', '/api/tasks', toTaskPayload(task))
    if (!result.ok || !result.data) {
      setToastMessage(result.message || tr('응답을 확인하지 못했어요. 잠시 후 다시 시도해 주세요.'))
      return false
    }
    const saved = toTaskItem(result.data)
    setTasks((prev) => [...prev, saved])
    setToastMessage(tr('새 할 일을 추가했어요.'))
    return true
  }

  const handleToggleTask = (taskId: string) => {
    const task = tasks.find((t) => t.id === taskId)
    if (!task) return
    if (!task.completed) {
      persistTask({ ...task, completed: true, archivedAt: Date.now(), archiveReason: 'completed' })
    } else {
      persistTask({ ...task, completed: false, archivedAt: undefined, archiveReason: undefined })
    }
  }

  const handleToggleStar = (taskId: string) => {
    const task = tasks.find((t) => t.id === taskId)
    if (task) persistTask({ ...task, starred: !task.starred })
  }

  const handleToggleSubtask = (taskId: string, subtaskId: string) => {
    const task = tasks.find((t) => t.id === taskId)
    if (!task) return
    persistTask({
      ...task,
      subtasks: task.subtasks.map((st) => (st.id === subtaskId ? { ...st, completed: !st.completed } : st)),
    })
  }

  const handleQuickAddTask = (listId: string, title: string) => {
    const list = taskLists.find((l) => l.id === listId)
    const layer: EnergyLayer =
      list?.color === 'tertiary' ? 'recovery' : list?.color === 'secondary' ? 'collab' : 'focus'
    const spoons = layer === 'recovery' ? -1 : 1.5
    const newTask: TaskItem = {
      id: `task-${newRequestId()}`,
      listId,
      title,
      notes: '',
      dueDate: selectedDate,
      layer,
      spoons,
      completed: false,
      starred: activeListFilter === 'starred',
      subtasks: [],
      createdAt: Date.now(),
    }
    return createTask(newTask)
  }

  const handleSaveTask = (data: Omit<TaskItem, 'id' | 'createdAt'>, existingId?: string) => {
    if (existingId) {
      const current = tasks.find((t) => t.id === existingId)
      if (!current) return
      persistTask({ ...current, ...data })
      setToastMessage(tr('할 일을 수정했어요.'))
    } else {
      const newTask: TaskItem = { ...data, id: `task-${newRequestId()}`, createdAt: Date.now() }
      void createTask(newTask)
    }
  }

  const handleDeleteTask = (taskId: string) => {
    const task = tasks.find((t) => t.id === taskId)
    if (!task) return
    setTasks((prev) => prev.filter((t) => t.id !== taskId))
    void api('DELETE', `/api/tasks/${encodeURIComponent(taskId)}`).then((result) => {
      if (!result.ok && result.status !== 404) {
        setTasks((prev) => [...prev, task])
        setToastMessage(result.message)
      }
    })
    setToastMessage(tr('할 일을 지웠어요.'))
  }

  const handleRestoreTask = (shown: TaskItem) => {
    const task = tasks.find((t) => t.id === shown.id) ?? shown
    const completed = task.archiveReason === 'completed' ? false : task.completed
    persistTask({ ...task, completed, archivedAt: undefined, archiveReason: undefined })
    setToastMessage(tr('보관함에서 복원했어요.'))
  }

  const handleCreateList = (title: string, color: TaskList['color']) => {
    const newList: TaskList = { id: `list-${newRequestId()}`, title, color }
    setTaskLists((prev) => [...prev, newList])
    void api('POST', '/api/tasks/lists', newList).then((result) => {
      if (!result.ok) {
        setTaskLists((prev) => prev.filter((l) => l.id !== newList.id))
        setToastMessage(result.message)
      }
    })
    setToastMessage(tr('"{0}" 목록을 만들었어요.', title))
  }

  const handleDeleteList = (listId: string) => {
    if (taskLists.length <= 1) return
    const removedList = taskLists.find((l) => l.id === listId)
    const removedTasks = tasks.filter((t) => t.listId === listId)
    setTaskLists((prev) => prev.filter((l) => l.id !== listId))
    setTasks((prev) => prev.filter((t) => t.listId !== listId))
    if (activeListFilter === listId) setActiveListFilter('all')
    void api('DELETE', `/api/tasks/lists/${encodeURIComponent(listId)}`).then((result) => {
      if (!result.ok && result.status !== 404 && removedList) {
        setTaskLists((prev) => [...prev, removedList])
        setTasks((prev) => [...prev, ...removedTasks])
        setToastMessage(result.message)
      }
    })
    setToastMessage(tr('목록을 지웠어요.'))
  }

  const openFeaturePanel = (panel: NonNullable<FeaturePanel>) => {
    if (panel === 'settings' || panel === 'recommend' || panel === 'goals') {
      panelOpener.current = panel === 'goals' && (drawerOpen || document.activeElement === document.body)
        ? menuButton.current : document.activeElement as HTMLElement | null
    }
    openPanel(panel)
  }

  const openSettings = () => {
    openPanel('account')
  }
  const closeSettings = () => {
    closePanel('account')
    window.setTimeout(() => {
      document.querySelector<HTMLElement>('header button[aria-label="설정 및 프로필"]')?.focus()
    }, 0)
  }

  const closeFeaturePanel = () => {
    closePanel(panel)
  }

  // '돌아가기'는 바로 앞 화면으로 가지만, 이끼풀과 상점을 오간 뒤에도 이 버튼은 바로 캘린더로 가요.
  const openCalendar = () => {
    closePanel(panel, 'replace')
    navigate({ section: 'calendar' })
  }

  const selectCalendarDate = (iso: string) => {
    navigate({ date: iso }, 'push', false)
    setSelectedEventId(null)
  }
  const openDayPanel = (iso: string) => {
    selectCalendarDate(iso)
    openInspector()
  }
  const calendarProps = {
    dayLabels: visibleDayLabels, showHolidays, selectedDate, events: filteredEvents, tasks: shownTasks, dailyCapacity,
    selectedEventId, onSelectEvent: handleSelectEventAndFocus,
    onOpenEventMenu: canOpenMenu ? openEventMenu : undefined,
  }
  const walkDate = storageDateForWalk(selectedDate, timeZone)
  const hasWalk = scope === 'personal' && storedEvents.some(event => event.date === walkDate &&
    inAllLanguages('20분 리프레시 산책').includes(event.title) && event.startTime === '15:30' && event.endTime === '15:50')
  const timeGridProps = {
    ...calendarProps, onSelectDate: selectCalendarDate, visibleLayers,
    onCreateAtSlot: (iso: string, hour: number) => {
      if (timeZone === 'Asia/Seoul') return openCreateModal(iso, hour)
      const instant = wallInstant(iso, String(hour).padStart(2, '0') + ':00', timeZone)
      if (instant === null) return setToastMessage(tr('시간대 전환으로 이 시각을 정할 수 없어요. 서울 기준으로 직접 입력해 주세요.'))
      const local = zonedClock(instant, 'Asia/Seoul')
      openCreateModal(local.slice(0, 10), Number(local.slice(11, 13)))
    },
    walkAdded: hasWalk, onAcceptSuggestedWalk: quickAddRecovery,
  }
  const period = monthlyNavigation ? tr('달') : viewMode === 'week' ? tr('주') : tr('날')

  const profileInitial = me.nickname.slice(0, 1) || tr('나')

  return (
    <div className="h-screen supports-[height:100dvh]:h-dvh flex flex-col bg-light-surface dark:bg-dark-surface text-light-on-surface dark:text-dark-on-surface overflow-hidden font-body antialiased">
      <TopBar
        activeSection={activeSection}
        onChangeSection={handleChangeSection}
        onHome={handleHome}
        selectedDate={selectedDate}
        viewMode={viewMode}
        onViewModeChange={(mode) => navigate({ section: 'calendar', view: mode })}
        mobileDrawerOpen={drawerOpen}
        featurePanelOpen={featurePanel !== null || settingsOpen || inspectorModal || searchOpen}
        menuButton={menuButton}
        onToggleMenu={handleToggleSidebar}
        menuLabel={menuLabel}
        menuExpanded={sidebarExpanded}
        menuControls={canPinSidebar ? 'planner-sidebar' : 'planner-drawer'}
        onOpenSearch={openSearch}
        onToday={handleToday}
        onJumpDate={jumpDate}
        onPrev={handlePrev}
        onNext={handleNext}
        weeklyTotalLoad={weeklyStats.totalLoad}
        weeklyTotalDrain={weeklyStats.totalDrain}
        weeklyTotalRecovery={weeklyStats.totalRecovery}
        weeklyCapacity={weeklyStats.weeklyCapacity}
        weeklyPercent={weeklyStats.percent}
        weeklyIdealMin={weeklyStats.idealMin}
        weeklyIdealMax={weeklyStats.idealMax}
        weeklyStatusText={weeklyStats.statusText}
        dailyCapacity={dailyCapacity}
        taskCompletedCount={taskCompletedCount}
        taskTotalCount={tasks.length}
        isDark={isDark}
        onToggleTheme={toggleTheme}
        onOpenProfile={() => openPanel('profile')}
        activeMembers={activeMembers}
        onToggleMember={handleToggleMember}
        members={members}
        profileInitial={profileInitial}
        notificationSlot={notificationSlot}
      />

      <div className="flex-1 flex min-h-0 relative" inert={drawerOpen || featurePanel !== null || searchOpen || settingsOpen}>
        <aside
          inert={inspectorModal}
          aria-label={tr('캘린더 및 할 일 사이드바')}
          className={`relative hidden md:flex flex-col shrink-0 bg-light-surface-container-low dark:bg-dark-surface-container-low border-r border-light-outline-variant dark:border-dark-outline-variant overflow-hidden transition-[width] duration-300 ease-[cubic-bezier(0.2,0,0,1)] ${
            sidebarPinned ? 'w-[232px] lg:w-[256px]' : 'w-[56px]'
          }`}
        >
          <div className="relative flex-1 min-h-0 overflow-hidden">
            <div
              inert={sidebarPinned}
              className={`absolute inset-x-0 top-0 bottom-0 flex flex-col items-center gap-2.5 pt-3 pb-2 transition-all ease-[cubic-bezier(0.2,0,0,1)] ${
                sidebarPinned
                  ? 'opacity-0 pointer-events-none -translate-x-2 duration-100'
                  : 'opacity-100 translate-x-0 duration-150 delay-100'
              }`}
            >
              <button
                type="button"
                onClick={() =>
                  activeSection === 'tasks' ? openCreateTaskModal() : openCreateModal(selectedDate, 10)
                }
                aria-label={activeSection === 'tasks' ? tr('새 할 일') : tr('새 일정')}
                title={activeSection === 'tasks' ? tr('새 할 일') : tr('새 일정')}
                className="w-10 h-10 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink shadow-xs hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover hover:scale-105 active:scale-95 flex items-center justify-center transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] cursor-pointer"
              >
                <span className="material-symbols-outlined text-[20px]" aria-hidden="true">
                  {activeSection === 'tasks' ? 'add_task' : 'add'}
                </span>
              </button>

              <button
                type="button"
                onClick={openSearch}
                aria-label={tr('캘린더, 일정 및 할 일 검색')}
                title={tr('검색 (⌘K)')}
                className="w-9 h-9 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high hover:text-light-on-surface dark:hover:text-dark-on-surface flex items-center justify-center transition-colors duration-state-change"
              >
                <span className="material-symbols-outlined text-[19px]" aria-hidden="true">
                  search
                </span>
              </button>

              <div className="w-6 h-px bg-light-outline-variant/50 dark:bg-dark-outline-variant/50 my-0.5" />

              {activeSection === 'tasks' ? (
                <>
                  <button
                    type="button"
                    onClick={() => setActiveListFilter('all')}
                    aria-label={tr('전체 할 일')}
                    aria-pressed={activeListFilter === 'all'}
                    title={tr('전체 할 일')}
                    className={`w-9 h-9 rounded-full flex items-center justify-center transition-colors ${
                      activeListFilter === 'all'
                        ? 'bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink'
                        : 'text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                    }`}
                  >
                    <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                      checklist
                    </span>
                  </button>
                  <button
                    type="button"
                    onClick={() => setActiveListFilter('starred')}
                    aria-label={tr('중요')}
                    aria-pressed={activeListFilter === 'starred'}
                    title={tr('중요')}
                    className={`w-9 h-9 rounded-full flex items-center justify-center transition-colors ${
                      activeListFilter === 'starred'
                        ? 'bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink'
                        : 'text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                    }`}
                  >
                    <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                      star
                    </span>
                  </button>
                </>
              ) : (
                <>
                  {categories.map((cal) => {
                    const active = activeCalendars[cal.id]
                    return (
                      <button
                        key={cal.id}
                        type="button"
                        onClick={() => handleToggleCalendar(cal.id)}
                        aria-label={tr('{0} 라벨 {1}', cal.label, active ? tr('숨기기') : tr('표시'))}
                        aria-pressed={active}
                        title={cal.label}
                        className={`w-9 h-9 rounded-full flex items-center justify-center transition-all duration-state-change ${
                          active
                            ? 'bg-light-surface-container dark:bg-dark-surface-container text-light-on-surface dark:text-dark-on-surface'
                            : 'text-light-on-surface-variant/40 dark:text-dark-on-surface-variant/40 hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                        }`}
                      >
                        <span
                          className={`w-3 h-3 rounded-sm ${cal.swatchClass} ${active ? 'opacity-100' : 'opacity-35'}`}
                          aria-hidden="true"
                        />
                      </button>
                    )
                  })}

                  <button
                    type="button"
                    onClick={handleSidebarRecovery}
                    aria-label={tr('회복 시간 추가')}
                    title={tr('회복 시간 추가')}
                    className="mt-auto mb-2 w-10 h-10 rounded-full bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-tertiary dark:text-dark-tertiary border border-light-outline-variant/60 dark:border-dark-outline-variant/60 hover:bg-light-tertiary dark:hover:bg-dark-tertiary hover:text-light-on-tertiary dark:hover:text-dark-on-tertiary flex items-center justify-center transition-colors duration-state-change"
                  >
                    <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                      spa
                    </span>
                  </button>
                </>
              )}
            </div>

            <div
              id="planner-sidebar"
              inert={!sidebarPinned}
              className={`hidden min-[56rem]:flex w-[232px] lg:w-[256px] h-full px-gutter-md pb-gutter-md pt-3 flex-col overflow-hidden transition-all ease-[cubic-bezier(0.2,0,0,1)] ${
                sidebarPinned
                  ? 'opacity-100 translate-x-0 duration-150 delay-100'
                  : 'opacity-0 -translate-x-4 pointer-events-none duration-100'
              }`}
            >
              <SidebarContent
                activeSection={activeSection}
                onHome={handleHome}
                selectedDate={selectedDate}
                onSelectDate={(date) => navigate({ date }, 'push', false)}
                events={events}
                onSelectEvent={handleSelectSidebarEvent}
                activeCalendars={activeCalendars}
                onToggleCalendar={handleToggleCalendar}
                activeMembers={activeMembers}
                onToggleMember={handleToggleMember}
                onResetMembers={handleResetMembers}
                onCreateEvent={() => openCreateModal(selectedDate, 10)}
                onAddRecoveryTime={handleSidebarRecovery}
                focusCountBeforeThu={focusCountBeforeThu}
                walkAdded={hasWalk}
                tasks={shownTasks}
                taskLists={shownTaskLists}
                activeListFilter={activeListFilter}
                onChangeListFilter={setActiveListFilter}
                onCreateTask={() => openCreateTaskModal()}
                onSelectTask={handleSelectTaskFromSearch}
                showHolidays={showHolidays}
                onToggleHolidays={() => setShowHolidays((prev) => !prev)}
                hideDDay={hideDDay}
                categories={categories}
                members={members}
                calendarScope={scope}
                teamName={team?.name ?? null}
                onChangeScope={handleChangeScope}
                onOpenPanel={openFeaturePanel}
                showMyEvents={showMyEvents}
                showTeamEvents={showTeamEvents}
                myEventCount={myEventCount}
                teamEventCount={teamEventCount}
                onToggleMyEvents={() => setShowMyEvents((prev) => !prev)}
                onToggleTeamEvents={() => setShowTeamEvents((prev) => !prev)}
              />
            </div>
          </div>
        </aside>

        <main inert={inspectorModal} className="flex-1 flex flex-col min-w-0 min-h-0 bg-light-surface-container-lowest dark:bg-dark-surface-container-lowest relative">
          {activeSection === 'calendar' && (
            <div className="flex items-center justify-between lg:justify-end gap-1 px-2 sm:px-3 py-1 border-b border-light-outline-variant/40 dark:border-dark-outline-variant/40">
              <div className="lg:hidden flex items-center gap-1 min-w-0 text-sm">
                <button type="button" aria-label={tr('이전 {0}', period)} onClick={handlePrev} className="md:hidden grid place-items-center size-9 shrink-0 rounded-full hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high">
                  <span className="material-symbols-outlined" aria-hidden="true">chevron_left</span>
                </button>
                <button type="button" onClick={() => openDayPanel(selectedDate)} aria-label={tr('{0} 일정 및 날짜 라벨 열기', formatMonthDay(selectedDate))}
                  className="inline-flex min-h-9 items-center gap-1 px-1 font-semibold whitespace-nowrap rounded-full hover:underline">
                  {formatMonthDay(selectedDate)}
                  <span className="material-symbols-outlined text-[16px]" aria-hidden="true">expand_more</span>
                </button>
                <button type="button" aria-label={tr('다음 {0}', period)} onClick={handleNext} className="md:hidden grid place-items-center size-9 shrink-0 rounded-full hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high">
                  <span className="material-symbols-outlined" aria-hidden="true">chevron_right</span>
                </button>
              </div>
              {scope === 'personal' && <DateRestore selectedDate={selectedDate} onRestored={(date) => {
                openDayPanel(date)
                void reloadAfterChange()
              }} />}
              <button type="button" aria-haspopup="dialog" className="shrink-0 text-sm font-semibold px-2 py-1 max-lg:min-h-9 rounded-full hover:underline" onClick={() => openPanel('tools')}>{tr('일정 도구')}</button>
            </div>
          )}
          {toolsOpen && <CalendarTools initialId={scope === 'personal' && selectedEvent?.id.startsWith('s-') ? Number(selectedEvent.id.slice(2)) : null} schedules={scope === 'personal' && personal?.month === month ? personalMonth?.schedules ?? [] : []} onChanged={reloadAfterChange} onClose={() => closePanel('tools')}/>}
          {(!store || saveError) && (
            <p role="alert" className="px-3 py-1.5 bg-light-error-container dark:bg-dark-error-container text-light-on-error-container dark:text-dark-on-error-container text-sm">
              {saveError || tr('이 기기의 개인 자료를 열 수 없어요. 할 일·고정 메모·보기 설정은 이 창에서만 유지돼요. 기존 기록은 그대로 두었어요.')}
            </p>
          )}
          {loadError !== '' && (
            <div className="absolute top-2 left-1/2 -translate-x-1/2 z-20 px-3 py-1.5 rounded-full bg-light-error-container dark:bg-dark-error-container text-light-on-error-container dark:text-dark-on-error-container font-label text-label-sm shadow-sm">
              {loadError}
            </div>
          )}
          {scope === 'team' && team === null && (
            <div
              className="fixed inset-0 z-50 flex items-start justify-center px-4 pt-[14vh] sm:pt-[18vh] pb-6 overflow-y-auto bg-light-on-surface/40 dark:bg-black/60 backdrop-blur-sm animate-backdrop-enter"
              onClick={dismissTeam}
            >
              <div
                role="dialog"
                aria-modal="true"
                aria-labelledby="no-team-title"
                onClick={(e) => e.stopPropagation()}
                className="relative w-full max-w-md p-gutter-lg rounded-xl border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container-low shadow-2xl text-center flex flex-col items-center gap-4 animate-modal-enter"
              >
                <button
                  type="button"
                  onClick={dismissTeam}
                  aria-label={tr('내 달력으로 돌아가기')}
                  title={tr('내 달력으로 돌아가기')}
                  className="absolute right-3 top-3 inline-flex items-center justify-center w-8 h-8 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high transition-colors"
                >
                  <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                    close
                  </span>
                </button>

                <span className="w-14 h-14 rounded-full bg-light-primary-soft dark:bg-dark-primary-soft text-light-primary dark:text-dark-primary flex items-center justify-center" aria-hidden="true">
                  <span className="material-symbols-outlined material-symbols-filled text-[30px]">
                    groups
                  </span>
                </span>

                <div className="flex flex-col gap-1.5">
                  <h2 id="no-team-title" className="font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface">
                    {tr('아직 팀이 없어요')}
                  </h2>
                  <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                    {tr('팀을 만들거나 초대 코드로 들어가면 팀원의 라벨과 일정을 함께 볼 수 있어요.')}
                  </p>
                </div>

                <button
                  type="button"
                  onClick={() => openPanel('team')}
                  className="w-full px-4 py-2.5 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-md hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover transition-colors"
                >
                  {tr('팀 만들기 / 들어가기')}
                </button>

                <button
                  type="button"
                  onClick={dismissTeam}
                  className="font-label text-label-sm text-light-on-surface-variant dark:text-dark-on-surface-variant hover:text-light-on-surface dark:hover:text-dark-on-surface hover:underline"
                >
                  {tr('돌아가기')}
                </button>
              </div>
            </div>
          )}

          {scope === 'team' && activeSection === 'calendar' && team && (
            <div className="flex items-center justify-between gap-2 px-3 py-1.5 border-b border-light-outline-variant dark:border-dark-outline-variant bg-light-surface dark:bg-dark-surface shrink-0">
              <span className="flex items-center gap-1.5 min-w-0 font-label text-label-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                <span className="material-symbols-outlined text-[16px] text-light-primary dark:text-dark-primary" aria-hidden="true">
                  groups
                </span>
                <span className="truncate">{tr('팀 달력 · {0}', team.name)}</span>
              </span>
              <div className="flex items-center gap-1 shrink-0">
                <button
                  type="button"
                  aria-pressed={showMyEvents}
                  onClick={() => setShowMyEvents((prev) => !prev)}
                  className={`inline-flex items-center gap-1 px-2.5 min-h-[28px] rounded-full border font-label text-label-sm transition-colors ${
                    showMyEvents
                      ? 'bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink border-light-ink dark:border-dark-ink'
                      : 'bg-light-surface-container-lowest dark:bg-dark-surface-container-low text-light-on-surface-variant dark:text-dark-on-surface-variant border-light-outline-variant dark:border-dark-outline-variant'
                  }`}
                >
                  <span className="w-2 h-2 rounded-full bg-light-primary dark:bg-dark-primary" aria-hidden="true" />
                  {tr('내 일정')}
                  <span className="font-mono text-[11px] opacity-80 tabular-nums">{myEventCount}</span>
                </button>
                <button
                  type="button"
                  aria-pressed={showTeamEvents}
                  onClick={() => setShowTeamEvents((prev) => !prev)}
                  className={`inline-flex items-center gap-1 px-2.5 min-h-[28px] rounded-full border font-label text-label-sm transition-colors ${
                    showTeamEvents
                      ? 'bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink border-light-ink dark:border-dark-ink'
                      : 'bg-light-surface-container-lowest dark:bg-dark-surface-container-low text-light-on-surface-variant dark:text-dark-on-surface-variant border-light-outline-variant dark:border-dark-outline-variant'
                  }`}
                >
                  <span className="w-2 h-2 rounded-full bg-light-tertiary dark:bg-dark-tertiary" aria-hidden="true" />
                  {tr('팀원 일정')}
                  <span className="font-mono text-[11px] opacity-80 tabular-nums">{teamEventCount}</span>
                </button>
              </div>
            </div>
          )}

          {activeSection === 'tasks' ? (
            <div key="main-tasks" className="flex-1 flex flex-col min-w-0 min-h-0 animate-view-enter">
              <Suspense fallback={<LoadingScreen />}>
              <TasksView
                taskLists={shownTaskLists}
                tasks={shownTasks}
                activeListFilter={activeListFilter}
                onChangeListFilter={setActiveListFilter}
                onToggleTask={handleToggleTask}
                onToggleStar={handleToggleStar}
                onToggleSubtask={handleToggleSubtask}
                onQuickAddTask={handleQuickAddTask}
                onOpenCreateTask={(listId) => openCreateTaskModal(listId)}
                onEditTask={openEditTaskModal}
                onDeleteTask={handleDeleteTask}
                onRestoreTask={handleRestoreTask}
                onCreateList={handleCreateList}
                onDeleteList={handleDeleteList}
                hideDDay={hideDDay}
                onToggleHideDDay={() => setHideDDay((prev) => !prev)}
              />
              </Suspense>
            </div>
          ) : (
            <div key={viewMode} className="flex-1 flex flex-col min-w-0 min-h-0 animate-view-enter">
              {viewMode === 'month' && (
                <MonthView
                  teamMembers={scope === 'team' ? members : undefined}
                  {...calendarProps}
                  onSelectDate={isDesktop ? selectCalendarDate : openDayPanel}
                  onCreateOnDate={(iso) => openCreateModal(iso, 10)}
                  onOpenScheduleForDate={openDayPanel}
                />
              )}
              <Suspense fallback={<LoadingScreen />}>
              {viewMode === 'agenda' && (
                <AgendaView {...calendarProps} members={members} readOnly={scope === 'team'}
                  onSelectDate={selectCalendarDate}
                  onCreateOnDate={scope === 'personal' ? (iso) => openCreateModal(iso, 10) : undefined} />
              )}
              {viewMode === 'week' && <WeekTimeGrid {...timeGridProps} />}
              {viewMode === 'day' && <MobileDayView {...timeGridProps} />}
              </Suspense>
            </div>
          )}

          <div id="planner-undo-slot" className="shrink-0" />
          <div className={activeSection === 'calendar' ? 'shrink-0 flex items-center gap-2 px-2 py-2 md:px-4 md:py-3' : ''}>
            {activeSection === 'calendar' && (
              <BottomCapacityDock
                selectedDate={selectedDate}
                summary={selectedDaySummary}
                dailyCapacity={dailyCapacity}
                onOpenPanel={openFeaturePanel}
              />
            )}
            <button
              type="button"
              onClick={() => activeSection === 'tasks' ? openCreateTaskModal() : openCreateModal(selectedDate, 10)}
              aria-label={activeSection === 'tasks' ? tr('새 할 일') : tr('새 일정')}
              className={`md:hidden shrink-0 w-12 h-12 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink shadow-lg hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover active:scale-95 transition-transform flex items-center justify-center ${
                activeSection === 'tasks' ? 'fixed right-4 bottom-5 z-20' : ''
              }`}
            >
              <span className="material-symbols-outlined text-[22px]" aria-hidden="true">
                {activeSection === 'tasks' ? 'add_task' : 'add'}
              </span>
            </button>
          </div>
        </main>

        {activeSection === 'calendar' && (
          <InspectorDrawer
            isDesktop={isDesktop}
            desktopHeading={desktopHeading}
            overlayOpen={Boolean(eventPopup || eventModalOpen || scopePrompt || searchOpen || toolsOpen || featurePanel)}
            readOnly={scope === 'team'}
            selectedDate={selectedDate}
            dayEvents={selectedDayEvents}
            daySummary={selectedDaySummary}
            dailyCapacity={dailyCapacity}
            event={isDesktop || rightPanelOpen ? selectedEvent : null}
            rightPanelOpen={rightPanelOpen}
            onToggleRightPanel={(open) => {
              if (!open && fromSearch) setSelectedEventId(null)
              if (isDesktop) setDesktopPanelOpen(open)
              else if (open) openPanel('inspector')
              else closePanel('inspector')
            }}
            onSelectEvent={handleSelectEventAndFocus}
            onOpenEventMenu={canOpenMenu ? openEventMenu : undefined}
            onCreateOnDate={(iso) => openCreateModal(iso, 10)}
            onAddRestBuffer={handleAddRestBuffer}
            onEditEvent={openEditModal}
            onDeleteEvent={handleDeleteEvent}
            onManageRepeat={scope === 'personal' ? () => openPanel('tools') : undefined}
            onToggleComplete={scope === 'personal' ? handleToggleComplete : undefined}
            completing={busy}
            spoonStatus={spoonStatus}
            pinnedMemo={pinnedMemo}
            onSavePinnedMemo={(memo) => {
              setPinnedMemo(memo)
              setToastMessage(memo ? tr('고정 메모를 수정했어요.') : tr('고정 메모를 지웠어요.'))
            }}
            categories={scope === 'personal' ? categories.filter((c) => c.id !== 'none') : []}
            dayLabels={scope === 'personal' ? choices.dayLabels : []}
            dayLabelId={dayLabelId}
            onPickLabel={handlePickLabel}
            onCreateLabel={handleCreateLabel}
            teamDayLabels={teamDayLabels}
          />
        )}
      </div>

      <div
        onClick={() => closePanel('drawer')}
        inert={!drawerOpen}
        id="planner-drawer"
        role="dialog"
        aria-modal="true"
        aria-label={tr('사이드바 메뉴')}
        className={`min-[56rem]:hidden fixed inset-0 z-40 bg-light-on-surface/40 dark:bg-black/60 flex transition-opacity duration-200 ${
          drawerOpen ? 'opacity-100 pointer-events-auto' : 'opacity-0 pointer-events-none'
        }`}
      >
        <aside
          onClick={(e) => e.stopPropagation()}
          aria-label={tr('사이드바 메뉴')}
          className={`w-[290px] md:w-[272px] h-full bg-light-surface-container-low dark:bg-dark-surface-container-low border-r border-light-outline-variant dark:border-dark-outline-variant p-gutter-md flex flex-col gap-gutter-md overflow-hidden transition-transform duration-300 ease-[cubic-bezier(0.2,0,0,1)] ${
            drawerOpen ? 'translate-x-0' : '-translate-x-full'
          }`}
        >
          <SidebarContent
            activeSection={activeSection}
            onHome={handleHome}
            selectedDate={selectedDate}
            onSelectDate={(date) => navigate({ date }, 'push', false)}
            events={events}
            onSelectEvent={handleSelectSidebarEvent}
            activeCalendars={activeCalendars}
            onToggleCalendar={handleToggleCalendar}
            activeMembers={activeMembers}
            onToggleMember={handleToggleMember}
            onResetMembers={handleResetMembers}
            onCreateEvent={() => openCreateModal(selectedDate, 10)}
            onAddRecoveryTime={handleSidebarRecovery}
            focusCountBeforeThu={focusCountBeforeThu}
            walkAdded={hasWalk}
            tasks={shownTasks}
            taskLists={shownTaskLists}
            activeListFilter={activeListFilter}
            onChangeListFilter={setActiveListFilter}
            onCreateTask={() => openCreateTaskModal()}
            onSelectTask={handleSelectTaskFromSearch}
            showHolidays={showHolidays}
            onToggleHolidays={() => setShowHolidays((prev) => !prev)}
            hideDDay={hideDDay}
            categories={categories}
            members={members}
            calendarScope={scope}
            teamName={team?.name ?? null}
            onChangeScope={handleChangeScope}
            onOpenPanel={openFeaturePanel}
            showMyEvents={showMyEvents}
            showTeamEvents={showTeamEvents}
            myEventCount={myEventCount}
            teamEventCount={teamEventCount}
            onToggleMyEvents={() => setShowMyEvents((prev) => !prev)}
            onToggleTeamEvents={() => setShowTeamEvents((prev) => !prev)}
            onCloseDrawer={() => closePanel('drawer')}
            drawerCloseButton={drawerCloseButton}
            isDrawer
          />
        </aside>
      </div>

      <SearchModal
        isOpen={searchOpen}
        activeSection={activeSection}
        calendarScope={scope}
        calendarYear={selectedDate.slice(0, 4)}
        events={edge ? events.filter(ev => ev.date.startsWith(month) || eventSliceOnDay(ev, month + '-01')) : events}
        initialQuery={route.search ?? ''}
        onQueryChange={updateSearchQuery}
        onSelectCurrent={(ev, date) => handleSelectSearchResult(ev, date)}
        teamMembers={team?.members}
        tasks={shownTasks}
        taskLists={shownTaskLists}
        onClose={closeSearch}
        onSelectResult={(hit, resultScope) => {
          searchToInspector.current = true
          navigate({ section: 'calendar', date: hit.matchDate, search: null }, 'push', true, resultScope)
          const id = hit.id === null ? `t-${hit.ownerId}-hidden-${hit.date}-${hit.startTime}-`
            : resultScope === 'team' ? `t-${hit.ownerId}-${hit.id}` : `s-${hit.id}`
          setSelectedEventId(id, true)
          openInspector()
          closePanel('drawer')
        }}
        onSelectTask={handleSelectTaskFromSearch}
        onCreateFromQuery={(q) => {
          navigate({ section: 'calendar', search: null })
          openCreateModal(selectedDate, 10, q)
        }}
        onCreateTaskFromQuery={(q) => {
          navigate({ section: 'tasks', search: null })
          openCreateTaskModal(undefined, q)
        }}
      />

      {popupEvent && eventPopup?.mode === 'menu' && (
        <EventQuickMenu title={popupEvent.title} x={eventPopup.x} y={eventPopup.y}
          onAction={runQuickAction} onClose={closeEventPopup} />
      )}
      {popupEvent && (eventPopup?.mode === 'share' || eventPopup?.mode === 'copyText') && (
        <EventShareDialog event={popupEvent} mode={eventPopup.mode} onClose={closeEventPopup} onNotice={setToastMessage} />
      )}

      {scopePrompt && <ScopeDialog prompt={scopePrompt} onClose={choice => closeOverlay(() => scopePrompt.resolve(choice))} />}
      {eventModalOpen && <Suspense fallback={<LoadingScreen />}>
      <EventModal
        personalSchedules={scope === 'personal' ? personal?.schedules : undefined}
        isRecurring={Boolean(editingSeries)}
        isOpen={eventModalOpen}
        initialEvent={editingEvent}
        duplicateFrom={duplicateFrom}
        defaultDate={modalDefaultDate}
        defaultStartHour={modalDefaultHour}
        defaultTitle={modalDefaultTitle}
        categories={personalCategories}
        dayLabels={choices.dayLabels}
        defaultCalendarId={choices.dayLabels.find(d => d.date === modalDefaultDate)?.labelId.toString() ?? null}
        onClose={() => { closePanel('event'); setDuplicateFrom(null) }}
        onBatchChanged={(message) => {
          if (message) setToastMessage(message)
          void reloadAfterChange()
        }}
        onSave={handleSaveEvent}
        onCreateLabel={handleCreateLabel}
      />
      </Suspense>}

      {reauth && <Suspense fallback={null}>
        <SettingsReauth onCancel={() => { setReauth(null); reauth(false) }} onSuccess={() => { setReauth(null); reauth(true) }} />
      </Suspense>}

      {taskModalOpen && <Suspense fallback={<LoadingScreen />}>
      <TaskModal
        isOpen={taskModalOpen}
        initialTask={editingTask}
        taskLists={shownTaskLists}
        defaultListId={modalDefaultListId}
        defaultDate={selectedDate}
        defaultTitle={modalDefaultTaskTitle}
        onClose={() => closePanel('task')}
        onSave={handleSaveTask}
        onDelete={handleDeleteTask}
        hideDDay={hideDDay}
      />
      </Suspense>}

      {profileOpen && <Suspense fallback={<LoadingScreen />}>
      <ProfileModal
        isOpen={profileOpen}
        onClose={() => closePanel('profile')}
        dailyCapacity={dailyCapacity}
        onChangeDailyCapacity={setDailyCapacity}
        isDark={isDark}
        onToggleTheme={toggleTheme}
        nickname={me.nickname}
        email={me.email}
        teamName={team?.name ?? null}
        categories={categories.filter((c) => c.id !== 'none')}
        onOpenPanel={openFeaturePanel}
        onOpenSettings={openSettings}
        onLogout={onLogout}
      />
      </Suspense>}

      {settingsOpen && (
        <Suspense fallback={<LoadingScreen />}>
          <SettingsPage
            variant="modal"
            initialView="account"
            onMeChange={onMeChange}
            onBack={closeSettings}
            onLogout={onLogout}
            vocaUrl={vocaLink}
          />
        </Suspense>
      )}

      {featurePanel === 'recommend' ? <RouletteDialog onClose={closeFeaturePanel} /> : featurePanel !== null && (
        <div
          className={featurePanel === 'team' ? 'feature-shell feature-shell-wide' : 'feature-shell'}
          role="dialog"
          aria-modal="true"
          aria-label={featurePanel === 'goals' ? tr('목표') : tr('더 보기')}
        >
          <div className="feature-shell-inner">
            <Suspense fallback={<LoadingScreen />}>
            {featurePanel === 'team' && (
              <TeamPage
                meId={me.id}
                showHolidays={showHolidays}
                dailyCapacity={dailyCapacity}
                onBack={closeFeaturePanel}
                onAddEvent={(date) => {
                  setTeamReloadKey(n => n + 1)
                  navigate({ section: 'calendar', date }, 'replace', true, 'team')
                  openCreateModal(date, 10)
                }}
              />
            )}
            {featurePanel === 'goals' && <GoalsPage onBack={closeFeaturePanel} />}
            {featurePanel === 'interview' && <InterviewPage onBack={closeFeaturePanel} />}
            {featurePanel === 'shop' && <ShopPage onBack={closeFeaturePanel} onOpenKokedama={() => openFeaturePanel('kokedama')} onOpenCalendar={openCalendar} onSpoonsChange={setSpoonStatus} />}
            {featurePanel === 'kokedama' && <KokedamaPage onBack={closeFeaturePanel} onOpenShop={() => openFeaturePanel('shop')} onOpenCalendar={openCalendar} />}
            {featurePanel === 'settings' && (
              <SettingsPage
                section={panel === 'settings-account' ? 'account' : panel === 'settings-interview' ? 'interview' : 'menu'}
                onSectionChange={section => {
                  if (section === 'menu') closePanel(panel)
                  else openPanel(section === 'account' ? 'settings-account' : 'settings-interview')
                }}
                onMeChange={onMeChange}
                onBack={closeFeaturePanel}
                onLogout={onLogout}
                vocaUrl={vocaLink}
              />
            )}
            </Suspense>
            {featurePanel === 'team' && (
              <button type="button" className="feature-close" onClick={closeFeaturePanel}>
                {tr('돌아가기')}
              </button>
            )}
          </div>
        </div>
      )}

      {busy && (
        <div className="fixed bottom-4 right-4 z-50 px-3 py-1.5 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-sm shadow-lg">
          {tr('저장 중...')}
        </div>
      )}

      {toastMessage && (
        <div
          role="status"
          aria-live="polite"
          className="fixed top-20 left-1/2 -translate-x-1/2 z-50 px-4 py-2 rounded-full bg-light-inverse-surface dark:bg-dark-inverse-surface text-light-inverse-on-surface dark:text-dark-inverse-on-surface font-label text-label-md shadow-lg pointer-events-none whitespace-nowrap max-w-[calc(100vw-24px)] overflow-hidden text-ellipsis"
        >
          {toastMessage}
        </div>
      )}
    </div>
  )
}

export default PlannerApp

function RouletteDialog({ onClose }: { onClose: () => void }) {
  const dialog = useRef<HTMLDialogElement>(null)
  const closeButton = useRef<HTMLButtonElement>(null)

  useLayoutEffect(() => {
    const el = dialog.current!
    el.showModal()
    closeButton.current?.focus({ preventScroll: true })
    return () => el.close()
  }, [])

  return (
    <dialog
      ref={dialog}
      className="feature-shell rw-shell"
      aria-label={tr('추천 룰렛')}
      aria-modal="true"
      onCancel={event => {
        event.preventDefault()
        onClose()
      }}
      onKeyDown={event => {
        if (event.key !== 'Escape' || event.defaultPrevented) return
        event.preventDefault()
        if (!event.nativeEvent.isComposing) onClose()
      }}
      onClick={event => {
        if (event.target !== event.currentTarget) return
        const rect = event.currentTarget.getBoundingClientRect()
        const { clientX: x, clientY: y } = event
        if (x < rect.left || x >= rect.right || y < rect.top || y >= rect.bottom) onClose()
      }}
    >
      <div className="feature-shell-inner">
        <Suspense fallback={<LoadingScreen />}>
          <RecommendPage />
        </Suspense>
        <button ref={closeButton} type="button" className="feature-close" aria-label={tr('닫기')} onClick={onClose}>
          <svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round">
            <path d="M6 6l12 12M18 6L6 18" />
          </svg>
        </button>
      </div>
    </dialog>
  )
}
