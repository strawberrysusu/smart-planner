import { Suspense, useCallback, useEffect, useEffectEvent, useLayoutEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { createCalendarSwipe } from './calendarSwipe'
import { ErrorBoundary } from './ErrorBoundary'
import { flushSync } from 'react-dom'
import { api, OFFLINE, TIMED_OUT, type User } from './api'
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
import { CALENDAR_PATH } from './plannerRoute'
import { vocaLink } from './vocaLogin'
import { newRequestId, pendingRequest, type PendingRequest } from './requestIds'
import type { Schedule } from './types'
import { dayLabelChange, OTHER_ID, type DayCustomization } from './dayLabelChoices'
import { memoNotice, readSeries, selectedLabel } from './review/seriesActions'
import { CalendarTools } from './review/CalendarTools'
import { offerTrashUndo } from './review/trashUndo'
import { confirmDialog } from './ui/confirmDialog'
import { BottomCapacityDock } from './ui/components/BottomCapacityDock'
import type { QuickAction } from './ui/components/EventQuickMenu'
import type { OpenEventMenu } from './ui/components/useEventQuickMenu'
import { copyEventText, eventText } from './ui/utils/eventShare'
import { InspectorDrawer } from './ui/components/InspectorDrawer'
import { displayEventInZone, storedEvent, zonedClock, wallInstant } from './ui/utils/calendarTimeZone'
import type { RepeatDraft } from './ui/utils/repeatDraft'
import DateRestore from './ui/components/DateRestore'
import { LoadingScreen } from './ui/components/LoadingScreen'
import { MonthView } from './ui/components/MonthView'
import { NoTeamDialog } from './ui/components/NoTeamDialog'
import { TopBar } from './ui/components/TopBar'
import { openPlannerStore, initialPlanner, type KeyResponse, type PlannerStore } from './plannerStorage'
import { labelOn, makeEvent } from './ui/data/serverEvents'
import type { TaskAlerts } from './ui/data/taskDeadlines'
import type {
  AppSection,
  CalendarEvent,
  TaskItem,
} from './ui/types/calendar'
import { addMonths, eventSliceOnDay, formatMonthDay, formatTime12h, getWeekDates } from './ui/utils/calendarUtils'
import { restAfter } from './ui/utils/restBuffer'
import { PlannerDesktopSidebar, PlannerMobileDrawer } from './PlannerSidebar'
import { PlannerFeaturePanels, type FeaturePanel } from './PlannerFeaturePanels'
import { PlannerOverlays, type EventPopup } from './PlannerOverlays'
import { MobileDayView, ScheduleView, TasksView, WeekTimeGrid } from './plannerLazy'
import { tr } from './i18n'

type CalendarScope = 'personal' | 'team'

type Props = {
  me: User
  onLogout: () => void
  onMeChange: (id: number, fields: Partial<Pick<User, 'nickname' | 'situation' | 'useType'>>) => void
  notificationSlot?: (fallback: TaskAlerts) => ReactNode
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
  const [initial] = useState(() => store?.initial ?? initialPlanner())
  const [toastMessage, setToastMessage] = useState<string | null>(null)
  const [teamReloadKey, setTeamReloadKey] = useState(0)
  const reloadTeam = useCallback(() => setTeamReloadKey(n => n + 1), [])
  const onlineRetryKey = useOnlineRetry()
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
  const toolsButton = useRef<HTMLButtonElement>(null)
  const toggleTools = () => {
    if (toolsOpen) closePanel('tools')
    else openPanel('tools')
  }
  const featurePanel: FeaturePanel = panel === 'settings-account' || panel === 'settings-interview' ? 'settings'
    : panel === 'settings' || panel === 'goals' || panel === 'team' || panel === 'interview' || panel === 'recommend' ? panel : null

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
    pinnedMemo, setPinnedMemo, todayIso, walkAdded,
  } = usePlannerPreferences(initial, selectedDate)
  const { language, timeZone } = preferences

  const {
    editingRevision, editingSeries, scopePrompt, askScope,
    editingEvent, duplicateFrom, clearDuplicateFrom,
    modalDefaultDate, modalDefaultHour, modalDefaultTitle,
    editingTask, modalDefaultListId, modalDefaultTaskTitle,
    beginCreateEvent, beginEditEvent, beginCreateTask, beginEditTask,
    recoveryOpen, setRecoveryOpen,
  } = usePlannerDialogs({ openOverlay })

  const [busy, setBusy] = useState(false)
  const createAttempt = useRef<PendingRequest<unknown> | null>(null)
  const seriesAttempt = useRef<PendingRequest<unknown> | null>(null)
  const repeatDeleteAttempt = useRef<PendingRequest<unknown> | null>(null)
  const quickRecoveryAttempt = useRef<PendingRequest<unknown> | null>(null)
  const restBufferAttempt = useRef<PendingRequest<unknown> | null>(null)

  const {
    saveError, localSavePending,
    taskLists, tasks, seenTaskDeadlines, setSeenTaskDeadlines,
    pendingTaskUpload, tasksReady, missingTaskStore,
    activeListFilter, setActiveListFilter,
    shownTasks, shownTaskLists, taskCompletedCount,
    createTask, handleToggleTask, handleToggleStar, handleToggleSubtask,
    handleQuickAddTask, handleSaveTask, deleteTask, handleDeleteTask, handleRestoreTask,
    handleCreateList, handleDeleteList,
  } = useLocalTasks({
    meId: me.id, initial, store, onlineRetryKey, todayIso, selectedDate, language, editingTask,
    preferences: {
      pinnedMemo, walkAdded, dailyCapacity, showHolidays, isDark, hideDDay, hideCalendarList,
    },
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
  const gridDates = useMemo(() => {
    if (viewMode === 'week') return weekDates
    if (viewMode !== '2day' && viewMode !== '3day') return null
    const length = viewMode === '2day' ? 2 : 3
    const lastStart = addDays('2999-12-31', 1 - length)
    const first = selectedDate > lastStart ? lastStart : selectedDate
    return Array.from({ length }, (_, offset) => addDays(first, offset))
  }, [viewMode, selectedDate, weekDates])
  const {
    personalMonth, sharedMonth, team, personal, teamMonth, edge,
    loadError, setLoadError, reload: reloadAfterChange,
  } = useCalendarData({
    scope, month, gridDates, timeZone, teamReloadKey, reloadTeam, onlineRetryKey,
    showToast: setToastMessage,
  })

  const {
    personalCategories, choices, categories, members,
    activeCalendars, visibleDayLabels, activeMembers,
    events, myEventCount, teamEventCount,
    filteredEvents, weeklyStats, selectedDaySummary, selectedDayEvents, selectedEvent,
    dayLabelId, teamDayLabels, walkDate, hasWalk,
  } = useCalendarView({
    me, scope, month, selectedDate, language, timeZone,
    personal, sharedMonth, team, teamMonth,
    visibleLayers, calendarChoices, memberChoices,
    showHolidays, showMyEvents, showTeamEvents,
    rightPanelOpen, fromSearch, selectedEventId, weekDates, dailyCapacity, tasks,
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

  const monthCalendar = activeSection === 'calendar' && viewMode === 'month'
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

  const [calendarSwipe] = useState(createCalendarSwipe)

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
    beginCreateEvent(dateIso, hour, defaultTitle, copy)
    setSelectedEventId(null)
    openPanel('event')
  }

  const shortcutHandled = useRef(false)
  const handlePlannerAction = useEffectEvent(() => {
    if (takePlannerAction() === 'new-event') openCreateModal()
  })
  useEffect(() => {
    if (shortcutHandled.current) return
    shortcutHandled.current = true
    void Promise.resolve().then(handlePlannerAction)
  }, [])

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
    seriesAttempt.current = null
    const label = labelOn(choices.labels, choices.dayLabels, saved.date)
    beginEditEvent(
      makeEvent(saved, label, String(me.id), {}, 's-' + id, choices.normalizeLabelId),
      result?.view ?? null,
      saved.revision,
    )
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

  async function writeDayLabel(date: string, id: number | null, other?: DayCustomization) {
    const current = personal?.dayLabels.find(d => d.date === date)
    const change = dayLabelChange(date, current, id, other)
    return api<unknown>(change.method, change.path, change.body)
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
    const occurrenceLabel = selectedLabel(dayLabelPicked, data.calendarId, other)
    const rule = repeat && { ...repeat, occurrenceLabel }
    setBusy(true)
    setLoadError('')
    const payload = {
      date: data.date, endDate: data.endDate ?? data.date,
      startTime: data.startTime, endTime: data.endTime || null,
      title: data.title, remindMinutes: data.remindMinutes ?? null, privateToMe: Boolean(data.privateToMe),
      memo: data.notes, memoShared: Boolean(data.memoShared), address: data.address ?? '',
      meetingUrl: data.meetingUrl ?? '', eventColor: data.eventColor ?? '',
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
      if (series || result.code === OFFLINE || result.code === TIMED_OUT) {
        return result.message || tr('요청을 완료하지 못했습니다.')
      }
      setToastMessage(result.message)
      return false
    }
    const saved = result.data
    createAttempt.current = null
    let labelWarning = ''
    if (!series && !repeat && dayLabelPicked && data.calendarId && data.calendarId !== 'none') {
      const current = choices.dayLabels.find(d => d.date === data.date)
      const id = Number(data.calendarId)
      const changed = other
        ? current?.customName !== other.customName || current?.customColor !== other.customColor
        : id !== OTHER_ID && current?.labelId !== id
      if (changed && Number.isFinite(id)) {
        const labelResult = await writeDayLabel(data.date, id, other)
        if (!labelResult.ok) labelWarning = tr('일정은 저장했지만 시작일 라벨은 바꾸지 못했어요. {0}', labelResult.message)
      }
    }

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
        labelWarning ||
          (existingId ? tr('일정을 저장했어요. 팀 달력에도 반영돼요.') : tr('팀 달력에 함께 보이도록 내 일정으로 추가했어요.'))
      )
    } else {
      setToastMessage(labelWarning || (repeat ? tr('반복 일정을 추가했어요.') : existingId ? tr('일정을 저장했어요.') : duplicateFrom ? tr('일정 복사본을 저장했어요.') : tr('일정을 추가했어요.')))
    }
    await reloadAfterChange()
    return true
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
      const deleteBody = { version: info.view.version, scope: choice, action: 'DELETE' }
      repeatDeleteAttempt.current = pendingRequest(repeatDeleteAttempt.current, deleteBody)
      const result = await api<{ affected: number }>('PUT', '/api/calendar/repeat/' + id, {
        ...deleteBody, requestId: repeatDeleteAttempt.current.requestId,
      })
      setBusy(false)
      if (!result.ok || !result.data) {
        setToastMessage(result.message)
      } else {
        repeatDeleteAttempt.current = null
        setSelectedEventId(null)
        if (!isDesktop) closePanel('inspector')
        if (result.data.affected === 1) offerTrashUndo(id, original.revision + 1, () => { void reloadAfterChange() }, original)
        else setToastMessage(tr('{0}건을 휴지통으로 옮겼어요. 30일 동안 하나씩 복원할 수 있어요.', result.data.affected))
      }
      await reloadAfterChange()
      return
    }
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
    const body = {
      date: walkDate,
      startTime: '15:30',
      endTime: '15:50',
      title: tr('20분 리프레시 산책'),
      remindMinutes: null,
      privateToMe: false,
    }
    quickRecoveryAttempt.current = pendingRequest(quickRecoveryAttempt.current, body)
    const result = await api<Schedule>('POST', '/api/schedules', {
      ...body,
      requestId: quickRecoveryAttempt.current.requestId,
    })
    addingWalk.current = false
    if (!result.ok) {
      setToastMessage(result.message)
      return
    }
    quickRecoveryAttempt.current = null
    setToastMessage(timeZone === 'Asia/Seoul' ? tr('오후 3:30에 20분 리프레시 산책을 넣었어요.') : tr('일정을 추가했어요.'))
    await reloadAfterChange()
  }

  function openRecovery() {
    if (!tasksReady || missingTaskStore) {
      setToastMessage(tr('내 할 일을 확인할 수 없어요. 새로고침한 뒤 다시 시도해 주세요.'))
      return
    }
    setRecoveryOpen(true)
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
    const buffer = { ...rest, title: tr('15분 휴식 버퍼'), remindMinutes: null, privateToMe: false }
    restBufferAttempt.current = pendingRequest(restBufferAttempt.current, buffer)
    const result = await api<Schedule>('POST', '/api/schedules/range', {
      ...buffer,
      requestId: restBufferAttempt.current.requestId,
    })
    if (!result.ok) {
      setToastMessage(result.message)
      return
    }
    restBufferAttempt.current = null
    setToastMessage(tr('{0} {1}에 15분 휴식 버퍼를 넣었어요.', rest.date, formatTime12h(rest.startTime)))
    await reloadAfterChange()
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
    showCalendarList: !hideCalendarList,
    onToggleCalendarList: () => setHideCalendarList(prev => !prev),
    hideDDay,
    categories,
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

  return (
    <div className="planner-viewport h-screen supports-[height:100dvh]:h-dvh flex flex-col bg-light-surface dark:bg-dark-surface text-light-on-surface dark:text-dark-on-surface overflow-hidden font-body antialiased">
      <TopBar
        activeSection={activeSection}
        onChangeSection={handleChangeSection}
        onHome={handleHome}
        selectedDate={selectedDate}
        viewMode={viewMode}
        onViewModeChange={(mode) => navigate({ section: 'calendar', view: mode })}
        mobileDrawerOpen={drawerOpen}
        mobileCalendar={isMobile ? { showHolidays } : undefined}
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
        notificationSlot={notificationSlot?.({
          userId: me.id, tasks, seen: seenTaskDeadlines, markSeen: setSeenTaskDeadlines,
        })}
      />

      <div className="flex-1 flex min-h-0 relative" inert={drawerOpen || featurePanel !== null || searchOpen || settingsOpen}>
        <PlannerDesktopSidebar
          inert={inspectorModal}
          activeSection={activeSection}
          sidebarPinned={sidebarPinned}
          activeCalendars={activeCalendars}
          categories={categories}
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
            <div className="hidden md:flex items-center justify-between lg:justify-end gap-1 px-3 py-1 border-b border-light-outline-variant/40 dark:border-dark-outline-variant/40">
              <div className="lg:hidden flex items-center gap-1 min-w-0 text-sm">
                <button type="button" onClick={() => openDayPanel(selectedDate)} aria-label={tr('{0} 일정 및 날짜 라벨 열기', formatMonthDay(selectedDate))}
                  className="inline-flex min-w-0 min-h-9 items-center gap-1 px-1 font-semibold whitespace-nowrap rounded-full hover:underline">
                  <span className="truncate">{formatMonthDay(selectedDate)}</span>
                  <span className="material-symbols-outlined text-[16px]" aria-hidden="true">expand_more</span>
                </button>
              </div>
              {scope === 'personal' && <DateRestore selectedDate={selectedDate} onRestored={(date) => {
                openDayPanel(date)
                void reloadAfterChange()
              }} />}
              <button ref={toolsButton} type="button" aria-haspopup="dialog" aria-expanded={toolsOpen} onClick={toggleTools}
                className={`shrink-0 inline-flex items-center gap-1.5 min-h-9 px-3 rounded-md border text-sm font-semibold transition-colors duration-state-change ${
                  toolsOpen
                    ? 'border-light-ink dark:border-dark-ink bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink'
                    : 'border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container-lowest text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                }`}>
                <span className="material-symbols-outlined text-[18px]" aria-hidden="true">tune</span>
                {tr('일정 도구')}
              </button>
            </div>
          )}
          {toolsOpen && (
            <ErrorBoundary scope="calendar-tools" resetKey={toolsOpen} overlay>
              <CalendarTools initialId={scope === 'personal' && selectedEvent?.id.startsWith('s-') ? Number(selectedEvent.id.slice(2)) : null} schedules={scope === 'personal' && personal?.month === month ? personalMonth?.schedules ?? [] : []} onChanged={reloadAfterChange} onClose={() => closePanel('tools')} anchorRef={toolsButton}/>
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
                  onOpenCreateTask={(listId) => openCreateTaskModal(listId)}
                  onEditTask={openEditTaskModal}
                  onDeleteTask={handleDeleteTask}
                  onRestoreTask={handleRestoreTask}
                  onCreateList={tasksReady && !missingTaskStore ? handleCreateList : undefined}
                  onDeleteList={handleDeleteList}
                  hideDDay={hideDDay}
                  onToggleHideDDay={() => setHideDDay((prev) => !prev)}
                />
                </Suspense>
              </div>
            </ErrorBoundary>
          ) : (
            <ErrorBoundary scope="calendar" resetKey={`${viewMode}:${selectedDate}:${scope}`}>
              <div key={viewMode} {...calendarSwipe(movePeriod)}
                className="lg:[view-transition-name:calendar-grid] flex-1 flex flex-col min-w-0 min-h-0 animate-view-enter">
                {viewMode === 'month' && (
                  <MonthView
                    floatingAdd
                    onEditTask={task => {
                      if (task.dueDate && task.dueDate !== selectedDate) selectCalendarDate(task.dueDate)
                      openEditTaskModal(task)
                    }}
                    teamMembers={scope === 'team' ? members : undefined}
                    {...calendarProps}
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

          <div id="planner-undo-slot" className="shrink-0" />
          <div className={activeSection === 'calendar' ? `calendar-dock shrink-0 flex items-center gap-2 px-2 py-2 md:px-4 md:py-1 ${monthCalendar ? 'max-md:contents' : ''}` : ''}>
            {activeSection === 'calendar' && (
              <div className={monthCalendar ? 'max-md:fixed max-md:bottom-[calc(1rem+env(safe-area-inset-bottom))] max-md:right-[calc(5rem+env(safe-area-inset-right))] max-md:z-20 md:contents' : 'contents'}>
                <BottomCapacityDock
                  compact={monthCalendar}
                  selectedDate={selectedDate}
                  summary={selectedDaySummary}
                  dailyCapacity={dailyCapacity}
                  onQuickAddRecovery={openRecovery}
                />
              </div>
            )}
            <button
              type="button"
              onClick={() => activeSection === 'tasks' ? openCreateTaskModal() : openCreateModal(selectedDate, 10)}
              aria-label={activeSection === 'tasks' ? tr('새 할 일') : tr('새 일정')}
              className={`md:hidden shrink-0 w-12 h-12 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink shadow-lg hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover active:scale-95 transition-transform flex items-center justify-center ${
                monthCalendar ? 'fixed right-[calc(1rem+env(safe-area-inset-right))] bottom-[calc(1rem+env(safe-area-inset-bottom))] z-20'
                  : activeSection === 'tasks' ? 'fixed right-[calc(1rem+env(safe-area-inset-right))] bottom-[calc(1.25rem+env(safe-area-inset-bottom))] z-20' : ''
              }`}
            >
              <span className="material-symbols-outlined text-[22px]" aria-hidden="true">
                {activeSection === 'tasks' ? 'add_task' : 'add'}
              </span>
            </button>
          </div>
        </main>

        {activeSection === 'calendar' && (
          <ErrorBoundary scope="inspector" resetKey={activeSection} overlay>
          <InspectorDrawer
            isDesktop={isDesktop}
            desktopHeading={desktopHeading}
            overlayOpen={Boolean(eventPopup || eventModalOpen || taskModalOpen || scopePrompt || searchOpen || toolsOpen || featurePanel)}
            readOnly={scope === 'team'}
            selectedDate={selectedDate}
            dayEvents={selectedDayEvents}
            tasks={shownTasks}
            onEditTask={openEditTaskModal}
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
            pinnedMemo={pinnedMemo}
            onSavePinnedMemo={(memo) => {
              setPinnedMemo(memo)
              setToastMessage(memo ? tr('고정 메모를 수정했어요.') : tr('고정 메모를 지웠어요.'))
            }}
            categories={scope === 'personal' ? categories.filter((c) => c.id !== 'none') : []}
            dayLabels={scope === 'personal' ? choices.dayLabels : []}
            dayLabelId={dayLabelId}
            onPickLabel={handlePickLabel}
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
          events: edge ? events.filter(ev => ev.date.startsWith(month) || eventSliceOnDay(ev, month + '-01')) : events,
          initialQuery: route.search ?? '',
          onQueryChange: updateSearchQuery,
          onSelectCurrent: (ev, date) => handleSelectSearchResult(ev, date),
          teamMembers: team?.members,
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
        eventModalOpen={eventModalOpen}
        eventModal={{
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
          onClose: () => { closePanel('event'); clearDuplicateFrom() },
          onBatchChanged: (message) => {
            if (message) setToastMessage(message)
            void reloadAfterChange()
          },
          onSave: handleSaveEvent,
        }}
        taskModalOpen={taskModalOpen}
        taskModal={{
          initialTask: editingTask,
          taskLists: shownTaskLists,
          defaultListId: modalDefaultListId,
          defaultDate: selectedDate,
          defaultTitle: modalDefaultTaskTitle,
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
          teamName: team?.name ?? null,
          categories: categories.filter((c) => c.id !== 'none'),
          onOpenPanel: openFeaturePanel,
          onOpenSettings: openSettings,
          onLogout,
        }}
        settingsOpen={settingsOpen}
        settingsModal={{
          variant: 'modal',
          initialView: 'account',
          onMeChange,
          onBack: closeSettings,
          onLogout,
          vocaUrl: vocaLink,
        }}
        recoveryOpen={recoveryOpen}
        recovery={{
          date: selectedDate,
          onClose: () => setRecoveryOpen(false),
          onAdd: (title, spoons) => createTask({
            id: `task-${newRequestId()}`,
            listId: taskLists.find(list => list.color === 'tertiary')?.id ?? taskLists[0]?.id ?? 'list-care',
            title, spoons, dueDate: selectedDate, layer: 'recovery', notes: '',
            completed: false, starred: false, subtasks: [], createdAt: Date.now(),
          }),
        }}
      />

      <PlannerFeaturePanels
        featurePanel={featurePanel}
        panel={panel}
        me={me}
        showHolidays={showHolidays}
        dailyCapacity={dailyCapacity}
        isMobile={isMobile}
        sidebarOptions={sidebarOptions}
        onClose={closeFeaturePanel}
        onTeamAddEvent={(date) => {
          reloadTeam()
          navigate({ section: 'calendar', date }, 'replace', true, 'team')
          openCreateModal(date, 10)
        }}
        onSettingsSectionChange={(section) => {
          if (section === 'menu') closePanel(panel)
          else openPanel(section === 'account' ? 'settings-account' : 'settings-interview')
        }}
        onMeChange={onMeChange}
        onLogout={onLogout}
        vocaUrl={vocaLink}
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
