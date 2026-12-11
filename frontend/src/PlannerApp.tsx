import { useEffect, useMemo, useState, type ReactNode } from 'react'
import { api, type User } from './api'
import { addDays, todayKey } from './dates'
import { safeExternalUrl } from './links'
import { newRequestId } from './requestIds'
import type { MonthData, Schedule, Team, TeamMonth } from './types'
import { BottomCapacityDock } from './ui/components/BottomCapacityDock'
import { EventModal } from './ui/components/EventModal'
import { InspectorDrawer } from './ui/components/InspectorDrawer'
import { MobileDayView } from './ui/components/MobileDayView'
import { MonthView } from './ui/components/MonthView'
import { ProfileModal } from './ui/components/ProfileModal'
import { SearchModal } from './ui/components/SearchModal'
import { SidebarContent } from './ui/components/SidebarContent'
import { TaskModal } from './ui/components/TaskModal'
import { TasksView } from './ui/components/TasksView'
import { TopBar } from './ui/components/TopBar'
import { WeekTimeGrid } from './ui/components/WeekTimeGrid'
import { DEFAULT_PINNED_MEMO } from './ui/data/seedEvents'
import { SEED_TASK_LISTS, SEED_TASKS } from './ui/data/seedTasks'
import { labelOn, makeEvent } from './ui/data/serverEvents'
import { categoryFromLabel, memberFromUser, NO_LABEL_CATEGORY } from './ui/data/calendarConfig'
import type {
  AppSection,
  CalendarCategoryConfig,
  CalendarEvent,
  EnergyLayer,
  MemberConfig,
  TaskItem,
  TaskList,
  ViewMode,
} from './ui/types/calendar'
import { addMonths, calculateDaySpoons, calculateWeekSpoons, filterCalendarEvents, formatTime12h, getWeekDates, minutesToTime, setCalendarConfig, timeToMinutes } from './ui/utils/calendarUtils'
import GoalsPage from './GoalsPage'
import InterviewPage from './InterviewPage'
import RecommendPage from './RecommendPage'
import SettingsPage from './SettingsPage'
import TeamPage from './TeamPage'

const STORAGE_EVENT_NOTES_KEY = 'pentask_schedule_notes_v1'
const STORAGE_WALK_KEY = 'pentask_walk_added_v6'
const STORAGE_CAPACITY_KEY = 'pentask_daily_capacity_v6'
const STORAGE_THEME_KEY = 'pentask_theme_v6'
const STORAGE_HOLIDAYS_KEY = 'pentask_holidays_v6'
const STORAGE_MEMO_KEY = 'pentask_pinned_memo_v6'
const STORAGE_TASK_LISTS_KEY = 'pentask_task_lists_v6'
const STORAGE_TASKS_KEY = 'pentask_tasks_v7'

// 메뉴의 "단어 학습" 링크 (빌드할 때 VITE_VOCA_URL 로 넣는다. 값이 없으면 메뉴에 보이지 않는다)
const VOCA_URL = safeExternalUrl(import.meta.env.VITE_VOCA_URL)

type FeaturePanel = 'team' | 'goals' | 'interview' | 'recommend' | 'settings' | null
type CalendarScope = 'personal' | 'team'

function readNotes(): Record<string, string> {
  try {
    const raw = localStorage.getItem(STORAGE_EVENT_NOTES_KEY)
    if (raw) {
      const parsed = JSON.parse(raw)
      if (parsed && typeof parsed === 'object') return parsed as Record<string, string>
    }
  } catch {
    // ignore
  }
  return {}
}

function readTasks(): TaskItem[] {
  try {
    const saved = localStorage.getItem(STORAGE_TASKS_KEY)
    if (saved) {
      const parsed = JSON.parse(saved)
      if (Array.isArray(parsed)) return parsed
    }
  } catch {
    // ignore
  }
  return SEED_TASKS
}

function readTaskLists(): TaskList[] {
  try {
    const saved = localStorage.getItem(STORAGE_TASK_LISTS_KEY)
    if (saved) {
      const parsed = JSON.parse(saved)
      if (Array.isArray(parsed) && parsed.length > 0) return parsed
    }
  } catch {
    // ignore
  }
  return SEED_TASK_LISTS
}

function readNumber(key: string, fallback: number, min: number, max: number): number {
  try {
    const saved = Number(localStorage.getItem(key))
    if (saved >= min && saved <= max) return saved
  } catch {
    // ignore
  }
  return fallback
}

type Props = {
  me: User
  onLogout: () => void
  onMeChange: (id: number, fields: Partial<Pick<User, 'nickname' | 'situation' | 'useType'>>) => void
  notificationSlot?: ReactNode
}

