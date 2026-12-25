import { PhotoContext, photoStore } from './calendarPhoto'
import { cancelRewardSettingsJump, requestRewardSettingsJump } from './rewardSettingsJump'
import { Suspense, useCallback, useEffect, useEffectEvent, useLayoutEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { updatePreference } from './settingsPreferences'
import { createCalendarSwipe } from './calendarSwipe'
import { ErrorBoundary } from './ErrorBoundary'
import { flushSync } from 'react-dom'
import { useTeamMemo } from './useTeamMemo'
import { api, type Logout, type User } from './api'
import { addDays } from './dates'
import { usePlannerNavigation } from './usePlannerNavigation'
import { takePlannerAction } from './plannerLocation'
import { useOnlineRetry } from './useOnlineRetry'
import { usePlannerPreferences } from './usePlannerPreferences'
import { useResponsiveLayout } from './useResponsiveLayout'
import { useCalendarData } from './useCalendarData'
import { useCalendarFilters } from './useCalendarFilters'
import { useCalendarView } from './useCalendarView'
import { usePlannerDialogs } from './usePlannerDialogs'
import { useLocalTasks } from './useLocalTasks'
import { usePlannerEvents } from './usePlannerEvents'
import { CALENDAR_PATH } from './plannerRoute'
import { vocaLink } from './vocaLogin'
import { newRequestId } from './requestIds'
import { CalendarTools } from './review/CalendarTools'
import { GoogleCalendarDialog } from './review/GoogleCalendarDialog'
import { confirmDialog } from './ui/confirmDialog'
import type { QuickAction } from './ui/components/EventQuickMenu'
import type { OpenEventMenu } from './ui/components/useEventQuickMenu'
import { copyEventText, eventText } from './ui/utils/eventShare'
import { InspectorDrawer } from './ui/components/InspectorDrawer'
import { TeamMenu } from './ui/components/TeamMenu'
import { rememberedTeam } from './teamChoice'
import { storedEvent, zonedClock } from './ui/utils/calendarTimeZone'
import { BackgroundEditor } from './ui/components/BackgroundEditor'
import DateRestore from './ui/components/DateRestore'
import { LoadingScreen } from './ui/components/LoadingScreen'
import { MonthView } from './ui/components/MonthView'
import { NoTeamDialog } from './ui/components/NoTeamDialog'
import { TopBar } from './ui/components/TopBar'
import { RecallContext, openPlannerStore, initialPlanner, type KeyResponse, type PlannerStore } from './plannerStorage'
import type { TaskAlerts } from './ui/data/taskDeadlines'
import type { CompletionResult, LabelList, SpoonStatus } from './types'
import type { DayCustomization } from './dayLabelChoices'
import type {
  AppSection,
  CalendarEvent,
  TaskItem,
  ViewMode,
} from './ui/types/calendar'
import { VIEW_KEYS } from './ui/data/calendarViews'
import { addMonths, eventSliceOnDay, formatMonthDay, getMonthGridDates, getWeekDates } from './ui/utils/calendarUtils'
import { countedForProgress } from './ui/utils/taskArchive'
import { PlannerDesktopSidebar, PlannerMobileDrawer } from './PlannerSidebar'
import { dailyHealth } from './kokedamaHealth'
import { useSeoulToday } from './ui/components/useSeoulClock'
import { PlannerFeaturePanels, type FeaturePanel } from './PlannerFeaturePanels'
import { PlannerOverlays, type EventPopup } from './PlannerOverlays'
import { MobileDayView, ScheduleView, SpoonPopupKokedama, TasksView, WeekTimeGrid } from './plannerLazy'
import { tr, trPreset } from './i18n'

type CalendarScope = 'personal' | 'team'

const inSettings = (panel: string | null) => panel === 'account' || Boolean(panel?.startsWith('settings'))

// 닫힌 서랍과 팝업도 화면에 남아 있어 inert와 aria-hidden으로 가려낸다. 보기 메뉴는 연 채로 단축키를 쓰므로 뺀다.
const popupOpen = () => [...document.querySelectorAll('[role="dialog"], [role="alertdialog"], [role="menu"], #notification-panel')]
  .some(el => !el.closest('[inert], [aria-hidden="true"], header [role="menu"]'))

type Props = {
  me: User
  onLogout: Logout
  onMeChange: (id: number, fields: Partial<Pick<User, 'nickname' | 'situation' | 'useType'>>) => void
  notificationSlot?: (fallback: TaskAlerts, onUnread: (count: number) => void) => ReactNode
}

function PlannerApp(props: Props) {
  return <LoadPlanner key={props.me.id} {...props} />
}

function LoadPlanner(props: Props) {
  const [store, setStore] = useState<Awaited<ReturnType<typeof openPlannerStore>> | null>()
  const userId = props.me.id
  useLayoutEffect(() => {
    updatePreference('timeZone', props.me.timezone ?? 'Asia/Seoul')
  }, [userId, props.me.timezone])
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

  const photos = useMemo(() => store ? photoStore(store.background) : null, [store])
  if (store === undefined) return <p role="status">{tr('이 기기의 내 할 일과 메모를 여는 중이에요.')}</p>
  return (
    <PhotoContext.Provider value={photos}>
      <RecallContext.Provider value={store?.recall ?? null}>
        <PlannerScreen {...props} store={store} />
      </RecallContext.Provider>
    </PhotoContext.Provider>
  )
}

function PlannerScreen({ me, onLogout, onMeChange, notificationSlot, store }: Props & { store: PlannerStore | null }) {
  const [initial] = useState(() => store?.initial ?? initialPlanner())
  const [toastMessage, setToastMessage] = useState<string | null>(null)
  const [recentLabelIds, setRecentLabelIds] = useState(initial.recentLabelIds)
  const [teamReloadKey, setTeamReloadKey] = useState(0)
  const reloadTeam = useCallback(() => setTeamReloadKey(n => n + 1), [])
  const onlineRetryKey = useOnlineRetry()
  const [taskReloadKey, setTaskReloadKey] = useState(0)
  const reloadTasks = useCallback(() => setTaskReloadKey(n => n + 1), [])
  const [{ id: selectedEventId, fromSearch }, setEventSelection] = useState<{ id: string | null; fromSearch: boolean }>({ id: null, fromSearch: false })
  const setSelectedEventId = (id: string | null, fromSearch = false) => setEventSelection({ id, fromSearch })
  const opening = useRef(0)
  const [eventPopup, setEventPopup] = useState<EventPopup | null>(null)
  const {
    route, scope, panel, navigate, openPanel, closePanel, closeSearch,
    openOverlay, closeOverlay, showSavedEvent, dismissTeam,
  } = usePlannerNavigation(me.id, (prev, next) => {
    opening.current++
    if (prev.panel === 'team') reloadTeam()
    if (inSettings(prev.panel) && !inSettings(next.panel)) reloadAfterSettings()
    if (prev.scope !== next.scope || prev.route.date !== next.route.date || prev.route.section !== next.route.section) {
      setSelectedEventId(null)
    }
    setEventPopup(null)
  })
  const preview = panel === 'background'
  const activeSection = preview ? 'calendar' : route.section
  const viewMode = preview ? 'month' : route.view
  const { date: selectedDate, dayCount } = route
  const [restoreTarget, setRestoreTarget] = useState<HTMLDivElement | null>(null)
  const searchOpen = route.search !== null
  const eventModalOpen = panel === 'event'
  const taskModalOpen = panel === 'task'
  const profileOpen = panel === 'profile'
  const settingsOpen = panel === 'account'
  const toolsOpen = panel === 'tools'
  const googleOpen = panel === 'google'
  const googleButton = useRef<HTMLElement | null>(null)
  const toolsButton = useRef<HTMLButtonElement>(null)
  const toggleTools = () => {
    if (toolsOpen) closePanel('tools')
    else openPanel('tools')
  }
  const featurePanel: FeaturePanel = panel === 'settings-account' || panel === 'settings-interview' ? 'settings'
    : panel === 'settings' || panel === 'goals' || panel === 'team' || panel === 'interview' || panel === 'recommend'
      || panel === 'kokedama' || panel === 'shop' || panel === 'showcase' ? panel : null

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

  const {
    desktopSidebarOpen, setDesktopSidebarOpen, desktopPanelOpen, setDesktopPanelOpen,
    isMobile, isDesktop, canPinSidebar,
  } = useResponsiveLayout()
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

  const {
    isDark, preferences, weekStartsOn, toggleTheme,
    dailyCapacity, setDailyCapacity, showHolidays, setShowHolidays,
    hideDDay, setHideDDay, hideCalendarList, setHideCalendarList,
    todayIso, walkAdded,
  } = usePlannerPreferences(initial, selectedDate)
  const { language, timeZone } = preferences

  const {
    editingRevision, editingSeries, scopePrompt, askScope,
    editingEvent, duplicateFrom, clearDuplicateFrom,
    modalDefaultDate, modalDefaultHour, modalDefaultTitle,
    editingTask, modalDefaultListId, modalDefaultTaskTitle,
    beginCreateEvent, beginEditEvent, beginCreateTask, beginEditTask,
  } = usePlannerDialogs({ openOverlay })

  const {
    saveError, localSavePending,
    pinnedMemo, memoStatus, onSavePinnedMemo, onRetryMemo,
    taskLists, tasks, recoveryMissions, setRecoveryMissions, seenTaskDeadlines, setSeenTaskDeadlines,
    pendingTaskUpload, tasksReady, missingTaskStore,
    activeListFilter, setActiveListFilter,
    taskOrders, setTaskOrders, hideCompleted, setHideCompleted,
    shownTasks, shownTaskLists, taskCompletedCount,
    createTask, handleToggleTask, handleToggleStar, handleToggleSubtask,
    handleQuickAddTask, handleSaveTask, deleteTask, handleDeleteTask, handleRestoreTask,
    handleCreateList, handleDeleteList, handleToggleListShared,
  } = useLocalTasks({
    meId: me.id, initial, store, onlineRetryKey, reloadKey: taskReloadKey, todayIso, language, editingTask,
    preferences: {
      walkAdded, dailyCapacity, showHolidays, isDark, hideDDay, hideCalendarList,
    },
    recentLabelIds,
    panelOpen: activeSection === 'calendar' && rightPanelOpen && !selectedEventId,
    showToast: setToastMessage,
  })

  const {
    visibleLayers, setVisibleLayers,
    calendarChoices, setActiveCalendars, memberChoices,
    showMyEvents, setShowMyEvents, showTeamEvents, setShowTeamEvents,
    handleToggleCalendar, handleToggleMember, handleResetMembers,
  } = useCalendarFilters()

  const month = selectedDate.slice(0, 7)
  const weekDates = useMemo(() => getWeekDates(selectedDate, weekStartsOn), [selectedDate, weekStartsOn])
  const rangeDayCount = viewMode === '2day' ? 2
    : viewMode === '3day' ? 3
    : viewMode === 'days' ? (dayCount ?? 7)
    : 0
  const gridDates = useMemo(() => {
    if (viewMode === 'week') return weekDates
    if (rangeDayCount === 0) return null
    const lastStart = addDays('2999-12-31', 1 - rangeDayCount)
    const first = selectedDate > lastStart ? lastStart : selectedDate
    return Array.from({ length: rangeDayCount }, (_, offset) => addDays(first, offset))
  }, [viewMode, selectedDate, weekDates, rangeDayCount])
  const visibleDates = useMemo(() => viewMode === 'month'
    ? getMonthGridDates(Number(month.slice(0, 4)), Number(month.slice(5)) - 1, weekStartsOn, 6).map(cell => cell.iso)
    : gridDates, [viewMode, month, weekStartsOn, gridDates])
  const {
    personalMonth, setPersonal, sharedMonth, team, teams, setTeams, selectTeam, switching, personal, teamMonth, edges,
    loadError, setLoadError, reload: reloadAfterChange, refreshTeam, reloadKey,
  } = useCalendarData({
    userId: me.id, scope, month, gridDates: visibleDates, timeZone, teamReloadKey, reloadTeam, onlineRetryKey,
    showToast: setToastMessage, onTeamsChanged: reloadTasks,
  })
  // 설정에서 바꾼 라벨과 닉네임이 달력에 바로 보이게 한다.
  function reloadAfterSettings() {
    refreshTeam()
    reloadAfterChange()
  }
  // 팀 관리 화면에서 막 바꾼 팀도 바로 따르도록 기억해 둔 팀을 먼저 본다.
  const currentTeamId = rememberedTeam(me.id) ?? team?.id
  // 창을 좁힌 PC는 터치 화면이어도 실제 키보드를 쓰므로 제목 칸에서 전처럼 Enter로 저장한다.
  const touchKeyboard = isMobile && window.matchMedia('(pointer: coarse)').matches

  const teamMemo = useTeamMemo(me.id, team?.id, scope === 'team' && activeSection === 'calendar' && rightPanelOpen, teams?.map(item => item.id))

  const {
    personalCategories, choices, categories, members,
    activeCalendars, visibleDayLabels, activeMembers,
    events, myEventCount, teamEventCount,
    filteredEvents, selectedDaySummary, selectedDayEvents, selectedEvent,
    dayLabelId, teamDayLabels, walkDate, hasWalk,
  } = useCalendarView({
    me, scope, month, selectedDate, language, timeZone,
    personal, sharedMonth, team, teamMonth,
    visibleLayers, calendarChoices, memberChoices,
    showHolidays, showMyEvents, showTeamEvents,
    rightPanelOpen, fromSearch, selectedEventId, dailyCapacity, tasks,
  })

  // 팀 일정은 모두 '라벨 없음'이라, 끄면 전부 사라지는 이 항목은 팀 달력의 목록에 넣지 않는다.
  const sidebarCategories = scope === 'team' ? categories.filter((c) => c.id !== 'none') : categories

  const revealEvent = (event: Pick<CalendarEvent, 'layer' | 'calendarId'>) => {
    if (!visibleLayers[event.layer]) setVisibleLayers((prev) => ({ ...prev, [event.layer]: true }))
    if (event.calendarId && !activeCalendars[event.calendarId]) {
      setActiveCalendars((prev) => ({ ...prev, [event.calendarId!]: true }))
    }
  }

  const recoveryAvailable = tasksReady && !missingTaskStore
  const {
    busy, openCreateModal, openEditModal, handlePickLabel, handleSaveEvent, handleDeleteEvent,
    quickAddRecovery, handleAddRestBuffer,
  } = usePlannerEvents({
    me, scope, teamId: team?.id, reloadTeam, selectedDate, isDesktop, timeZone, personal, events, choices,
    dayLabelId, hasWalk, walkDate,
    dialogs: {
      editingSeries, editingRevision, duplicateFrom, beginCreateEvent, beginEditEvent, askScope,
    },
    rememberLabel,
    showToast: setToastMessage,
    reloadAfterChange, setLoadError, setSelectedEventId, setDesktopPanelOpen,
    openPanel, closePanel, showSavedEvent,
    revealEvent: scope === 'team' ? () => setShowMyEvents(true) : revealEvent,
  })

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

  useLayoutEffect(() => {
    if (drawerOpen && !wasDrawerOpen.current) {
      drawerCloseButton.current?.focus()
    } else if (!drawerOpen && wasDrawerOpen.current && !googleOpen && !eventModalOpen && !taskModalOpen && !searchOpen && !featurePanel) {
      menuButton.current?.focus()
    }
    wasDrawerOpen.current = drawerOpen
  }, [drawerOpen, googleOpen, eventModalOpen, taskModalOpen, searchOpen, featurePanel])

  useLayoutEffect(() => {
    if (featurePanel || !panelOpener.current) return
    const opener = panelOpener.current
    panelOpener.current = null
    if (opener.isConnected && !opener.closest('[inert]')) opener.focus()
    else menuButton.current?.focus()
  }, [featurePanel])

  const viewMenuCloser = useRef<() => void>(null)
  const handleShortcut = useEffectEvent((e: KeyboardEvent) => {
    if (e.isComposing || e.keyCode === 229) return
    if (featurePanel || toolsOpen || googleOpen || eventPopup || eventModalOpen || taskModalOpen || settingsOpen || document.querySelector('dialog[open]')) return
    if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
      e.preventDefault()
      toggleSearch()
    } else if (e.key === 'Escape' && drawerOpen) {
      closePanel('drawer')
    } else if (e.key === 'Escape' && profileOpen) {
      closePanel('profile')
    } else if (e.key === 'Escape' && searchOpen) {
      closeSearch()
    } else if (e.key === 'Escape' && scope === 'team' && team === null && !panel) {
      dismissTeam()
    } else {
      const view = VIEW_KEYS[e.code]
      if (!view || e.repeat || e.ctrlKey || e.metaKey || e.altKey || e.shiftKey) return
      if (isMobile || activeSection !== 'calendar' || panel || searchOpen || popupOpen()
        || document.activeElement?.closest('input, textarea, select, [contenteditable]')) return
      e.preventDefault()
      viewMenuCloser.current?.()
      navigate({ section: 'calendar', view })
    }
  })
  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => handleShortcut(event)
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [])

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

  const handleChangeSection = (section: AppSection) => {
    navigate({ section })
    if (section === 'tasks') setSelectedEventId(null)
  }

  function rememberLabel(id: number) {
    if (id <= 0) return
    const key = String(id)
    setRecentLabelIds((prev = []) => [key, ...prev.filter(item => item !== key)].slice(0, 3))
  }

  function canLeaveMemos(message: string) {
    if (teamMemo.phase === 'saving' || memoStatus === 'saving' || (memoStatus === 'failed' && localSavePending.current)) {
      setToastMessage(tr('저장 중이에요. 저장이 끝난 뒤 다시 눌러 주세요.'))
      return false
    }
    return !(teamMemo.unsaved || memoStatus === 'failed') || window.confirm(message)
  }

  const beforePasswordChange = () => canLeaveMemos(tr('비밀번호를 바꾸면 로그아웃되어 저장하지 않은 메모가 사라질 수 있어요. 계속할까요?'))

  const handleLogout: Logout = (scope) => {
    // 비밀번호 변경은 요청 전에 확인한다. 성공 후에는 이미 서버에서 로그아웃된 상태다.
    if (scope !== 'password' && !canLeaveMemos(tr('저장하지 않은 변경 사항을 버릴까요?'))) return
    return onLogout(scope)
  }

  const handleChangeScope = (next: CalendarScope) => {
    const changeScope = () => {
      navigate({ section: 'calendar' }, 'push', true, next)
      setSelectedEventId(null)
      if (next === 'team') {
        setShowMyEvents(true)
        setShowTeamEvents(true)
      }
    }

    if (isDesktop && activeSection === 'calendar' && next !== scope &&
        document.startViewTransition && !window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
      document.startViewTransition(() => flushSync(changeScope))
    } else {
      changeScope()
    }
  }

  const handleSelectTeam = (id: number) => {
    setSelectedEventId(null)
    setEventPopup(null)
    handleResetMembers()
    selectTeam(id)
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
      recentLabelIds !== initial.recentLabelIds ||
      hideDDay !== Boolean(initial.hideDDay) || hideCalendarList !== Boolean(initial.hideCalendarList))
    const reloadHome = () => {
      window.history.replaceState(null, '', CALENDAR_PATH)
      window.location.reload()
    }
    if (saveError || onlyInMemory) {
      void confirmDialog({
        message: tr('이 기기에 저장하지 못한 변경 사항이 있어요. 변경 사항을 버리고 홈으로 돌아갈까요?'),
        confirmLabel: tr('버리기'),
        cancelLabel: tr('취소'),
        danger: true,
      }).then((ok) => { if (ok) reloadHome() })
      return
    }
    reloadHome()
  }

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

  const movePeriod = (direction: -1 | 1) => {
    jumpDate(viewMode === 'month' || viewMode === 'schedule'
      ? addMonths(selectedDate, direction)
      : addDays(selectedDate, direction * (gridDates?.length ?? 1)))
  }

  const handleSelectDayCount = (count: number) => {
    const view: ViewMode = count === 1 ? 'day' : count === 2 ? '2day' : count === 3 ? '3day' : 'days'
    navigate({ section: 'calendar', view, ...(view === 'days' ? { dayCount: count } : {}) })
  }

  const [calendarSwipe] = useState(createCalendarSwipe)

  const handleToggleSidebar = () => {
    if (canPinSidebar) setDesktopSidebarOpen((prev) => !prev)
    else if (drawerOpen) closePanel('drawer')
    else openPanel('drawer')
  }

  const shortcutHandled = useRef(false)
  const handlePlannerAction = useEffectEvent(() => {
    const action = takePlannerAction()
    if (action === 'new-event') openCreateModal()
    else if (action === 'team') openPanel('team')
  })
  useEffect(() => {
    if (shortcutHandled.current) return
    shortcutHandled.current = true
    void Promise.resolve().then(handlePlannerAction)
  }, [])

  const canOpenMenu = scope === 'personal' && activeSection === 'calendar' && !busy && !eventModalOpen
    && !featurePanel && !toolsOpen && !googleOpen && !searchOpen && !profileOpen && !settingsOpen && !drawerOpen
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
    if (tasksReady && missingTaskStore) {
      setToastMessage(tr('내 할 일을 확인할 수 없어요. 새로고침한 뒤 다시 시도해 주세요.'))
      return
    }
    const resolved =
      listId ||
      (activeListFilter !== 'all' && activeListFilter !== 'starred'
        ? activeListFilter
        : taskLists[0]?.id || 'list-focus')
    beginCreateTask(resolved, defaultTitle)
    openPanel('task')
  }

  const openEditTaskModal = (task: TaskItem) => {
    beginEditTask(task)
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
    if (!syncUrl || scope !== 'team') revealEvent(event)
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

  const [recommendRecovery, setRecommendRecovery] = useState(false)
  const openFeaturePanel = (panel: NonNullable<FeaturePanel>, options?: { recovery?: boolean }) => {
    if (panel === 'recommend') setRecommendRecovery(Boolean(options?.recovery))
    if (panel === 'settings' || panel === 'recommend' || panel === 'goals') {
      panelOpener.current = panel === 'goals' && (drawerOpen || document.activeElement === document.body)
        ? menuButton.current : document.activeElement as HTMLElement | null
    }
    openPanel(panel)
  }
  const openRecovery = () => {
    if (!recoveryAvailable) {
      setToastMessage(tr('내 할 일을 확인할 수 없어요. 새로고침한 뒤 다시 시도해 주세요.'))
      return
    }
    openFeaturePanel('recommend', { recovery: true })
  }
  // 지난 날짜를 마감일로 넣으면 다음에 열 때 바로 보관함으로 넘어간다.
  const recoveryDate = selectedDate < todayIso ? todayIso : selectedDate
  const addRecoveryTask = (title: string, spoons: number) => createTask({
    id: `task-${newRequestId()}`,
    listId: taskLists.find(list => list.color === 'tertiary')?.id ?? taskLists[0]?.id ?? 'list-care',
    title, spoons, dueDate: recoveryDate, layer: 'recovery', notes: '',
    completed: false, starred: false, subtasks: [], createdAt: Date.now(),
  })

  // 이끼풀·상점·진열장의 캘린더 버튼과 돌아가기는 오간 기록에 관계없이 달력으로 바로 이동한다.
  const openCalendar = () => {
    closePanel(panel, 'replace')
    navigate({ section: 'calendar' })
  }

  const [unreadAlerts, setUnreadAlerts] = useState(0)
  const bell = notificationSlot?.({
    userId: me.id, tasks, seen: seenTaskDeadlines, markSeen: setSeenTaskDeadlines,
  }, setUnreadAlerts)
  const rewardDate = useSeoulToday()
  const [spoonStatus, setSpoonStatus] = useState<SpoonStatus | null>(null)
  const health = dailyHealth(spoonStatus?.growth)
  const statusVersion = useRef(0)
  function acceptStatus(status: SpoonStatus) {
    statusVersion.current++
    setSpoonStatus(status)
  }
  useEffect(() => {
    let cancelled = false
    async function refresh() {
      const version = ++statusVersion.current
      const current = () => !cancelled && version === statusVersion.current
      let result = await api<SpoonStatus>('GET', '/api/spoons', undefined, { background: true })
      if (current() && result.ok && result.data?.enrolled === false) {
        result = await api<SpoonStatus>('POST', '/api/spoons/start', undefined, { background: true })
      }
      if (current() && result.ok) setSpoonStatus(result.data)
    }
    refresh()
    // 열린 화면에서도 일정 종료 시각을 반영한다.
    const timer = window.setInterval(() => {
      if (!document.hidden) refresh()
    }, 60_000)
    document.addEventListener('visibilitychange', refresh)
    return () => {
      cancelled = true
      window.clearInterval(timer)
      document.removeEventListener('visibilitychange', refresh)
    }
  }, [me.id, rewardDate, reloadKey, teamReloadKey, onlineRetryKey])

  async function handleCreateLabel(value: DayCustomization): Promise<number | string> {
    const before = new Set(personal?.labels.map((label) => label.id))
    const result = await api<LabelList>('POST', '/api/labels', { name: value.customName, color: value.customColor })
    if (!result.ok || result.data === null) return result.message
    const labels = result.data.labels
    // 응답에 전체 목록이 오므로 새로 보이는 ID 중 가장 큰 값을 방금 만든 라벨로 간주한다.
    const created = labels.filter((label) => !before.has(label.id)).sort((a, b) => b.id - a.id)[0]
    if (!created) return tr('라벨을 확인하지 못했어요. 새로고침한 뒤 다시 확인해 주세요.')
    setPersonal((prev) => prev && { ...prev, labels: labels.map(({ id, name, color }) => ({ id, name, color })) })
    setToastMessage(tr('\'{0}\' 라벨을 추가했어요. 활동 점수는 {1}점이에요.', trPreset(created.name), created.spoonReward))
    return created.id
  }

  const [completing, setCompleting] = useState(false)
  async function handleToggleComplete(event: CalendarEvent) {
    const original = personal?.schedules.find((s) => `s-${s.id}` === event.id)
    if (!original || completing) return
    setCompleting(true)
    const completed = !original.completed
    const result = await api<CompletionResult>('PUT', `/api/schedules/${original.id}/completion`, { completed, revision: original.revision })
    setCompleting(false)
    if (!result.ok || result.data === null) {
      setToastMessage(result.message)
      if (result.status === 404 || result.code === 'SCHEDULE_CHANGED') reloadAfterChange()
      return
    }
    const { grantedSpoons, alreadyRewarded, spoons } = result.data
    acceptStatus(spoons)
    setToastMessage(
      !completed ? tr('완료를 취소했어요. 기록한 활동은 그대로예요.')
        : alreadyRewarded ? tr('이미 활동 점수를 기록한 일정이에요.')
        : grantedSpoons > 0 ? tr('오늘 활동에 {0}점을 더했어요.', grantedSpoons)
        : tr('일정을 완료했어요.')
    )
    reloadAfterChange()
  }

  const openSettings = () => {
    openPanel('account')
  }
  const closeSettings = () => {
    cancelRewardSettingsJump()
    closePanel('account')
    window.setTimeout(() => {
      document.querySelector<HTMLElement>(`header button[aria-label="${tr('설정 및 프로필')}"]`)?.focus()
    }, 0)
  }

  const closeFeaturePanel = () => {
    closePanel(panel)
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
    dayLabels: visibleDayLabels, showHolidays, selectedDate, events: filteredEvents, tasks: scope === 'team' ? [] : shownTasks, dailyCapacity,
    selectedEventId, onSelectEvent: handleSelectEventAndFocus,
    onOpenEventMenu: canOpenMenu ? openEventMenu : undefined,
  }
  const timeGridProps = {
    ...calendarProps, onSelectDate: selectCalendarDate, visibleLayers,
    onCreateAtSlot: (iso: string, hour: number) => openCreateModal(iso, hour),
    walkAdded: scope === 'team' || hasWalk, onAcceptSuggestedWalk: quickAddRecovery,
  }

  const sidebarOptions = {
    activeSection,
    selectedDate,
    activeCalendars,
    onToggleCalendar: handleToggleCalendar,
    activeMembers,
    onToggleMember: handleToggleMember,
    onResetMembers: handleResetMembers,
    tasks: shownTasks,
    taskLists: shownTaskLists,
    activeListFilter,
    onChangeListFilter: setActiveListFilter,
    showHolidays,
    onToggleHolidays: () => setShowHolidays((prev) => !prev),
    onOpenGoogleCalendar: (opener: HTMLElement) => {
      googleButton.current = drawerOpen ? menuButton.current : opener
      openPanel('google')
    },
    showCalendarList: !hideCalendarList,
    onToggleCalendarList: () => setHideCalendarList(prev => !prev),
    hideDDay,
    categories: sidebarCategories,
    members,
    calendarScope: scope,
    showMyEvents,
    showTeamEvents,
    myEventCount,
    teamEventCount,
    onToggleMyEvents: () => setShowMyEvents((prev) => !prev),
    onToggleTeamEvents: () => setShowTeamEvents((prev) => !prev),
  }
  const profileInitial = me.nickname.slice(0, 1) || tr('나')
  const teamCalendar = activeSection === 'calendar' && scope === 'team' && team
  // 팀이 여럿이면 이름으로 구분하므로 좁은 화면에서는 이름만 보인다.
  const onlyTeamName = isMobile && (teams?.length ?? 0) > 1
  const teamCalendarName = teamCalendar && <>
    <span className="material-symbols-outlined text-[16px] text-light-primary dark:text-dark-primary" aria-hidden="true">
      groups
    </span>
    <span className="truncate">{onlyTeamName ? team.name : tr('팀 달력 · {0}', team.name)}</span>
  </>
  const teamCalendarTitle = teamCalendar && (
    <span className="flex items-center gap-1.5 min-w-0 font-label text-label-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
      {teams && teams.length > 1 ? (
        <TeamMenu
          teams={teams}
          currentId={team.id}
          onSelect={handleSelectTeam}
          busy={switching}
          buttonLabel={onlyTeamName ? tr('팀 달력 · {0}', team.name) : undefined}
          button={<>
            {teamCalendarName}
            <span className="material-symbols-outlined text-[18px]" aria-hidden="true">expand_more</span>
          </>}
          buttonClass={`-ml-1.5 inline-flex min-w-0 min-h-9 items-center gap-1.5 rounded-full px-2 transition-colors hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high ${switching ? 'opacity-60' : ''}`}
          actions={[{
            icon: 'group_add', label: tr('팀 관리'), onClick: () => openFeaturePanel('team'),
          }]}
        />
      ) : teamCalendarName}
    </span>
  )
  const teamCalendarToggles = teamCalendar && (
    <>
      <button
        type="button"
        aria-pressed={showMyEvents}
        onClick={() => setShowMyEvents((prev) => !prev)}
        className={`inline-flex items-center gap-1 px-2.5 min-h-[28px] rounded-full border font-label text-label-sm transition-colors ${
          showMyEvents
            ? 'bg-light-primary/10 dark:bg-dark-primary/15 text-light-primary dark:text-dark-primary border-light-primary/45 dark:border-dark-primary/50 font-semibold'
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
            ? 'bg-light-tertiary/10 dark:bg-dark-tertiary/15 text-light-tertiary dark:text-dark-tertiary border-light-tertiary/45 dark:border-dark-tertiary/50 font-semibold'
            : 'bg-light-surface-container-lowest dark:bg-dark-surface-container-low text-light-on-surface-variant dark:text-dark-on-surface-variant border-light-outline-variant dark:border-dark-outline-variant'
        }`}
      >
        <span className="w-2 h-2 rounded-full bg-light-tertiary dark:bg-dark-tertiary" aria-hidden="true" />
        {tr('팀원 일정')}
        <span className="font-mono text-[11px] opacity-80 tabular-nums">{teamEventCount}</span>
      </button>
    </>
  )

  const dateRestore = activeSection === 'calendar' && scope === 'personal' && <DateRestore mobile={isMobile} target={restoreTarget} selectedDate={selectedDate} onRestored={date => {
    if (toolsOpen) closePanel('tools')
    else openDayPanel(date)
    void reloadAfterChange()
  }} />
  return (
    <div className="planner-viewport h-screen supports-[height:100dvh]:h-dvh flex flex-col bg-light-surface dark:bg-dark-surface text-light-on-surface dark:text-dark-on-surface overflow-hidden font-body antialiased">
      {preview && <BackgroundEditor onDone={() => closePanel('background')} />}
      {dateRestore}
      <TopBar
        activeSection={activeSection}
        onChangeSection={handleChangeSection}
        onHome={handleHome}
        selectedDate={selectedDate}
        viewMode={viewMode}
        dayCount={dayCount}
        onViewModeChange={(mode) => navigate({ section: 'calendar', view: mode })}
        viewMenuCloser={viewMenuCloser}
        onDayCountChange={handleSelectDayCount}
        mobileDrawerOpen={drawerOpen}
        mobileCalendar={isMobile ? { showHolidays, overlay: { open: openOverlay, close: closeOverlay }, tools: <button type="button" ref={toolsButton} aria-label={tr('일정 도구')} aria-haspopup="dialog" aria-expanded={toolsOpen} onClick={toggleTools}
          className="inline-flex size-11 items-center justify-center rounded-full hover:bg-current/10">
          <span aria-hidden="true" className="material-symbols-outlined text-[22px]">tune</span>
        </button> } : undefined}
        featurePanelOpen={featurePanel !== null || settingsOpen || inspectorModal || searchOpen}
        menuButton={menuButton}
        onToggleMenu={handleToggleSidebar}
        menuLabel={menuLabel}
        menuExpanded={sidebarExpanded}
        menuControls={canPinSidebar ? 'planner-sidebar' : 'planner-drawer'}
        onOpenSearch={openSearch}
        onToday={handleToday}
        onJumpDate={jumpDate}
        onPrev={() => movePeriod(-1)}
        onNext={() => movePeriod(1)}
        growth={spoonStatus?.growth}
        taskCompletedCount={taskCompletedCount}
        taskTotalCount={countedForProgress(tasks).length}
        isDark={isDark}
        onToggleTheme={toggleTheme}
        onOpenProfile={() => openPanel('profile')}
        activeMembers={activeMembers}
        onToggleMember={handleToggleMember}
        members={members}
        profileInitial={profileInitial}
        calendarScope={scope}
        spoonPopupSlot={(close) => (
          <Suspense fallback={null}>
            <SpoonPopupKokedama
              key={rewardDate}
              health={health}
              status={spoonStatus}
              onChange={acceptStatus}
              onOpen={(target) => { openFeaturePanel(target); close() }}
              onOpenRewardSettings={() => { requestRewardSettingsJump(); openPanel('settings'); close() }}
            />
          </Suspense>
        )}
        notificationSlot={isMobile ? undefined : bell}
        menuAlert={isMobile ? unreadAlerts : 0}
      />

      <div className="flex-1 flex min-h-0 relative" inert={drawerOpen || featurePanel !== null || searchOpen || settingsOpen}>
        <PlannerDesktopSidebar
          inert={inspectorModal}
          activeSection={activeSection}
          sidebarPinned={sidebarPinned}
          activeCalendars={activeCalendars}
          categories={sidebarCategories}
          activeListFilter={activeListFilter}
          onChangeListFilter={setActiveListFilter}
          onToggleCalendar={handleToggleCalendar}
          onOpenCreate={() => activeSection === 'tasks' ? openCreateTaskModal() : openCreateModal(selectedDate, 10)}
          onOpenSearch={openSearch}
          onOpenRecovery={openRecovery}
          sidebarOptions={sidebarOptions}
          onHome={handleHome}
          onSelectDate={(date) => navigate({ date }, 'push', false)}
          events={events}
          onSelectEvent={handleSelectSidebarEvent}
          onCreateEvent={() => openCreateModal(selectedDate, 10)}
          onCreateTask={() => openCreateTaskModal()}
          onSelectTask={handleSelectTaskFromSearch}
          teamName={team?.name ?? null}
          onChangeScope={handleChangeScope}
          onOpenPanel={openFeaturePanel}
        />

        <main inert={inspectorModal} className="flex-1 flex flex-col min-w-0 min-h-0 bg-light-surface-container-lowest dark:bg-dark-surface-container-lowest relative">
          {activeSection === 'calendar' && (
            <div className="hidden md:flex shrink-0 items-center justify-between gap-2 px-3 py-1 border-b border-light-outline-variant/40 dark:border-dark-outline-variant/40">
              <div className="flex items-center gap-1 min-w-0">
                {!isMobile && teamCalendarTitle}
                {!teamCalendar && (
                  <>
                    <div className="lg:hidden flex items-center gap-1 min-w-0 text-sm">
                      <button type="button" onClick={() => openDayPanel(selectedDate)} aria-label={tr('{0} 일정 및 날짜 라벨 열기', formatMonthDay(selectedDate))}
                        className="inline-flex min-w-0 min-h-9 items-center gap-1 px-1 font-semibold whitespace-nowrap rounded-full hover:underline">
                        <span className="truncate">{formatMonthDay(selectedDate)}</span>
                        <span className="material-symbols-outlined text-[16px]" aria-hidden="true">expand_more</span>
                      </button>
                    </div>
                    <span className="hidden lg:flex items-center gap-1.5 font-label text-label-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                      <span className="material-symbols-outlined text-[16px] text-light-primary dark:text-dark-primary" aria-hidden="true">person</span>
                      {tr('내 달력')}
                    </span>
                  </>
                )}
              </div>
              {/* 삭제 알림 자리. 달력 밖의 빈칸이라 알림이 떠도 달력이 밀리거나 가려지지 않는다. */}
              {!isMobile && <div id="planner-undo-slot" className="planner-undo-row relative z-20 self-stretch flex-1 min-w-0 flex items-center justify-center" />}
              <div className="flex items-center gap-1 shrink-0">
                {!isMobile && teamCalendarToggles}
                {!isMobile && teamCalendar && (
                  <span className="mx-1 h-4 w-px bg-light-outline-variant dark:bg-dark-outline-variant" aria-hidden="true" />
                )}
                <button ref={isMobile ? undefined : toolsButton} aria-label={tr('일정 도구')} type="button" aria-haspopup="dialog" aria-expanded={toolsOpen} onClick={toggleTools}
                  className={`shrink-0 inline-flex items-center gap-1.5 min-h-9 px-3 rounded-md border text-sm font-semibold transition-colors duration-state-change ${
                    toolsOpen
                      ? 'border-light-ink dark:border-dark-ink bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink'
                      : 'border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container-lowest text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                  }`}>
                  <span className="material-symbols-outlined text-[18px]" aria-hidden="true">tune</span>
                  {tr('일정 도구')}
                </button>
              </div>
            </div>
          )}
          {toolsOpen && (
            <ErrorBoundary scope="calendar-tools" resetKey={toolsOpen} overlay>
              <CalendarTools teams={teams} teamId={team?.id} restoreTarget={scope === 'personal' ? setRestoreTarget : undefined} initialId={scope === 'personal' && selectedEvent?.id.startsWith('s-') ? Number(selectedEvent.id.slice(2)) : null} schedules={personalMonth?.month === month ? personalMonth.schedules ?? [] : []} onChanged={reloadAfterChange} onClose={() => closePanel('tools')} anchorRef={toolsButton}/>
            </ErrorBoundary>
          )}
          {googleOpen && (
            <ErrorBoundary scope="google-calendar" resetKey={googleOpen} overlay>
              <GoogleCalendarDialog anchorRef={googleButton} onChanged={reloadAfterChange} onClose={() => closePanel('google')} />
            </ErrorBoundary>
          )}
          {activeSection === 'tasks' && tasksReady && missingTaskStore ? (
            <p role="alert" className="px-3 py-1.5 bg-light-error-container dark:bg-dark-error-container text-light-on-error-container dark:text-dark-on-error-container text-sm">
              {tr('기존 할 일을 확인할 때까지 새 목록을 만들 수 없어요. 새로고침한 뒤 다시 시도해 주세요.')}
            </p>
          ) : (!store || saveError) && (
            <p role="alert" className="px-3 py-1.5 bg-light-error-container dark:bg-dark-error-container text-light-on-error-container dark:text-dark-on-error-container text-sm">
              {saveError || tr('이 기기의 개인 자료를 열 수 없어요. 할 일·고정 메모·보기 설정은 이 창에서만 유지돼요. 기존 기록은 그대로 두었어요.')}
            </p>
          )}
          {tasksReady && pendingTaskUpload && !saveError && (
            <p role="status" className="px-3 py-1.5 text-sm">
              {tr('할 일을 서버에 다 옮기지 못해 이 기기의 목록을 표시해요. 새로고침하면 이어서 옮겨요.')}
            </p>
          )}
          {loadError !== '' && (
            <div className="absolute top-2 left-1/2 -translate-x-1/2 z-20 px-3 py-1.5 rounded-full bg-light-error-container dark:bg-dark-error-container text-light-on-error-container dark:text-dark-on-error-container font-label text-label-sm shadow-sm">
              {loadError}
            </div>
          )}
          {scope === 'team' && team === null && (
            <NoTeamDialog onDismiss={dismissTeam} onCreateTeam={() => openPanel('team')} />
          )}

          {isMobile && teamCalendar && (
            <div className="flex md:hidden flex-wrap [&>span]:grow [&>span]:basis-24 items-center justify-between gap-x-2 gap-y-1 px-3 py-1.5 border-b border-light-outline-variant dark:border-dark-outline-variant bg-light-surface dark:bg-dark-surface shrink-0">
              {teamCalendarTitle}
              <div className="flex items-center gap-1 shrink-0">
                {teamCalendarToggles}
              </div>
            </div>
          )}

          {activeSection === 'tasks' ? (
            <ErrorBoundary scope="tasks" resetKey={activeSection}>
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
                  onOpenCreateTask={openCreateTaskModal}
                  onEditTask={openEditTaskModal}
                  onDeleteTask={handleDeleteTask}
                  onRestoreTask={handleRestoreTask}
                  onCreateList={tasksReady && !missingTaskStore ? handleCreateList : undefined}
                  onDeleteList={handleDeleteList}
                  onToggleListShared={handleToggleListShared}
                  teams={teams}
                  hideDDay={hideDDay}
                  onToggleHideDDay={() => setHideDDay((prev) => !prev)}
                  orders={taskOrders}
                  onChangeOrder={(listId, order) => setTaskOrders((prev) => ({ ...prev, [listId]: order }))}
                  hideCompleted={hideCompleted}
                  onToggleHideCompleted={() => setHideCompleted((prev) => !prev)}
                />
                </Suspense>
              </div>
            </ErrorBoundary>
          ) : (
            <ErrorBoundary scope="calendar" resetKey={`${viewMode}:${dayCount ?? ''}:${selectedDate}:${scope}`}>
              <div key={`${viewMode}:${dayCount ?? ''}`} {...calendarSwipe(movePeriod)}
                className="lg:[view-transition-name:calendar-grid] flex-1 flex flex-col min-w-0 min-h-0 animate-view-enter">
                {viewMode === 'month' && (
                  <MonthView
                    floatingAdd
                    flushBottom
                    onEditTask={task => {
                      if (task.dueDate && task.dueDate !== selectedDate) selectCalendarDate(task.dueDate)
                      openEditTaskModal(task)
                    }}
                    onToggleTask={handleToggleTask}
                    teamMembers={scope === 'team' ? members : undefined}
                    {...calendarProps}
                    createOnClick={isDesktop && scope === 'personal'}
                    onSelectDate={isDesktop ? selectCalendarDate : openDayPanel}
                    onCreateOnDate={(iso) => openCreateModal(iso, 10)}
                    onOpenScheduleForDate={openDayPanel}
                  />
                )}
                <Suspense fallback={<LoadingScreen />}>
                {viewMode === 'schedule' && (
                  <ScheduleView {...calendarProps} members={members} readOnly={scope === 'team'}
                    onSelectDate={selectCalendarDate}
                    onCreateOnDate={scope === 'personal' ? (iso) => openCreateModal(iso, 10) : undefined} />
                )}
                {gridDates && <WeekTimeGrid {...timeGridProps} dates={gridDates} />}
                {viewMode === 'day' && <MobileDayView {...timeGridProps} onSelectDate={openDayPanel} />}
                </Suspense>
              </div>
            </ErrorBoundary>
          )}

          {isMobile && <div id="planner-undo-slot" className="shrink-0" />}
          <button
            type="button"
            onClick={() => activeSection === 'tasks' ? openCreateTaskModal() : openCreateModal(selectedDate, 10)}
            aria-label={activeSection === 'tasks' ? tr('새 할 일') : tr('새 일정')}
            className={`md:hidden fixed right-[calc(1rem+env(safe-area-inset-right))] z-20 shrink-0 w-12 h-12 rounded-full planner-create-action shadow-lg active:scale-95 transition-transform flex items-center justify-center [main:has([data-quick-add])_&]:hidden ${
              activeSection === 'tasks'
                ? 'bottom-[calc(1.25rem+env(safe-area-inset-bottom))]'
                : 'bottom-[calc(1rem+env(safe-area-inset-bottom))]'
            }`}
          >
            <span className="material-symbols-outlined text-[22px]" aria-hidden="true">
              {activeSection === 'tasks' ? 'add_task' : 'add'}
            </span>
          </button>
        </main>

        {activeSection === 'calendar' && (
          <ErrorBoundary scope="inspector" resetKey={activeSection} overlay>
          <InspectorDrawer
            isDesktop={isDesktop}
            desktopHeading={desktopHeading}
            overlayOpen={Boolean(eventPopup || eventModalOpen || taskModalOpen || scopePrompt || searchOpen || toolsOpen || googleOpen || featurePanel)}
            readOnly={scope === 'team'}
            selectedDate={selectedDate}
            dayEvents={selectedDayEvents}
            tasks={shownTasks}
            onEditTask={openEditTaskModal}
            onToggleTask={handleToggleTask}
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
            completing={busy || completing}
            spoonStatus={spoonStatus}
            {...(scope === 'team'
              ? { teamMemo, pinnedMemo: teamMemo.text, onSavePinnedMemo: teamMemo.edit }
              : { pinnedMemo, onSavePinnedMemo, memoStatus, onRetryMemo: store ? onRetryMemo : undefined })}
            categories={scope === 'personal' ? categories.filter((c) => c.id !== 'none') : []}
            dayLabels={scope === 'personal' ? choices.dayLabels : []}
            dayLabelId={dayLabelId}
            recentLabelIds={recentLabelIds}
            onPickLabel={handlePickLabel}
            onCreateLabel={handleCreateLabel}
            teamDayLabels={teamDayLabels}
          />
          </ErrorBoundary>
        )}
      </div>

      <PlannerMobileDrawer
        drawerOpen={drawerOpen}
        onCloseDrawer={() => closePanel('drawer')}
        drawerCloseButton={drawerCloseButton}
        sidebarOptions={sidebarOptions}
        onHome={handleHome}
        onSelectDate={(date, lunar) => {
          navigate({ date }, 'push', false)
          if (lunar) setToastMessage(lunar)
        }}
        events={events}
        onSelectEvent={handleSelectSidebarEvent}
        onCreateEvent={() => openCreateModal(selectedDate, 10)}
        onCreateTask={() => openCreateTaskModal()}
        onSelectTask={handleSelectTaskFromSearch}
        teamName={team?.name ?? null}
        onChangeScope={handleChangeScope}
        onOpenPanel={openFeaturePanel}
        mobileNavigation={isMobile ? {
          nickname: me.nickname,
          notifications: bell,
          openProfile: () => openPanel('profile'),
          viewMode,
          selectView: view => navigate({ section: 'calendar', view }),
        } : undefined}
        onSelectTasks={() => handleChangeSection('tasks')}
      />

      <PlannerOverlays
        search={{
          isOpen: searchOpen,
          mobile: isMobile,
          activeSection,
          calendarScope: scope,
          calendarYear: selectedDate.slice(0, 4),
          events: edges.length > 0 ? events.filter(ev => ev.date.startsWith(month) || eventSliceOnDay(ev, month + '-01')) : events,
          initialQuery: route.search ?? '',
          onQueryChange: updateSearchQuery,
          onSelectCurrent: (ev, date) => handleSelectSearchResult(ev, date),
          teamMembers: team?.members,
          teamId: team?.id,
          tasks: shownTasks,
          taskLists: shownTaskLists,
          onClose: closeSearch,
          onSelectResult: (hit, resultScope) => {
            searchToInspector.current = true
            navigate({ section: 'calendar', date: hit.matchDate, search: null }, 'push', true, resultScope)
            const id = hit.id === null ? `t-${hit.ownerId}-hidden-${hit.date}-${hit.startTime}-`
              : resultScope === 'team' ? `t-${hit.ownerId}-${hit.id}` : `s-${hit.id}`
            setSelectedEventId(id, true)
            openInspector()
            closePanel('drawer')
          },
          onSelectTask: handleSelectTaskFromSearch,
          onCreateFromQuery: (q) => {
            navigate({ section: 'calendar', search: null })
            openCreateModal(selectedDate, 10, q)
          },
          onCreateTaskFromQuery: (q) => {
            navigate({ section: 'tasks', search: null })
            openCreateTaskModal(undefined, q)
          },
        }}
        eventPopup={eventPopup}
        popupEvent={popupEvent}
        onQuickAction={runQuickAction}
        onCloseEventPopup={closeEventPopup}
        onNotice={setToastMessage}
        scopePrompt={scopePrompt}
        onScopeClose={(choice) => closeOverlay(() => scopePrompt?.resolve(choice))}
        allowTaskCreation={scope === 'personal' && tasksReady && !missingTaskStore && shownTaskLists.length > 0}
        eventModalOpen={eventModalOpen}
        eventModal={{
          isMobile: touchKeyboard,
          personalSchedules: scope === 'personal' ? personal?.schedules : undefined,
          isRecurring: Boolean(editingSeries),
          initialEvent: editingEvent,
          duplicateFrom,
          defaultDate: modalDefaultDate,
          defaultStartHour: modalDefaultHour,
          defaultTitle: modalDefaultTitle,
          categories: personalCategories,
          dayLabels: choices.dayLabels,
          defaultCalendarId: choices.dayLabels.find(d => d.date === modalDefaultDate)?.labelId.toString() ?? null,
          teams,
          currentTeamId,
          onClose: () => { closePanel('event'); clearDuplicateFrom() },
          onBatchChanged: (message) => {
            if (message) setToastMessage(message)
            void reloadAfterChange()
          },
          onSave: handleSaveEvent,
          onCreateLabel: handleCreateLabel,
        }}
        taskModalOpen={taskModalOpen}
        taskModal={{
          isMobile: touchKeyboard,
          initialTask: editingTask,
          tasks, dailyCapacity, todayIso,
          calendarMonth: scope === 'personal' && personal ? month : undefined,
          events,
          taskLists: shownTaskLists,
          defaultListId: modalDefaultListId,
          defaultDate: selectedDate,
          defaultTitle: modalDefaultTaskTitle,
          dueByDefault: activeSection !== 'tasks' && viewMode === 'month',
          onClose: () => closePanel('task'),
          onSave: handleSaveTask,
          onDelete: () => {
            if (editingTask) deleteTask(editingTask)
          },
          hideDDay,
        }}
        profileOpen={profileOpen}
        profileModal={{
          onClose: () => closePanel('profile'),
          dailyCapacity,
          onChangeDailyCapacity: setDailyCapacity,
          isDark,
          onToggleTheme: toggleTheme,
          nickname: me.nickname,
          email: me.email,
          teamName: teams?.length ? teams.map(item => item.name).join(', ') : null,
          categories: categories.filter((c) => c.id !== 'none'),
          onOpenPanel: openFeaturePanel,
          onOpenSettings: openSettings,
          onLogout: () => handleLogout(),
        }}
        settingsOpen={settingsOpen}
        settingsModal={{
          variant: 'modal',
          initialView: 'account',
          onMeChange,
          onBack: closeSettings,
          onLogout: handleLogout,
          beforePasswordChange,
          vocaUrl: vocaLink,
        }}
      />

      <PlannerFeaturePanels
        key={featurePanel === 'shop' || featurePanel === 'kokedama' || featurePanel === 'showcase' ? rewardDate : undefined}
        health={health}
        featurePanel={featurePanel}
        panel={panel}
        me={me}
        teams={teams}
        showHolidays={showHolidays}
        dailyCapacity={dailyCapacity}
        isMobile={isMobile}
        sidebarOptions={sidebarOptions}
        onClose={closeFeaturePanel}
        onTeams={setTeams}
        onTeamAddEvent={(date) => {
          reloadTeam()
          navigate({ section: 'calendar', date }, 'replace', true, 'team')
          openCreateModal(date, 10)
        }}
        onBackground={() => openPanel('background')}
        onSettingsSectionChange={(section) => {
          if (section === 'menu') closePanel(panel)
          else openPanel(section === 'account' ? 'settings-account' : 'settings-interview')
        }}
        onMeChange={onMeChange}
        onLogout={handleLogout}
        beforePasswordChange={beforePasswordChange}
        vocaUrl={vocaLink}
        onOpenFeature={openFeaturePanel}
        onOpenCalendar={openCalendar}
        onSpoonsChange={acceptStatus}
        spoons={spoonStatus}
        recovery={{
          date: recoveryDate, onAdd: addRecoveryTask,
          missions: recoveryMissions, onMissionsChange: setRecoveryMissions,
        }}
        recommendInitialTab={recommendRecovery ? 'recovery' : null}
      />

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