function PlannerApp({ me, onLogout, onMeChange, notificationSlot }: Props) {
  const [selectedDate, setSelectedDate] = useState<string>(() => todayKey())
  const [viewMode, setViewMode] = useState<ViewMode>('month')
  const [activeSection, setActiveSection] = useState<AppSection>('calendar')
  const [scope, setScope] = useState<CalendarScope>('personal')

  const [desktopSidebarOpen, setDesktopSidebarOpen] = useState(true)
  // lg 이상에서는 오른쪽 일정 패널이 왼쪽 사이드바처럼 접고 펼 수 있는 레일로 붙어 있다.
  // 처음부터 펼쳐 두면 좁은 노트북 화면에서 달력이 답답하므로 xl 이상에서만 펼친 채로 시작한다.
  // lg 미만에서는 일정을 고를 때 시트로 덮는다.
  const [rightPanelOpen, setRightPanelOpen] = useState(() =>
    typeof window === 'undefined' ? false : window.innerWidth >= 1280
  )
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [selectedEventId, setSelectedEventId] = useState<string | null>(null)

  const [personal, setPersonal] = useState<MonthData | null>(null)
  const [teamMonth, setTeamMonth] = useState<TeamMonth | null>(null)
  const [team, setTeam] = useState<Team | null | undefined>(undefined)
  const [loadError, setLoadError] = useState('')
  const [reloadKey, setReloadKey] = useState(0)
  const [teamReloadKey, setTeamReloadKey] = useState(0)

  const [notes, setNotes] = useState<Record<string, string>>(readNotes)
  const [toastMessage, setToastMessage] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const [eventModalOpen, setEventModalOpen] = useState(false)
  const [editingEvent, setEditingEvent] = useState<CalendarEvent | null>(null)
  const [modalDefaultDate, setModalDefaultDate] = useState<string>(() => todayKey())
  const [modalDefaultHour, setModalDefaultHour] = useState(10)
  const [modalDefaultTitle, setModalDefaultTitle] = useState('')

  const [searchOpen, setSearchOpen] = useState(false)
  const [profileOpen, setProfileOpen] = useState(false)
  const [featurePanel, setFeaturePanel] = useState<FeaturePanel>(null)

  const [taskLists, setTaskLists] = useState<TaskList[]>(readTaskLists)
  const [tasks, setTasks] = useState<TaskItem[]>(readTasks)
  const [activeListFilter, setActiveListFilter] = useState<'all' | 'starred' | string>('all')
  const [taskModalOpen, setTaskModalOpen] = useState(false)
  const [editingTask, setEditingTask] = useState<TaskItem | null>(null)
  const [modalDefaultListId, setModalDefaultListId] = useState<string>(SEED_TASK_LISTS[0].id)
  const [modalDefaultTaskTitle, setModalDefaultTaskTitle] = useState('')

  const [visibleLayers, setVisibleLayers] = useState<Record<EnergyLayer, boolean>>({
    focus: true,
    collab: true,
    recovery: true,
  })
  const [activeCalendars, setActiveCalendars] = useState<Record<string, boolean>>({})
  const [activeMembers, setActiveMembers] = useState<Record<string, boolean>>({})
  // 팀 달력에서 "내 일정"과 "팀원 일정"을 따로 켜고 끈다 (구분이 분명하도록)
  const [showMyEvents, setShowMyEvents] = useState(true)
  const [showTeamEvents, setShowTeamEvents] = useState(true)
  const [walkAdded, setWalkAdded] = useState<boolean>(() => {
    try {
      return localStorage.getItem(STORAGE_WALK_KEY) === 'true'
    } catch {
      return false
    }
  })
  const [dailyCapacity, setDailyCapacity] = useState<number>(() => readNumber(STORAGE_CAPACITY_KEY, 10, 6, 16))
  const [isDark, setIsDark] = useState<boolean>(() => {
    try {
      return localStorage.getItem(STORAGE_THEME_KEY) === 'dark'
    } catch {
      return false
    }
  })
  const [showHolidays, setShowHolidays] = useState<boolean>(() => {
    try {
      const saved = localStorage.getItem(STORAGE_HOLIDAYS_KEY)
      return saved === null ? true : saved === 'true'
    } catch {
      return true
    }
  })
  const [pinnedMemo, setPinnedMemo] = useState<string>(() => {
    try {
      return localStorage.getItem(STORAGE_MEMO_KEY) || DEFAULT_PINNED_MEMO
    } catch {
      return DEFAULT_PINNED_MEMO
    }
  })

  const month = selectedDate.slice(0, 7)

  // 내 팀 확인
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

  // 개인 달력 한 달 치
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

  // 팀 달력 한 달 치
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

  // 화면 설정 저장
  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_TASK_LISTS_KEY, JSON.stringify(taskLists))
      localStorage.setItem(STORAGE_TASKS_KEY, JSON.stringify(tasks))
      localStorage.setItem(STORAGE_WALK_KEY, String(walkAdded))
      localStorage.setItem(STORAGE_CAPACITY_KEY, String(dailyCapacity))
      localStorage.setItem(STORAGE_HOLIDAYS_KEY, String(showHolidays))
      localStorage.setItem(STORAGE_MEMO_KEY, pinnedMemo)
      localStorage.setItem(STORAGE_EVENT_NOTES_KEY, JSON.stringify(notes))
    } catch {
      // ignore
    }
  }, [taskLists, tasks, walkAdded, dailyCapacity, showHolidays, pinnedMemo, notes])

  useEffect(() => {
    const root = document.documentElement
    if (isDark) root.classList.add('dark')
    else root.classList.remove('dark')
    try {
      localStorage.setItem(STORAGE_THEME_KEY, isDark ? 'dark' : 'light')
    } catch {
      // ignore
    }
  }, [isDark])

  useEffect(() => {
    if (!toastMessage) return
    const timer = window.setTimeout(() => setToastMessage(null), 2800)
    return () => window.clearTimeout(timer)
  }, [toastMessage])

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault()
        setSearchOpen((prev) => !prev)
      } else if (e.key === 'Escape' && searchOpen) {
        setSearchOpen(false)
      }
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [searchOpen])

  // 내 라벨. 팀 달력에서 일정을 만들 때도 이 라벨만 고를 수 있다 (남의 라벨 번호는 쓸 수 없다)
  const personalCategories = useMemo<CalendarCategoryConfig[]>(
    () => (personal?.labels ?? []).map(categoryFromLabel),
    [personal]
  )

  const categories = useMemo<CalendarCategoryConfig[]>(() => {
    if (scope === 'team') {
      if (!teamMonth) return team?.members.length ? [] : []
      const seen = new Set<number>()
      const list: CalendarCategoryConfig[] = []
      for (const member of teamMonth.members) {
        for (const label of member.labels) {
          if (seen.has(label.id)) continue
          seen.add(label.id)
          list.push(categoryFromLabel(label))
        }
      }
      return list.length > 0 ? [...list, NO_LABEL_CATEGORY] : [NO_LABEL_CATEGORY]
    }
    const labels = personal?.labels ?? []
    return labels.length > 0
      ? [...labels.map(categoryFromLabel), NO_LABEL_CATEGORY]
      : [NO_LABEL_CATEGORY]
  }, [scope, personal, teamMonth, team])

  const members = useMemo<MemberConfig[]>(() => {
    if (scope === 'team' && team) {
      return team.members.map((member, index) => memberFromUser(member, index, member.id === me.id))
    }
    return [memberFromUser(me, 0, true)]
  }, [scope, team, me])

  // 새 라벨·팀원이 생기면 필터를 켜 둔 상태로 시작한다
  useEffect(() => {
    setActiveCalendars((prev) => {
      const next = { ...prev }
      let changed = false
      for (const category of categories) {
        if (!(category.id in next)) {
          next[category.id] = true
          changed = true
        }
      }
      return changed ? next : prev
    })
  }, [categories])

  useEffect(() => {
    setActiveMembers((prev) => {
      const next = { ...prev }
      let changed = false
      for (const member of members) {
        if (!(member.id in next)) {
          next[member.id] = true
          changed = true
        }
      }
      return changed ? next : prev
    })
  }, [members])

  // 캘린더 부품들이 현재 라벨·팀원 설정을 쓰게 한다
  setCalendarConfig(categories, members)

  const events = useMemo<CalendarEvent[]>(() => {
    if (scope === 'team') {
      if (!teamMonth) return []
      const list: CalendarEvent[] = []
      for (const member of teamMonth.members) {
        for (const schedule of member.schedules) {
          const label = labelOn(member.labels, member.dayLabels, schedule.date)
          const key = schedule.id === null ? `${schedule.date}-${schedule.startTime}` : String(schedule.id)
          list.push(makeEvent(schedule, label, String(member.userId), {}, `t-${member.userId}-${key}`))
        }
      }
      return list
    }
    if (!personal) return []
    return personal.schedules.map((schedule) => {
      const label = labelOn(personal.labels, personal.dayLabels, schedule.date)
      return makeEvent(schedule, label, String(me.id), notes, `s-${schedule.id}`)
    })
  }, [scope, teamMonth, personal, notes, me.id])

  // 팀 달력에서 내 일정/팀원 일정을 따로 보이거나 숨긴다. 내 달력에서는 그대로 전부 보인다
  const scopedEvents = useMemo(() => {
    if (scope !== 'team') return events
    return events.filter((ev) => {
      const isMine = ev.members?.includes(String(me.id)) ?? false
      return isMine ? showMyEvents : showTeamEvents
    })
  }, [events, scope, showMyEvents, showTeamEvents, me.id])

  const myEventCount = useMemo(
    () => (scope === 'team' ? events.filter((ev) => ev.members?.includes(String(me.id))).length : 0),
    [events, scope, me.id]
  )
  const teamEventCount = useMemo(
    () => (scope === 'team' ? events.filter((ev) => !ev.members?.includes(String(me.id))).length : 0),
    [events, scope, me.id]
  )

  const filteredEvents = useMemo(
    () =>
      filterCalendarEvents(scopedEvents, {
        visibleLayers,
        activeCalendars,
        activeMembers,
        showHolidays,
      }),
    [scopedEvents, visibleLayers, activeCalendars, activeMembers, showHolidays]
  )

  const weekDates = useMemo(() => getWeekDates(selectedDate), [selectedDate])
  const weeklyStats = useMemo(
    () => calculateWeekSpoons(filteredEvents, weekDates, dailyCapacity, tasks),
    [filteredEvents, weekDates, dailyCapacity, tasks]
  )
  const selectedDaySummary = useMemo(
    () => calculateDaySpoons(filteredEvents, selectedDate, dailyCapacity, tasks),
    [filteredEvents, selectedDate, dailyCapacity, tasks]
  )
  const selectedDayEvents = useMemo(
    () => filteredEvents.filter((ev) => ev.date === selectedDate),
    [filteredEvents, selectedDate]
  )
  const selectedEvent = useMemo(
    () => filteredEvents.find((ev) => ev.id === selectedEventId) ?? null,
    [filteredEvents, selectedEventId]
  )
  const focusCountBeforeThu = useMemo(() => {
    const earlyWeekDates = new Set(weekDates.slice(0, 4))
    return filteredEvents.filter(
      (ev) => !ev.isAllDay && ev.layer === 'focus' && earlyWeekDates.has(ev.date)
    ).length
  }, [filteredEvents, weekDates])

  const dayLabelId = useMemo(() => {
    if (!personal) return null
    const found = personal.dayLabels.find((d) => d.date === selectedDate)
    return found ? String(found.labelId) : null
  }, [personal, selectedDate])

  // 팀 달력의 오른쪽 패널: 고른 날짜에 팀원마다 붙인 라벨 (읽기만)
  const teamDayLabels = useMemo(() => {
    if (scope !== 'team' || !teamMonth) return []
    return teamMonth.members
      .filter((member) => (member.userId === me.id ? showMyEvents : showTeamEvents))
      .map((member) => {
      const label = labelOn(member.labels, member.dayLabels, selectedDate)
      const category = label ? categories.find((c) => c.id === String(label.id)) : undefined
      const config = members.find((m) => m.id === String(member.userId))
      return {
        userId: member.userId,
        name: member.nickname,
        label: label?.name ?? null,
        swatchClass: category?.swatchClass ?? '',
        avatarText: config?.avatarText,
        badgeClass: config?.badgeClass ?? '',
        }
      })
  }, [scope, teamMonth, selectedDate, categories, members, me.id, showMyEvents, showTeamEvents])

  const taskCompletedCount = useMemo(() => tasks.filter((t) => t.completed).length, [tasks])

  const handleChangeSection = (section: AppSection) => {
    setActiveSection(section)
    if (section === 'tasks') setSelectedEventId(null)
  }

  const handleToggleCalendar = (id: string) => {
    setActiveCalendars((prev) => ({ ...prev, [id]: !prev[id] }))
  }

  const handleToggleMember = (id: string) => {
    setActiveMembers((prev) => ({ ...prev, [id]: !prev[id] }))
  }

  const handleResetMembers = () => {
    setActiveMembers(
      members.reduce<Record<string, boolean>>((acc, member) => {
        acc[member.id] = true
        return acc
      }, {})
    )
  }

  const handleToday = () => setSelectedDate(todayKey())

  const handlePrev = () => {
    if (viewMode === 'month') setSelectedDate((d) => addMonths(d, -1))
    else if (viewMode === 'day') setSelectedDate((d) => addDays(d, -1))
    else setSelectedDate((d) => addDays(d, -7))
  }

  const handleNext = () => {
    if (viewMode === 'month') setSelectedDate((d) => addMonths(d, 1))
    else if (viewMode === 'day') setSelectedDate((d) => addDays(d, 1))
    else setSelectedDate((d) => addDays(d, 7))
  }

  const handleToggleSidebar = () => {
    if (window.innerWidth >= 1024) setDesktopSidebarOpen((prev) => !prev)
    else setDrawerOpen((prev) => !prev)
  }

  // 팀 달력의 일정 번호(t-내번호-일정번호)에서 내 일정 번호만 꺼낸다.
  // 남의 일정이거나 번호가 없으면(비공개 일정) null → 고치거나 지울 수 없다
  const myScheduleIdFromEvent = (eventId: string): number | null => {
    const prefix = `t-${me.id}-`
    if (!eventId.startsWith(prefix)) return null
    const rest = eventId.slice(prefix.length)
    return /^\d+$/.test(rest) ? Number(rest) : null
  }

  // 팀 달력에서도 내 일정은 바로 추가할 수 있다. 팀 달력은 팀원 각자의 일정을 모아 보여 주는 곳이라
  // "팀 일정"을 따로 만들지 않고, 내 달력에 넣은 일정이 팀원에게 함께 보인다
  const openCreateModal = (dateIso = selectedDate, hour = 10, defaultTitle = '') => {
    setEditingEvent(null)
    setSelectedEventId(null)
    setModalDefaultDate(dateIso)
    setModalDefaultHour(hour)
    setModalDefaultTitle(defaultTitle)
    setEventModalOpen(true)
  }

  const openEditModal = (event: CalendarEvent) => {
    if (scope === 'team') {
      const mine = myScheduleIdFromEvent(event.id)
      if (mine === null) {
        setToastMessage('팀원의 일정은 고칠 수 없어요. 내 일정만 고칠 수 있어요.')
        return
      }
      // 내 일정은 내 달력의 일정 번호(s-번호)로 바꿔서 같은 저장 경로를 쓴다
      setEditingEvent({ ...event, id: `s-${mine}` })
      setModalDefaultDate(event.date)
      setModalDefaultTitle('')
      setEventModalOpen(true)
      return
    }
    setEditingEvent(event)
    setModalDefaultDate(event.date)
    setModalDefaultTitle('')
    setEventModalOpen(true)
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
    setTaskModalOpen(true)
  }

  const openEditTaskModal = (task: TaskItem) => {
    setEditingTask(task)
    setModalDefaultListId(task.listId)
    setModalDefaultTaskTitle('')
    setTaskModalOpen(true)
  }

  const handleSelectEventAndFocus = (ev: CalendarEvent | null) => {
    if (!ev) {
      setSelectedEventId(null)
      return
    }
    setSelectedDate(ev.date)
    setSelectedEventId(ev.id)
    setRightPanelOpen(true)
  }

  const handleSelectSearchResult = (event: CalendarEvent) => {
    setActiveSection('calendar')
    setSelectedDate(event.date)
    if (!visibleLayers[event.layer]) setVisibleLayers((prev) => ({ ...prev, [event.layer]: true }))
    if (event.calendarId && !activeCalendars[event.calendarId]) {
      setActiveCalendars((prev) => ({ ...prev, [event.calendarId!]: true }))
    }
    setSelectedEventId(event.id)
    setRightPanelOpen(true)
  }

  const handleSelectTaskFromSearch = (task: TaskItem) => {
    setActiveSection('tasks')
    setActiveListFilter(task.listId)
    openEditTaskModal(task)
  }

  async function reloadAfterChange() {
    setReloadKey((n) => n + 1)
  }

  async function setDayLabel(labelId: number) {
    if (!personal) return
    const current = personal.dayLabels.find((d) => d.date === selectedDate)
    if (current && current.labelId === labelId) {
      const result = await api<null>('DELETE', `/api/day-labels/${selectedDate}?labelId=${current.labelId}`)
      if (!result.ok) setToastMessage(result.message)
    } else {
      const result = await api<unknown>('PUT', `/api/day-labels/${selectedDate}`, {
        labelId,
        previousLabelId: current?.labelId ?? 0,
      })
      if (!result.ok) setToastMessage(result.message)
    }
    await reloadAfterChange()
  }

  async function handlePickLabel(categoryId: string) {
    if (scope !== 'personal') {
      setToastMessage('팀 달력의 라벨은 팀원이 자기 달력에서 바꿀 수 있어요.')
      return
    }
    if (categoryId === 'none') return
    const id = Number(categoryId)
    if (!Number.isFinite(id)) return
    setBusy(true)
    await setDayLabel(id)
    setBusy(false)
  }

  async function handleSaveEvent(data: Omit<CalendarEvent, 'id'>, existingId?: string) {
    setBusy(true)
    setLoadError('')
    let saved: Schedule | null = null
    if (existingId) {
      const id = Number(existingId.replace(/^s-/, ''))
      const original = personal?.schedules.find((s) => s.id === id)
      if (!original) {
        setBusy(false)
        setToastMessage('일정을 찾지 못했어요. 새로고침한 뒤 다시 해 주세요.')
        return
      }
      const result = await api<Schedule>('PUT', `/api/schedules/${id}`, {
        date: data.date,
        startTime: data.startTime,
        endTime: data.endTime,
        title: data.title,
        remindMinutes: data.remindMinutes ?? null,
        privateToMe: Boolean(data.privateToMe),
        revision: original.revision,
      })
      if (!result.ok || result.data === null) {
        setBusy(false)
        setToastMessage(result.message)
        return
      }
      saved = result.data
    } else {
      const result = await api<Schedule>('POST', '/api/schedules', {
        date: data.date,
        startTime: data.startTime,
        endTime: data.endTime,
        title: data.title,
        remindMinutes: data.remindMinutes ?? null,
        privateToMe: Boolean(data.privateToMe),
        requestId: newRequestId(),
      })
      if (!result.ok || result.data === null) {
        setBusy(false)
        setToastMessage(result.message)
        return
      }
      saved = result.data
    }

    // 고른 라벨을 그 날짜에 붙인다 (이미 같은 라벨이면 서버가 그대로 둔다)
    if (data.calendarId && data.calendarId !== 'none') {
      const current = personal?.dayLabels.find((d) => d.date === data.date)
      if (!current || String(current.labelId) !== data.calendarId) {
        const labelId = Number(data.calendarId)
        if (Number.isFinite(labelId)) {
          const labelResult = await api<unknown>('PUT', `/api/day-labels/${data.date}`, {
            labelId,
            previousLabelId: current?.labelId ?? 0,
          })
          if (!labelResult.ok) setToastMessage(labelResult.message)
        }
      }
    }

    if (saved && data.notes !== '') {
      setNotes((prev) => ({ ...prev, [`personal:${saved!.id}`]: data.notes }))
    } else if (saved && data.notes === '') {
      setNotes((prev) => {
        const next = { ...prev }
        delete next[`personal:${saved!.id}`]
        return next
      })
    }

    setBusy(false)
    setSelectedDate(data.date)
    setSelectedEventId(
      saved ? (scope === 'team' ? `t-${me.id}-${saved.id}` : `s-${saved.id}`) : null
    )
    setRightPanelOpen(true)
    if (scope === 'team') {
      setToastMessage(
        existingId ? '일정을 저장했어요. 팀 달력에도 반영돼요.' : '팀 달력에 함께 보이도록 내 일정으로 추가했어요.'
      )
    } else {
      setToastMessage(existingId ? '일정을 저장했어요.' : '일정을 추가했어요.')
    }
    await reloadAfterChange()
  }

  async function handleDeleteEvent(eventId: string) {
    let id: number | null = null
    if (eventId.startsWith('s-')) {
      id = Number(eventId.replace(/^s-/, ''))
    } else if (scope === 'team') {
      id = myScheduleIdFromEvent(eventId)
      if (id === null) {
        setToastMessage('팀원의 일정은 지울 수 없어요. 내 일정만 지울 수 있어요.')
        return
      }
    }
    if (id === null || !Number.isFinite(id)) {
      setToastMessage('일정을 찾지 못했어요.')
      return
    }
    const original = personal?.schedules.find((s) => s.id === id)
    if (!original) {
      setToastMessage('일정을 찾지 못했어요.')
      return
    }
    if (!window.confirm(`'${original.title}' 일정을 지울까요? 지우면 되돌릴 수 없어요.`)) return
    setBusy(true)
    const result = await api<null>('DELETE', `/api/schedules/${id}?revision=${original.revision}`)
    setBusy(false)
    if (!result.ok) {
      setToastMessage(result.message)
      return
    }
    setSelectedEventId(null)
    setToastMessage(scope === 'team' ? '일정을 지웠어요. 팀 달력에서도 사라져요.' : '일정을 지웠어요.')
    await reloadAfterChange()
  }

  async function quickAddRecovery() {
    const result = await api<Schedule>('POST', '/api/schedules', {
      date: selectedDate,
      startTime: '15:30',
      endTime: '15:50',
      title: '20분 리프레시 산책',
      remindMinutes: null,
      privateToMe: false,
      requestId: newRequestId(),
    })
    if (!result.ok) {
      setToastMessage(result.message)
      return
    }
    setWalkAdded(true)
    setToastMessage('오후 3:30에 20분 리프레시 산책을 넣었어요.')
    await reloadAfterChange()
  }

  const handleSidebarRecovery = () => {
    // 팀 달력에서도 회복 일정은 내 달력에 들어가고, 팀원에게 함께 보인다
    void quickAddRecovery()
  }

  async function handleAddRestBuffer(targetEvent: CalendarEvent) {
    if (scope === 'team' && myScheduleIdFromEvent(targetEvent.id) === null) {
      setToastMessage('휴식 버퍼는 내 일정에만 붙일 수 있어요.')
      return
    }
    const endMins = timeToMinutes(targetEvent.endTime)
    const result = await api<Schedule>('POST', '/api/schedules', {
      date: targetEvent.date,
      startTime: minutesToTime(endMins),
      endTime: minutesToTime(endMins + 15),
      title: '15분 휴식 버퍼',
      remindMinutes: null,
      privateToMe: false,
      requestId: newRequestId(),
    })
    if (!result.ok) {
      setToastMessage(result.message)
      return
    }
    setToastMessage(`${formatTime12h(minutesToTime(endMins))}에 15분 휴식 버퍼를 넣었어요.`)
    await reloadAfterChange()
  }

  const handleToggleTask = (taskId: string) => {
    setTasks((prev) => prev.map((t) => (t.id === taskId ? { ...t, completed: !t.completed } : t)))
  }

  const handleToggleStar = (taskId: string) => {
    setTasks((prev) => prev.map((t) => (t.id === taskId ? { ...t, starred: !t.starred } : t)))
  }

  const handleToggleSubtask = (taskId: string, subtaskId: string) => {
    setTasks((prev) =>
      prev.map((t) => {
        if (t.id !== taskId) return t
        return {
          ...t,
          subtasks: t.subtasks.map((st) => (st.id === subtaskId ? { ...st, completed: !st.completed } : st)),
        }
      })
    )
  }

  const handleQuickAddTask = (listId: string, title: string) => {
    const list = taskLists.find((l) => l.id === listId)
    const layer: EnergyLayer =
      list?.color === 'tertiary' ? 'recovery' : list?.color === 'secondary' ? 'collab' : 'focus'
    const spoons = layer === 'recovery' ? -1 : 1.5
    const newTask: TaskItem = {
      id: `task-${Date.now()}`,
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
    setTasks((prev) => [...prev, newTask])
    setToastMessage('새 할 일을 추가했어요.')
  }

  const handleSaveTask = (data: Omit<TaskItem, 'id' | 'createdAt'>, existingId?: string) => {
    if (existingId) {
      setTasks((prev) => prev.map((t) => (t.id === existingId ? { ...t, ...data } : t)))
      setToastMessage('할 일을 저장했어요.')
    } else {
      const newTask: TaskItem = { ...data, id: `task-${Date.now()}`, createdAt: Date.now() }
      setTasks((prev) => [...prev, newTask])
      setToastMessage('새 할 일을 추가했어요.')
    }
  }

  const handleDeleteTask = (taskId: string) => {
    setTasks((prev) => prev.filter((t) => t.id !== taskId))
    setToastMessage('할 일을 지웠어요.')
  }

  const handleCreateList = (title: string, color: TaskList['color']) => {
    const newList: TaskList = { id: `list-${Date.now()}`, title, color }
    setTaskLists((prev) => [...prev, newList])
    setToastMessage(`"${title}" 목록을 만들었어요.`)
  }

  const handleDeleteList = (listId: string) => {
    if (taskLists.length <= 1) return
    setTaskLists((prev) => prev.filter((l) => l.id !== listId))
    setTasks((prev) => prev.filter((t) => t.listId !== listId))
    if (activeListFilter === listId) setActiveListFilter('all')
    setToastMessage('목록을 지웠어요.')
  }

  const closeFeaturePanel = () => {
    const wasTeam = featurePanel === 'team'
    setFeaturePanel(null)
    if (wasTeam) setTeamReloadKey((n) => n + 1)
  }

  const profileInitial = me.nickname.slice(0, 1) || '나'

  return (
    <div className="min-h-screen h-screen flex flex-col bg-light-surface dark:bg-dark-surface text-light-on-surface dark:text-dark-on-surface overflow-hidden font-body antialiased">
      <TopBar
        activeSection={activeSection}
        onChangeSection={handleChangeSection}
        selectedDate={selectedDate}
        viewMode={viewMode}
        onViewModeChange={setViewMode}
        onOpenMobileDrawer={() => setDrawerOpen(true)}
        onOpenSearch={() => setSearchOpen(true)}
        onToday={handleToday}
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
        onToggleTheme={() => setIsDark((prev) => !prev)}
        onOpenProfile={() => setProfileOpen(true)}
        activeMembers={activeMembers}
        onToggleMember={handleToggleMember}
        members={members}
        profileInitial={profileInitial}
        notificationSlot={notificationSlot}
      />

      <div className="flex-1 flex min-h-0 relative">
        <aside
          aria-label="캘린더 및 할 일 사이드바"
          className={`hidden md:flex flex-col shrink-0 bg-light-surface-container-low dark:bg-dark-surface-container-low border-r border-light-outline-variant dark:border-dark-outline-variant overflow-hidden transition-[width] duration-300 ease-[cubic-bezier(0.2,0,0,1)] ${
            desktopSidebarOpen ? 'w-[56px] lg:w-[256px]' : 'w-[56px]'
          }`}
        >
          <div className="px-3 pt-3 pb-1 flex items-center justify-between shrink-0">
            <button
              type="button"
              onClick={handleToggleSidebar}
              aria-label={desktopSidebarOpen ? '사이드바 접기' : '사이드바 펼치기'}
              title={desktopSidebarOpen ? '사이드바 접기' : '사이드바 펼치기'}
              className="inline-flex items-center justify-center w-8 h-8 rounded-full bg-light-surface-container-high/70 dark:bg-dark-surface-container-high/70 text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high hover:text-light-on-surface dark:hover:text-dark-on-surface transition-colors duration-state-change shrink-0"
            >
              <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                {desktopSidebarOpen ? 'chevron_left' : 'chevron_right'}
              </span>
            </button>
          </div>

          <div className="relative flex-1 min-h-0 overflow-hidden">
            <div
              className={`absolute inset-x-0 top-0 bottom-0 flex flex-col items-center gap-2.5 py-2 transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] ${
                desktopSidebarOpen
                  ? 'opacity-100 lg:opacity-0 lg:pointer-events-none lg:-translate-x-2'
                  : 'opacity-100 translate-x-0'
              }`}
            >
              <button
                type="button"
                onClick={() =>
                  activeSection === 'tasks' ? openCreateTaskModal() : openCreateModal(selectedDate, 10)
                }
                aria-label={activeSection === 'tasks' ? '새 할 일' : '새 일정'}
                title={activeSection === 'tasks' ? '새 할 일' : '새 일정'}
                className="w-10 h-10 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink shadow-xs hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover hover:scale-105 active:scale-95 flex items-center justify-center transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] cursor-pointer"
              >
                <span className="material-symbols-outlined text-[20px]" aria-hidden="true">
                  {activeSection === 'tasks' ? 'add_task' : 'add'}
                </span>
              </button>

              <button
                type="button"
                onClick={() => setSearchOpen(true)}
                aria-label="캘린더, 일정 및 할 일 검색"
                title="검색 (⌘K)"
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
                    aria-label="전체 할 일"
                    aria-pressed={activeListFilter === 'all'}
                    title="전체 할 일"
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
                    aria-label="중요"
                    aria-pressed={activeListFilter === 'starred'}
                    title="중요"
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
                        aria-label={`${cal.label} 라벨 ${active ? '숨기기' : '표시'}`}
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
                    aria-label="회복 시간 추가"
                    title="회복 시간 추가"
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
              className={`hidden lg:flex w-[256px] h-full px-gutter-md pb-gutter-md pt-2 flex-col overflow-y-auto transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] ${
                desktopSidebarOpen ? 'opacity-100 translate-x-0' : 'opacity-0 -translate-x-4 pointer-events-none'
              }`}
            >
              <SidebarContent
                activeSection={activeSection}
                selectedDate={selectedDate}
                onSelectDate={setSelectedDate}
                events={events}
                onSelectEvent={handleSelectSearchResult}
                activeCalendars={activeCalendars}
                onToggleCalendar={handleToggleCalendar}
                activeMembers={activeMembers}
                onToggleMember={handleToggleMember}
                onResetMembers={handleResetMembers}
                onCreateEvent={() => openCreateModal(selectedDate, 10)}
                onAddRecoveryTime={handleSidebarRecovery}
                focusCountBeforeThu={focusCountBeforeThu}
                walkAdded={walkAdded}
                tasks={tasks}
                taskLists={taskLists}
                activeListFilter={activeListFilter}
                onChangeListFilter={setActiveListFilter}
                onCreateTask={() => openCreateTaskModal()}
                onSelectTask={handleSelectTaskFromSearch}
                showHolidays={showHolidays}
                onToggleHolidays={() => setShowHolidays((prev) => !prev)}
                categories={categories}
                members={members}
                calendarScope={scope}
                teamName={team?.name ?? null}
                onChangeScope={(next) => {
                  setScope(next)
                  setSelectedEventId(null)
                  if (next === 'team') {
                    setShowMyEvents(true)
                    setShowTeamEvents(true)
                  }
                }}
                onOpenPanel={setFeaturePanel}
                onLogout={onLogout}
                vocaUrl={VOCA_URL}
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

        <main className="flex-1 flex flex-col min-w-0 min-h-0 bg-light-surface-container-lowest dark:bg-dark-surface-container-lowest relative">
          {loadError !== '' && (
            <div className="absolute top-2 left-1/2 -translate-x-1/2 z-20 px-3 py-1.5 rounded-full bg-light-error-container dark:bg-dark-error-container text-light-on-error-container dark:text-dark-on-error-container font-label text-label-sm shadow-sm">
              {loadError}
            </div>
          )}
          {scope === 'team' && team === null && (
            <div
              className="fixed inset-0 z-50 flex items-start justify-center px-4 pt-[14vh] sm:pt-[18vh] pb-6 overflow-y-auto bg-light-on-surface/40 dark:bg-black/60 backdrop-blur-sm animate-backdrop-enter"
              onClick={() => setScope('personal')}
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
                  onClick={() => setScope('personal')}
                  aria-label="내 달력으로 돌아가기"
                  title="내 달력으로 돌아가기"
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
                    아직 팀이 없어요
                  </h2>
                  <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                    팀을 만들거나 초대 코드로 들어가면 팀원의 라벨과 일정을 함께 볼 수 있어요.
                  </p>
                </div>

                <button
                  type="button"
                  onClick={() => setFeaturePanel('team')}
                  className="w-full px-4 py-2.5 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-md hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover transition-colors"
                >
                  팀 만들기 / 들어가기
                </button>

                <button
                  type="button"
                  onClick={() => setScope('personal')}
                  className="font-label text-label-sm text-light-on-surface-variant dark:text-dark-on-surface-variant hover:text-light-on-surface dark:hover:text-dark-on-surface hover:underline"
                >
                  내 달력으로 돌아가기
                </button>
              </div>
            </div>
          )}

          {/* 팀 달력: 내 일정과 팀원 일정을 따로 켜고 끈다 (구분을 분명히) */}
          {scope === 'team' && activeSection === 'calendar' && team && (
            <div className="flex items-center justify-between gap-2 px-3 py-1.5 border-b border-light-outline-variant dark:border-dark-outline-variant bg-light-surface dark:bg-dark-surface shrink-0">
              <span className="flex items-center gap-1.5 min-w-0 font-label text-label-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                <span className="material-symbols-outlined text-[16px] text-light-primary dark:text-dark-primary" aria-hidden="true">
                  groups
                </span>
                <span className="truncate">팀 달력 · {team.name}</span>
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
                  내 일정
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
                  팀원 일정
                  <span className="font-mono text-[11px] opacity-80 tabular-nums">{teamEventCount}</span>
                </button>
              </div>
            </div>
          )}

          {activeSection === 'tasks' ? (
            <div key="main-tasks" className="flex-1 flex flex-col min-w-0 min-h-0 animate-view-enter">
              <TasksView
                taskLists={taskLists}
                tasks={tasks}
                activeListFilter={activeListFilter}
                onChangeListFilter={setActiveListFilter}
                onToggleTask={handleToggleTask}
                onToggleStar={handleToggleStar}
                onToggleSubtask={handleToggleSubtask}
                onQuickAddTask={handleQuickAddTask}
                onOpenCreateTask={(listId) => openCreateTaskModal(listId)}
                onEditTask={openEditTaskModal}
                onDeleteTask={handleDeleteTask}
                onCreateList={handleCreateList}
                onDeleteList={handleDeleteList}
              />
            </div>
          ) : (
            <div key="main-calendar" className="flex-1 flex flex-col min-w-0 min-h-0 animate-view-enter">
              <div key={`mobile-${viewMode}`} className="flex-1 flex flex-col min-h-0 md:hidden animate-view-enter">
                {viewMode === 'month' ? (
                  <MonthView
                    selectedDate={selectedDate}
                    onSelectDate={(iso) => {
                      setSelectedDate(iso)
                      setSelectedEventId(null)
                      setRightPanelOpen(true)
                    }}
                    events={filteredEvents}
                    tasks={tasks}
                    dailyCapacity={dailyCapacity}
                    selectedEventId={selectedEventId}
                    onSelectEvent={handleSelectEventAndFocus}
                    onCreateOnDate={(iso) => openCreateModal(iso, 10)}
                    onOpenScheduleForDate={(iso) => {
                      setSelectedDate(iso)
                      setSelectedEventId(null)
                      setRightPanelOpen(true)
                    }}
                  />
                ) : (
                  <MobileDayView
                    selectedDate={selectedDate}
                    onSelectDate={setSelectedDate}
                    events={filteredEvents}
                    tasks={tasks}
                    visibleLayers={visibleLayers}
                    dailyCapacity={dailyCapacity}
                    selectedEventId={selectedEventId}
                    onSelectEvent={handleSelectEventAndFocus}
                    onCreateAtSlot={(iso, hr) => openCreateModal(iso, hr)}
                    walkAdded={walkAdded}
                    onAcceptSuggestedWalk={quickAddRecovery}
                  />
                )}
              </div>

              <div key={`desktop-${viewMode}`} className="hidden md:flex flex-1 flex-col min-h-0 animate-view-enter">
                {viewMode === 'week' && (
                  <WeekTimeGrid
                    selectedDate={selectedDate}
                    onSelectDate={(iso) => {
                      setSelectedDate(iso)
                      setSelectedEventId(null)
                    }}
                    events={filteredEvents}
                    tasks={tasks}
                    visibleLayers={visibleLayers}
                    dailyCapacity={dailyCapacity}
                    selectedEventId={selectedEventId}
                    onSelectEvent={handleSelectEventAndFocus}
                    onCreateAtSlot={(iso, hr) => openCreateModal(iso, hr)}
                    walkAdded={walkAdded}
                    onAcceptSuggestedWalk={quickAddRecovery}
                  />
                )}
                {viewMode === 'day' && (
                  <MobileDayView
                    selectedDate={selectedDate}
                    onSelectDate={(iso) => {
                      setSelectedDate(iso)
                      setSelectedEventId(null)
                    }}
                    events={filteredEvents}
                    tasks={tasks}
                    visibleLayers={visibleLayers}
                    dailyCapacity={dailyCapacity}
                    selectedEventId={selectedEventId}
                    onSelectEvent={handleSelectEventAndFocus}
                    onCreateAtSlot={(iso, hr) => openCreateModal(iso, hr)}
                    walkAdded={walkAdded}
                    onAcceptSuggestedWalk={quickAddRecovery}
                  />
                )}
                {viewMode === 'month' && (
                  <MonthView
                    selectedDate={selectedDate}
                    onSelectDate={(iso) => {
                      setSelectedDate(iso)
                      setSelectedEventId(null)
                    }}
                    events={filteredEvents}
                    tasks={tasks}
                    dailyCapacity={dailyCapacity}
                    selectedEventId={selectedEventId}
                    onSelectEvent={handleSelectEventAndFocus}
                    onCreateOnDate={(iso) => openCreateModal(iso, 10)}
                    onOpenScheduleForDate={(iso) => {
                      setSelectedDate(iso)
                      setSelectedEventId(null)
                      setRightPanelOpen(true)
                    }}
                  />
                )}
              </div>
            </div>
          )}

          {activeSection === 'calendar' && (
            <BottomCapacityDock
              selectedDate={selectedDate}
              summary={selectedDaySummary}
              dailyCapacity={dailyCapacity}
              sidebarOpen={desktopSidebarOpen}
              rightPanelOpen={rightPanelOpen}
              walkAdded={walkAdded}
              onAcceptSuggestedWalk={quickAddRecovery}
              onQuickAddRecovery={quickAddRecovery}
            />
          )}

          <button
            type="button"
            onClick={() =>
              activeSection === 'tasks' ? openCreateTaskModal() : openCreateModal(selectedDate, 10)
            }
            aria-label={activeSection === 'tasks' ? '새 할 일' : '새 일정'}
            className={`md:hidden fixed right-4 z-20 w-12 h-12 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink shadow-lg hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover hover:scale-105 active:scale-95 transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] flex items-center justify-center ${
              activeSection === 'tasks' ? 'bottom-5' : 'bottom-20'
            }`}
          >
            <span className="material-symbols-outlined text-[22px]" aria-hidden="true">
              {activeSection === 'tasks' ? 'add_task' : 'add'}
            </span>
          </button>
        </main>

        {activeSection === 'calendar' && (
          <InspectorDrawer
            selectedDate={selectedDate}
            dayEvents={selectedDayEvents}
            daySummary={selectedDaySummary}
            dailyCapacity={dailyCapacity}
            event={selectedEvent}
            rightPanelOpen={rightPanelOpen}
            onToggleRightPanel={setRightPanelOpen}
            onSelectEvent={handleSelectEventAndFocus}
            onCreateOnDate={(iso) => openCreateModal(iso, 10)}
            onAddRestBuffer={handleAddRestBuffer}
            onEditEvent={openEditModal}
            onDeleteEvent={handleDeleteEvent}
            pinnedMemo={pinnedMemo}
            onSavePinnedMemo={(memo) => {
              setPinnedMemo(memo)
              setToastMessage('고정 메모를 저장했어요.')
            }}
            categories={scope === 'personal' ? categories.filter((c) => c.id !== 'none') : []}
            dayLabelId={dayLabelId}
            onPickLabel={handlePickLabel}
            teamDayLabels={teamDayLabels}
          />
        )}
      </div>

      {/* Mobile drawer */}
      <div
        onClick={() => setDrawerOpen(false)}
        aria-hidden={!drawerOpen}
        className={`lg:hidden fixed inset-0 z-40 bg-light-on-surface/40 dark:bg-black/60 flex transition-opacity duration-200 ${
          drawerOpen ? 'opacity-100 pointer-events-auto' : 'opacity-0 pointer-events-none'
        }`}
      >
        <aside
          onClick={(e) => e.stopPropagation()}
          aria-label="사이드바 메뉴"
          className={`w-[290px] md:w-[272px] h-full bg-light-surface-container-low dark:bg-dark-surface-container-low border-r border-light-outline-variant dark:border-dark-outline-variant p-gutter-md flex flex-col gap-gutter-md overflow-y-auto transition-transform duration-300 ease-[cubic-bezier(0.2,0,0,1)] ${
            drawerOpen ? 'translate-x-0' : '-translate-x-full'
          }`}
        >
          <SidebarContent
            activeSection={activeSection}
            selectedDate={selectedDate}
            onSelectDate={setSelectedDate}
            events={events}
            onSelectEvent={handleSelectSearchResult}
            activeCalendars={activeCalendars}
            onToggleCalendar={handleToggleCalendar}
            activeMembers={activeMembers}
            onToggleMember={handleToggleMember}
            onResetMembers={handleResetMembers}
            onCreateEvent={() => openCreateModal(selectedDate, 10)}
            onAddRecoveryTime={handleSidebarRecovery}
            focusCountBeforeThu={focusCountBeforeThu}
            walkAdded={walkAdded}
            tasks={tasks}
            taskLists={taskLists}
            activeListFilter={activeListFilter}
            onChangeListFilter={setActiveListFilter}
            onCreateTask={() => openCreateTaskModal()}
            onSelectTask={handleSelectTaskFromSearch}
            showHolidays={showHolidays}
            onToggleHolidays={() => setShowHolidays((prev) => !prev)}
            categories={categories}
            members={members}
            calendarScope={scope}
            teamName={team?.name ?? null}
            onChangeScope={(next) => {
              setScope(next)
              setSelectedEventId(null)
              if (next === 'team') {
                setShowMyEvents(true)
                setShowTeamEvents(true)
              }
            }}
            onOpenPanel={setFeaturePanel}
            onLogout={onLogout}
            vocaUrl={VOCA_URL}
            showMyEvents={showMyEvents}
            showTeamEvents={showTeamEvents}
            myEventCount={myEventCount}
            teamEventCount={teamEventCount}
            onToggleMyEvents={() => setShowMyEvents((prev) => !prev)}
            onToggleTeamEvents={() => setShowTeamEvents((prev) => !prev)}
            onCloseDrawer={() => setDrawerOpen(false)}
            isDrawer
          />
        </aside>
      </div>

      <SearchModal
        isOpen={searchOpen}
        activeSection={activeSection}
        events={events}
        tasks={tasks}
        taskLists={taskLists}
        onClose={() => setSearchOpen(false)}
        onSelectResult={handleSelectSearchResult}
        onSelectTask={handleSelectTaskFromSearch}
        onCreateFromQuery={(q) => {
          setSearchOpen(false)
          setActiveSection('calendar')
          openCreateModal(selectedDate, 10, q)
        }}
        onCreateTaskFromQuery={(q) => {
          setSearchOpen(false)
          setActiveSection('tasks')
          openCreateTaskModal(undefined, q)
        }}
      />

      <EventModal
        isOpen={eventModalOpen}
        initialEvent={editingEvent}
        defaultDate={modalDefaultDate}
        defaultStartHour={modalDefaultHour}
        defaultTitle={modalDefaultTitle}
        categories={personalCategories}
        defaultCalendarId={dayLabelId}
        onClose={() => setEventModalOpen(false)}
        onSave={handleSaveEvent}
      />

      <TaskModal
        isOpen={taskModalOpen}
        initialTask={editingTask}
        taskLists={taskLists}
        defaultListId={modalDefaultListId}
        defaultDate={selectedDate}
        defaultTitle={modalDefaultTaskTitle}
        onClose={() => setTaskModalOpen(false)}
        onSave={handleSaveTask}
        onDelete={handleDeleteTask}
      />

      <ProfileModal
        isOpen={profileOpen}
        onClose={() => setProfileOpen(false)}
        dailyCapacity={dailyCapacity}
        onChangeDailyCapacity={setDailyCapacity}
        isDark={isDark}
        onToggleTheme={() => setIsDark((prev) => !prev)}
        nickname={me.nickname}
        email={me.email}
        teamName={team?.name ?? null}
        categories={categories.filter((c) => c.id !== 'none')}
        onOpenPanel={setFeaturePanel}
        onLogout={onLogout}
      />

      {/* 기존 기능 화면 (목표·면접·추천·설정·팀 관리) */}
      {featurePanel !== null && (
        <div
          className={`feature-shell${featurePanel === 'team' ? ' feature-shell-wide' : ''}`}
          role="dialog"
          aria-modal="true"
          aria-label="더 보기"
        >
          <div className="feature-shell-inner">
            {featurePanel === 'team' && (
              <TeamPage
                meId={me.id}
                onAddEvent={(date) => {
                  // 팀 관리에서 "내 일정 추가"를 누르면 팀 달력으로 돌아가 일정 만들기 창을 연다.
                  // 팀 달력은 각자의 일정을 모아 보여 주므로, 내 달력에 넣은 일정이 팀원에게 함께 보인다
                  closeFeaturePanel()
                  setScope('team')
                  setActiveSection('calendar')
                  setSelectedDate(date)
                  openCreateModal(date, 10)
                }}
              />
            )}
            {featurePanel === 'goals' && <GoalsPage onBack={closeFeaturePanel} />}
            {featurePanel === 'interview' && <InterviewPage onBack={closeFeaturePanel} />}
            {featurePanel === 'recommend' && <RecommendPage />}
            {featurePanel === 'settings' && <SettingsPage onMeChange={onMeChange} onBack={closeFeaturePanel} />}
            {(featurePanel === 'team' || featurePanel === 'recommend') && (
              <button type="button" className="feature-close" onClick={closeFeaturePanel}>
                닫기
              </button>
            )}
          </div>
        </div>
      )}

      {busy && (
        <div className="fixed bottom-4 right-4 z-50 px-3 py-1.5 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-sm shadow-lg">
          저장 중...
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
