// 이 파일 한눈에 보기: PlannerApp.tsx
// 로그인 뒤 보이는 달력의 중심이에요. App.tsx가 로그인한 회원을 알려 주면, 여기서 필요한 달의
// 정보를 받아 작은 화면 조각(컴포넌트)들에 나눠 줘요. 자식 컴포넌트가 알려 준 클릭·입력도 여기서 처리해요.
//
// [첫 실습으로 일정 하나가 왕복하는 길을 따라가 봐요]
// 예를 들어 12월 12일에 '치과 예약'을 추가하는 상황이에요. 아래 이름을 Ctrl+F 또는 ⌘F로 찾아보세요.
// ① openCreateModal이 날짜와 시각을 정하고 입력 창을 열어요. 창의 모양은 ui/components/EventModal.tsx에 있어요.
// ② 그 창에서 '일정 추가'를 누르면 handleSubmit이 입력을 확인하고 onSave를 불러요.
//    이 파일 맨 아래의 <EventModal ... onSave={handleSaveEvent} />가 두 함수 사이의 연결점이에요.
// ③ handleSaveEvent가 api.ts에 POST /api/schedules/range 요청을 맡겨요. POST는 새 데이터를 보낼 때 쓰는 방식이에요.
// ④ 자바 쪽의 calendar/CalendarController.java가 입력을 확인하고 CalendarService가 저장을 처리해요.
// ⑤ 성공하면 reloadAfterChange가 달력을 다시 읽도록 신호를 보내요. GET /api/calendar로 받은 일정이 personal에 들어와요.
// ⑥ makeEvent가 일정에 색·아이콘을 붙이고, filteredEvents를 거쳐 MonthView가 날짜 칸에 제목을 그려요.
// 처음에는 저장과 다시 읽기 두 군데만 찾아도 좋아요. 저장 실패 때 왜 창을 그대로 두는지도 아래에서 확인해 보세요.
//
// [읽는 순서]
// 파일 앞부분에서 저장값과 화면의 현재 상태를 준비해요. 가운데는 조회·계산·버튼을 눌렀을 때 할 일이에요.
// 마지막 return 아래는 화면 배치예요. 태그 사이에 {selectedDate}처럼 중괄호를 쓰면 자바스크립트 값을 넣을 수 있어요.
// 이렇게 화면 생김새와 자바스크립트를 함께 적는 문법을 JSX라고 해요. .tsx 파일은 값의 종류를 검사하는
// TypeScript까지 같이 써요. 화면을 조립하고 값이 바뀔 때 다시 그리는 일은 React가 맡아요.

// import는 다른 파일의 기능에 이름을 붙여 쓰는 문법이에요. './'는 현재 폴더, type은 값의 모양에 대한 정보예요.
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
// 아래 이름과 파일 이름을 나란히 보세요. MonthView는 월간, WeekTimeGrid는 주간, EventModal은 일정 입력 창이에요.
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

// |는 후보 중 하나를 고른다는 뜻이에요. 예를 들어 featurePanel이 null이면 추가 기능 창을 띄우지 않아요.
type FeaturePanel = 'team' | 'goals' | 'interview' | 'recommend' | 'kokedama' | 'shop' | 'settings' | null
type CalendarScope = 'personal' | 'team'

const sidebarQuery = '(min-width: 56rem)'
const desktopQuery = '(min-width: 64rem)'
type EventPopup = {
  id: string
  revision: number
  trigger: HTMLElement
} & ({ mode: 'menu'; x: number; y: number } | { mode: 'share' | 'copyText' | 'copying' })

// Props는 App.tsx에서 넘겨받는 값의 약속이에요. () => void는 '입력 없이 부르고 결과값을 쓰지 않는 함수'예요.
// Pick은 회원 정보 중 지정한 칸만 고르고 Partial은 그중 일부만 넘길 수 있게 해요. 닉네임만 고칠 때 유용해요.
// notificationSlot에는 부모가 이미 준비한 알림 화면을 넣을 수 있어요.
type Props = {
  me: User
  onLogout: () => void
  onMeChange: (id: number, fields: Partial<Pick<User, 'nickname' | 'situation' | 'useType'>>) => void
  notificationSlot?: ReactNode
}

// 계정이 바뀌면 key도 바뀌어서 전에 열어 둔 입력 칸과 메모리 속 열쇠를 재사용하지 않아요.
function PlannerApp(props: Props) {
  return <LoadPlanner key={props.me.id} {...props} />
}

function LoadPlanner(props: Props) {
  // undefined는 확인 중, null은 이 기기에 안전하게 저장할 수 없는 상태예요.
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
        // 저장소가 막혔거나 암호문이 손상돼도 서버의 일정은 계속 쓸 수 있어요.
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
  const drawerOpen = panel === 'drawer'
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

  // 검색어를 칠 때마다 주소를 기록으로 쌓지 않고 현재 기록만 바꿔요.
  const updateSearchQuery = (query: string) => {
    if (searchOpen) navigate({ search: query }, 'replace')
  }

  // 왼쪽 메뉴, 오른쪽 상세, 작은 화면에서 덮어 펼치는 메뉴의 열림 여부를 따로 관리해요.
  const [desktopSidebarOpen, setDesktopSidebarOpen] = useState(true)
  // lg 이상에서는 오른쪽 일정 패널이 왼쪽 사이드바처럼 접고 펼 수 있는 레일로 붙어 있다.
  // 처음부터 펼쳐 두면 좁은 노트북 화면에서 달력이 답답하므로 xl 이상에서만 펼친 채로 시작한다.
  // lg 미만에서는 일정을 고를 때 시트로 덮는다.
  const [desktopPanelOpen, setDesktopPanelOpen] = useState(() =>
    typeof window === 'undefined' ? false : window.innerWidth >= 1280
  )
  const [isDesktop, setIsDesktop] = useState(() => typeof window !== 'undefined' && window.matchMedia(desktopQuery).matches)
  const [canPinSidebar, setCanPinSidebar] = useState(() => typeof window !== 'undefined' && window.matchMedia(sidebarQuery).matches)
  const sidebarPinned = canPinSidebar && desktopSidebarOpen
  const sidebarExpanded = canPinSidebar ? desktopSidebarOpen : drawerOpen
  // 세 줄 메뉴 버튼의 이름이에요. 넓은 화면은 레일을 접고 펴며, 좁은 화면은 덮는 메뉴를 열어요.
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

  // 아직 응답을 못 받은 달력은 null이에요. team의 undefined는 확인 전, null은 팀이 없거나 조회에 실패한 상태예요.
  // reloadKey는 같은 달이라도 다시 읽도록 바꾸는 숫자예요. 서버의 일정 번호와는 별개예요.
  const [personalMonth, setPersonal] = useState<MonthData | null>(null)
  const [sharedMonth, setTeamMonth] = useState<TeamMonth | null>(null)
  const [team, setTeam] = useState<Team | null | undefined>(undefined)
  const [loadError, setLoadError] = useState('')
  const [reloadKey, setReloadKey] = useState(0)

  // toastMessage는 잠깐 떴다가 사라지는 안내 글이고 busy는 저장 중 표시를 켜요.
  const [toastMessage, setToastMessage] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  // useRef는 .current에 값을 보관해요. useState와 달리 여기에 적는 것만으로 화면을 다시 그리지는 않아요.
  // 추가 시도 번호와 수정 전 판 번호처럼 다음 요청 때 쓸 정보에 알맞아요. editingEvent가 null이면 새 일정이에요.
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

  // 프로필, 일정 도구, 부가 기능 창이 열렸는지 구분해요.
  // 검색 창은 위의 route.search로 열림/닫힘을 정해요.

  // tasks에는 할 일을, taskLists에는 할 일을 묶을 목록을 담아요. activeListFilter는 지금 볼 목록이나 전체·중요 선택이에요.
  // 할 일은 서버(/api/tasks)에 저장해요. 다 읽기 전에는 빈 목록으로 두고, 예전 기기 자료는 처음 한 번만 서버로 옮겨요.
  const [taskLists, setTaskLists] = useState<TaskList[]>([])
  const [tasks, setTasks] = useState<TaskItem[]>([])
  // 서버에서 할 일을 다 읽었는지. 다 읽기 전에는 기기에 빈 값을 덮어쓰지 않아요
  const [tasksReady, setTasksReady] = useState(false)
  // 서버에서 실제로 받아 온 할 일인지. 서버에 닿지 못해 대비본을 보여 주는 동안에는
  // 마감이 지난 할 일을 자동으로 보관하지 않아요 (서버에 저장할 수 없는데 화면만 바뀌면 안 되니까요)
  const [tasksFromServer, setTasksFromServer] = useState(false)
  // 한국 날짜가 바뀌면 마감이 지난 할 일을 다시 살펴보려고 1분마다 오늘 날짜를 확인해요.
  // 같은 날짜면 React가 다시 그리지 않아요.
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

  // 필터는 어떤 항목을 보일지 결정하는 표예요. 처음에는 집중·협업·회복을 모두 보여 줘요.
  // 라벨 번호와 팀원 번호는 서버 응답이 와야 아니까 일단 빈 표 {}를 두고 아래에서 채워요.
  const [visibleLayers, setVisibleLayers] = useState<Record<EnergyLayer, boolean>>({
    focus: true,
    collab: true,
    recovery: true,
  })
  const [calendarChoices, setActiveCalendars] = useState<Record<string, boolean>>({})
  const [memberChoices, setActiveMembers] = useState<Record<string, boolean>>({})
  // 팀 달력에서 "내 일정"과 "팀원 일정"을 따로 켜고 끈다 (구분이 분명하도록)
  const [showMyEvents, setShowMyEvents] = useState(true)
  const [showTeamEvents, setShowTeamEvents] = useState(true)
  // 같은 브라우저에서도 계정별로 할 일, 고정 메모, 보기 설정을 따로 불러와요.
  const walkAdded = initial.walkAdded // 이전 저장 형식 호환용. 달력에는 날짜별 실제 일정만 사용해요.
  const [dailyCapacity, setDailyCapacity] = useState(initial.dailyCapacity)
  // 설정 화면의 화면 모드(기기 설정·라이트·다크)를 달력의 테마와 같은 값으로 써요.
  const isDark = useResolvedAppearance() === 'dark'
  // 한 주가 시작하는 요일도 설정 화면의 값을 그대로 따라요.
  const { preferences } = useSettingsPreferences()
  const weekStartsOn = preferences.weekStartsOn
  const toggleTheme = () => {
    updatePreference('appearance', isDark ? 'light' : 'dark')
  }
  const [showHolidays, setShowHolidays] = useState(initial.showHolidays)
  // 접속 IP 의 나라 공휴일을 서버에서 받아 와요. 서버 답이 도착하면 이 고리가 화면을 다시 그려요.
  // 보이는 해가 바뀌면 그 해의 앞뒤 1년까지 이어서 받아요. 로그인 직후에는 IP 가 바뀌었을 수 있어 새로 확인해요.
  useHolidayRevision()
  const holidayYear = Number(selectedDate.slice(0, 4))
  const holidayLoadedOnce = useRef(false)
  useEffect(() => {
    if (!showHolidays) return
    const force = !holidayLoadedOnce.current
    holidayLoadedOnce.current = true
    void ensureHolidayYear(holidayYear, force)
  }, [holidayYear, showHolidays])
  // D-DAY 배지와 마감 임박 요약을 숨길지. 예전에 저장한 값에 이 설정이 없으면 보이는 쪽(false)이에요
  const [hideDDay, setHideDDay] = useState<boolean>(() => Boolean(initial.hideDDay))
  const [pinnedMemo, setPinnedMemo] = useState(initial.pinnedMemo)

  // '2026-12-12' 중 앞 일곱 글자인 '2026-12'를 뽑아요. 같은 달 안에서 날짜만 바꿀 때는 월 값이 같아요.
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

  // 내 팀 확인
  // useEffect는 화면에 변화가 반영된 뒤 실행할 작업을 등록해요. 맨 아래 [teamReloadKey]는 처음과 이 값이 바뀔 때 실행하라는 뜻이에요.
  // async로 선언한 함수는 await로 서버 응답을 기다리는 동안 브라우저가 다른 작업을 할 수 있어요.
  useEffect(() => {
    let cancelled = false
    async function load() {
      // api 뒤의 <...>는 성공했을 때 예상하는 데이터 모양이에요. result.ok는 성공 여부, result.data는 받은 내용이에요.
      const result = await api<{ team: Team | null }>('GET', '/api/teams/me')
      if (cancelled) return
      if (result.ok && result.data !== null) {
        setTeam(result.data.team)
      } else {
        setTeam(null)
      }
    }
    load()
    // 다음 실행 전이나 화면이 사라질 때 React가 이 정리 함수를 불러요. 늦은 답이 새 화면을 덮지 않게 표시해요.
    // 이미 보낸 요청 자체를 취소하지는 않아요. 응답을 받은 뒤 cancelled를 확인해 무시하는 방식이에요.
    return () => {
      cancelled = true
    }
  }, [teamReloadKey])

  // 할 일은 서버(/api/tasks)에 저장해요. 화면을 열 때 한 번 읽고, 이 기기에 남아 있던 예전 할 일은
  // 서버가 비어 있을 때만 처음 한 번 옮겨요. 서버에 닿지 못하면 기기에 남아 있던 값으로 화면만이라도 보여 줘요.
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
      // 이 기기에 남아 있던 할 일을 서버로 옮겨요. 같은 번호는 서버가 새로 만들지 않으므로
      // 중간에 실패하고 다시 해도 두 개가 생기지 않아요.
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
    // initial은 이 화면을 만들 때 연 기기 저장소의 값이라 계정이 바뀔 때만 다시 읽어요.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [me.id])

  // 개인 달력 한 달 치
  useEffect(() => {
    // 개인 보기가 아닐 때는 여기서 끝내요. 예를 들어 선택일이 12월이면 /api/calendar?month=2026-12로 조회해요.
    // 주소 뒤 ? 다음은 서버에 전하는 조건이에요. 역따옴표 안의 ${month}에 실제 연월 글자가 들어가요.
    if (scope !== 'personal') return
    let cancelled = false
    async function load() {
      setLoadError('')
      const result = await api<MonthData>('GET', `/api/calendar?month=${month}`)
      // 11월을 누른 직후 12월로 넘어가도 뒤늦게 온 11월 응답으로 12월을 덮지 않아요. 실패한 경우에는 오류 문구를 표시해요.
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
    // 팀 보기이고 소속 팀을 알고 있을 때만 요청해요. ||는 어느 하나라도 참인지 확인하고 !team은 팀 값이 없는지를 확인해요.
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
        // 404는 요청한 대상을 찾지 못한 상태예요. 그사이 팀에서 나왔을 수 있으니 내 팀도 다시 물어봐요.
        if (result.status === 404) setTeamReloadKey((n) => n + 1)
      }
    }
    load()
    return () => {
      cancelled = true
    }
  }, [scope, month, reloadKey, team])

  // 서버에 올리는 일정과 별개로, 이 기기의 개인 자료는 열쇠를 받은 경우에만 저장해요.
  // 다른 탭의 변경이나 용량 부족을 만나면 입력은 화면에 두고 저장 실패를 계속 표시해요.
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

  // 서버에 닿지 못할 때를 대비해, 마지막으로 읽은 할 일을 예전 키에도 남겨요.
  // 종 버튼(NotificationBell)은 서버 알림을 받지 못하는 동안 이 값을 읽어 마감을 대신 보여 줘요.
  useEffect(() => {
    if (!tasksReady) return
    try {
      localStorage.setItem(LEGACY_LISTS_KEY, JSON.stringify(taskLists))
      localStorage.setItem(LEGACY_TASKS_KEY, JSON.stringify(tasks))
      localStorage.setItem(LEGACY_TASK_OWNER_KEY, String(me.id))
    } catch {
      // 저장 공간이 막혀 있으면 대비본만 못 남겨요
    }
  }, [me.id, tasksReady, taskLists, tasks])

  // 할 일이 바뀌면 오른쪽 위 종(NotificationBell)이 마감 알림을 바로 다시 세도록 알려요.
  useEffect(() => {
    window.dispatchEvent(new window.Event(TASKS_CHANGED_EVENT))
  }, [tasks])

  // 마감이 지난 할 일은 지우지 않고 하루에 한 번 보관함으로 옮겨요.
  // 서버에 저장하지 못하면 화면에서도 원래대로 되돌려서, 보관한 것처럼 보이지 않게 해요.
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

  // 안내가 있는 동안 2,800밀리초 후 지울 예약을 해요. 새 안내로 바뀌면 이전 예약을 취소해 새 글이 일찍 사라지지 않게 해요.
  useEffect(() => {
    if (!toastMessage) return
    const timer = window.setTimeout(() => setToastMessage(null), 2800)
    return () => window.clearTimeout(timer)
  }, [toastMessage])

  const closeMobileMenu = useEffectEvent(() => closePanel('drawer'))
  // 창을 넓혀 고정 메뉴로 바뀌면 덮어 놓은 메뉴도 닫아요. 다시 좁혔을 때 저절로 열리지 않아요.
  useEffect(() => {
    const sidebar = window.matchMedia(sidebarQuery)
    const desktop = window.matchMedia(desktopQuery)
    const syncSidebar = () => {
      setCanPinSidebar(sidebar.matches)
      if (sidebar.matches) closeMobileMenu()
    }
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

  // 화면을 그리기 직전에 초점을 옮겨요. 첫 화면에서는 옮기지 않고, 다른 창을 열었다면 그 창에 맡겨요.
  useLayoutEffect(() => {
    if (drawerOpen && !wasDrawerOpen.current) {
      drawerCloseButton.current?.focus()
    } else if (!drawerOpen && wasDrawerOpen.current && !eventModalOpen && !taskModalOpen && !searchOpen && !featurePanel) {
      // 메뉴를 연 뒤 기기를 돌렸을 수도 있어요. 지금 보이는 버튼으로 돌아가요.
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

  // 키보드 입력을 듣고 Ctrl+K나 ⌘K로 검색을 열고 닫아요. preventDefault는 브라우저 기본 동작을 막아요.
  // 일정 도구가 열렸을 때는 그 창에 입력을 맡겨요. 이 화면이 사라질 때 키 감시도 해제해요.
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

  // 내 라벨. 팀 달력에서 일정을 만들 때도 이 라벨만 고를 수 있다 (남의 라벨 번호는 쓸 수 없다)
  // 라벨 이름과 '비공개 일정' 같은 글자가 아래 계산 결과에 들어가요. 언어가 바뀌면 다시 계산하도록 대괄호 안에 함께 적어요.
  const personalCategories = useMemo<CalendarCategoryConfig[]>(
    () => calendarLabels(personal).labels.map(categoryFromLabel),
    // oxlint-disable-next-line react-hooks/exhaustive-deps
    [personal, language]
  )

  // useMemo는 아래 [ ] 안의 입력들이 그대로면 지난 계산 결과를 다시 쓸 수 있게 해요.
  // 개인 보기에서는 내 라벨만, 팀 보기에서는 여러 사람의 라벨을 모아 표시용 선택지로 바꿔요.
  const choices = useMemo(() => calendarLabels(personal), [personal])
  const categories = useMemo<CalendarCategoryConfig[]>(() => {
    if (scope === 'team') {
      if (!teamMonth) return []
      // Set은 중복 없이 값을 담는 자료 구조예요. 앞에서 모은 번호면 continue로 다음 라벨을 봐요.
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

  // 개인 달력에는 나만, 팀 달력에는 팀원을 넣어요. map은 회원 한 명마다 화면용 이름표를 하나씩 만들어요.
  const members = useMemo<MemberConfig[]>(() => {
    if (scope === 'team' && team) {
      return team.members.map((member, index) => memberFromUser(member, index, member.id === me.id))
    }
    return [memberFromUser(me, 0, true)]
  // oxlint-disable-next-line react-hooks/exhaustive-deps
  }, [scope, team, me, language])

  // 처음 본 라벨과 팀원은 바로 표시해요. ??는 선택 기록이 없을 때만 오른쪽 값을 써요.
  // 사용자가 직접 끈 false도 기억하므로 다음 달로 이동해도 다시 켜지지 않아요.
  const activeCalendars = useMemo(() => Object.fromEntries(
    categories.map(({ id }) => [id, calendarChoices[id] ?? true]),
  ), [categories, calendarChoices])
  const visibleDayLabels = useMemo(() => scope === 'personal'
    ? choices.dayLabels.filter(d => activeCalendars[String(d.labelId)]) : [], [scope, choices, activeCalendars])
  const activeMembers = useMemo(() => Object.fromEntries(
    members.map(({ id }) => [id, memberChoices[id] ?? true]),
  ), [members, memberChoices])

  // 캘린더 부품들이 현재 라벨·팀원 설정을 쓰게 한다
  setCalendarConfig(categories, members)

  // 서버 자료를 여러 달력에서 공통으로 쓸 CalendarEvent 목록으로 바꾸는 곳이에요. 변환 과정은 ui/data/serverEvents.ts에 있어요.
  const storedEvents = useMemo<CalendarEvent[]>(() => {
    if (scope === 'team') {
      if (!teamMonth) return []
      const list: CalendarEvent[] = []
      for (const member of teamMonth.members) {
        // 팀원 한 명의 일정을 순번과 함께 꺼내요. 가려진 일정은 번호가 없어서 날짜·시각·순번으로 화면용 이름을 만들어요.
        // 팀 카드 이름은 t-로 시작해요. 옛 개인 메모를 넘기지 않도록 메모 인수에 빈 객체 {}를 줘요.
        for (const [position, schedule] of member.schedules.entries()) {
          const label = labelForTeam(member, schedule)
          const key = schedule.id === null ? `hidden-${schedule.date}-${schedule.startTime}-${position}` : String(schedule.id)
          list.push(makeEvent(schedule, label, String(member.userId), {}, `t-${member.userId}-${key}`))
        }
      }
      return list
    }
    // 개인 일정은 시작 날짜에 달린 라벨을 찾아 함께 넘겨요. 예를 들어 서버 번호 17은 여기서 's-17'이라는 화면용 이름을 얻어요.
    if (!personal) return []
    return personal.schedules.map((schedule) => {
      const label = labelOn(choices.labels, choices.dayLabels, schedule.date)
      return makeEvent(schedule, label, String(me.id), {}, `s-${schedule.id}`, choices.normalizeLabelId, choices.labels)
    })
  // oxlint-disable-next-line react-hooks/exhaustive-deps
  }, [scope, teamMonth, personal, choices, me.id, language])

  // 팀 달력에서 내 일정/팀원 일정을 따로 보이거나 숨긴다. 내 달력에서는 그대로 전부 보인다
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

  // 일요일부터 토요일까지 날짜를 구하고 보이는 일정과 마감할 일을 합쳐 주간·하루 부담을 계산해요.
  // 예상 부담의 단위는 스푼이에요. 자세한 산식은 ui/utils/calendarUtils.ts의 calculateDaySpoons에 있어요.
  const weeklyStats = useMemo(
    () => calculateWeekSpoons(filteredEvents, weekDates, dailyCapacity, tasks),
    [filteredEvents, weekDates, dailyCapacity, tasks]
  )
  const selectedDaySummary = useMemo(
    () => calculateDaySpoons(filteredEvents, selectedDate, dailyCapacity, tasks),
    [filteredEvents, selectedDate, dailyCapacity, tasks]
  )
  // 그날에 걸친 여러 날 일정도 목록에 넣어요. 선택한 번호를 못 찾으면 상세에 보여 줄 일정은 null이에요.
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

  // 한 주의 처음 네 날(일~수) 중 한 날이라도 걸친 집중 일정을 세요. some은 한 번이라도 조건에 맞으면 true여서 여러 날짜리도 한 건이에요.
  const focusCountBeforeThu = useMemo(() => {
    const earlyWeekDates = weekDates.slice(0, 4)
    return filteredEvents.filter(
      (ev) => !ev.isAllDay && ev.layer === 'focus' && earlyWeekDates.some((iso) => eventSliceOnDay(ev, iso) !== null)
    ).length
  }, [filteredEvents, weekDates])

  // 내가 고른 날에 이미 붙은 라벨 번호예요. 팀 보기이거나 아직 붙이지 않았으면 null을 줘요.
  const dayLabelId = useMemo(() => {
    if (scope !== 'personal' || !personal) return null
    const found = choices.dayLabels.find((d) => d.date === selectedDate)
    return found ? String(found.labelId) : null
  }, [scope, personal, choices, selectedDate])

  // 팀 달력의 오른쪽 패널: 고른 날짜에 팀원마다 붙인 라벨 (읽기만)
  const teamDayLabels = useMemo(() => {
    if (scope !== 'team' || !teamMonth) return []
    // 팀원별로 날짜 라벨과 이름표를 찾아 하나로 묶어요. ?.는 앞 값이 없을 때 멈추고 ??는 빈 결과에 기본값을 줘요.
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

  // 완료한 할 일만 남기고 길이(length)를 재서 상단에 표시할 개수를 구해요.
  const taskCompletedCount = useMemo(() => tasks.filter((t) => t.completed).length, [tasks])

  // 달력에서 할 일로 바꾸면 이전에 보던 일정 선택을 풀어요. 위쪽 주 메뉴라서 주소도 /task/ 로 바꿔요.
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

  // 할 일에서는 보던 달력으로만 전환해요. 달력에서는 앱을 다시 열어 한국 시간 오늘의 개인 월간 보기로 돌아가요.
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

  // 예를 들어 id가 '7'이면 [id]는 표의 '7' 칸이에요. 다른 칸은 복사하고 그 값만 !로 뒤집어요.
  const handleToggleCalendar = (id: string) => {
    setActiveCalendars((prev) => ({ ...prev, [id]: !(prev[id] ?? true) }))
  }

  // 팀원 한 명만 보이거나 숨겨지게 해요. 팀 가입 상태는 그대로예요.
  const handleToggleMember = (id: string) => {
    setActiveMembers((prev) => ({ ...prev, [id]: !(prev[id] ?? true) }))
  }

  // 선택 기록을 비우면 모든 팀원이 기본값인 표시 상태로 돌아와요.
  const handleResetMembers = () => setActiveMembers({})

  // 오늘 버튼을 누른 시점의 날짜를 다시 구해요.
  const monthlyNavigation = viewMode === 'month' || viewMode === 'agenda'
  function jumpDate(iso: string) {
    if (iso < '1900-01-01' || iso > '2999-12-31') {
      setToastMessage(tr('1900년부터 2999년까지 이동할 수 있어요.'))
      return
    }
    // 위쪽 주 메뉴(오늘·이전·다음·날짜 이동)라서 주소에도 선택 날짜를 남겨요.
    navigate({ date: iso })
    setSelectedEventId(null)
    if (!isDesktop) closePanel('inspector')
  }
  const handleToday = () => jumpDate(zonedClock(Date.now(), timeZone).slice(0, 10))

  // 이전 버튼은 월간은 한 달, 일간은 하루, 주간은 일주일을 빼요. d에는 바꾸기 직전의 선택일이 들어와요.
  const handlePrev = () => {
    jumpDate(monthlyNavigation ? addMonths(selectedDate, -1) : addDays(selectedDate, viewMode === 'day' ? -1 : -7))
  }

  // 다음 버튼은 같은 단위만큼 앞으로 가요. 연월이 달라지면 위의 달력 조회 작업도 다시 실행돼요.
  const handleNext = () => {
    jumpDate(monthlyNavigation ? addMonths(selectedDate, 1) : addDays(selectedDate, viewMode === 'day' ? 1 : 7))
  }

  // 버튼 이름과 동작이 같은 기준을 써야 태블릿에서 닫힌 메뉴를 '접기'로 잘못 읽지 않아요.
  const handleToggleSidebar = () => {
    if (canPinSidebar) setDesktopSidebarOpen((prev) => !prev)
    else if (drawerOpen) closePanel('drawer')
    else openPanel('drawer')
  }

  // 팀 달력의 일정 번호(t-내번호-일정번호)에서 내 일정 번호만 꺼낸다.
  // 남의 일정이거나 번호가 없으면(비공개 일정) null → 고치거나 지울 수 없다
  const myScheduleIdFromEvent = (eventId: string): number | null => {
    const prefix = `t-${me.id}-`
    if (!eventId.startsWith(prefix)) return null
    const rest = eventId.slice(prefix.length)
    return /^\d+$/.test(rest) ? Number(rest) : null
  }

  // 새 일정 창을 준비해요. 값을 생략하면 선택한 날 오전 10시, 빈 제목이에요. 팀 달력에서 눌러도 내 달력에 추가해요.
  const openCreateModal = (dateIso = selectedDate, hour = 10, defaultTitle = '', copy?: CalendarEvent) => {
    // 팀 달력에서도 "팀 일정"을 따로 만들지 않고, 내 달력에 넣은 일정이 팀원에게 함께 보인다
    // 전에 저장하려던 내용과 판 번호를 비워 새 작성으로 시작해요. 검색어로 추가했다면 그 글자가 기본 제목이 돼요.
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

  // 수정은 내 달력에서만 해요. 여러 날 중 가운데 날을 눌러도 원본 ID로 기간 전체를 찾아야 해요.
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

  // 월간·주간에 잘려 보인 구간이 아니라 서버에서 받은 개인 일정 한 건을 사용해요.
  // 다른 계정이나 팀 화면, 다시 읽으면서 바뀐 일정에 작업하지 않도록 번호와 판을 다시 확인해요.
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
  // 필터나 원본이 바뀐 뒤 다시 돌아와도 예전 메뉴를 되살리지 않아요.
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
      // 브라우저가 클립보드를 막으면 복사됐다고 표시하지 않고 직접 선택할 수 있게 해요.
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

  // 할 일을 어디에 담을지 정해요. 지정된 목록 → 현재 보고 있는 실제 목록 → 첫 목록 순으로 고르고 '전체'와 '중요'는 건너뛰어요.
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

  // 이미 있는 할 일과 그 목록을 넘기면 같은 TaskModal이 수정 창으로 열려요.
  const openEditTaskModal = (task: TaskItem) => {
    setEditingTask(task)
    setModalDefaultListId(task.listId)
    setModalDefaultTaskTitle('')
    openPanel('task')
  }

  // 일정이 없으면 선택만 해제해요. 있으면 누른 날을 우선하고, 그 정보가 없다면 현재 날짜에 걸쳐 있는지 확인해요.
  // 예를 들어 11~13일 여행의 12일 칸을 눌렀을 때 11일로 갑자기 옮겨 가지 않게 해요.
  const handleSelectEventAndFocus = (ev: CalendarEvent | null, visibleDate?: string) => {
    if (!ev) {
      setSelectedEventId(null)
      return
    }
    navigate({ date: visibleDate ?? (eventSliceOnDay(ev, selectedDate) ? selectedDate : ev.date) }, 'replace', false)
    setSelectedEventId(ev.id)
    openInspector()
  }

  // 일정을 골랐을 때 분류·라벨을 켜고 상세를 열어요. syncUrl은 검색 결과처럼 위쪽 주 메뉴에서 왔을 때만 참이에요.
  const focusCalendarEvent = (event: CalendarEvent, visibleDate: string, syncUrl: boolean) => {
    // 검색 결과는 할 일 화면에서 열렸을 수도 있으므로 달력 화면으로 돌아오고 검색도 함께 닫아요.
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

  // 검색한 일정이 보이도록 달력으로 돌아와 날짜를 선택해요. 검색은 위쪽 주 메뉴라서 결과 날짜를 주소에도 남겨요.
  // 뒤로 가기로 찾기 전 화면에 돌아갈 수 있어요.
  const handleSelectSearchResult = (event: CalendarEvent, visibleDate = event.date) => {
    searchToInspector.current = true
    focusCalendarEvent(event, visibleDate, true)
  }

  // 사이드 메뉴에서 일정을 골랐을 때는 날짜만 화면에서 바꾸고 주소는 그대로 둬요.
  const handleSelectSidebarEvent = (event: CalendarEvent) => {
    focusCalendarEvent(event, event.date, false)
  }

  // 할 일을 검색했다면 해당 목록으로 옮겨 수정 창을 열어요.
  const handleSelectTaskFromSearch = (task: TaskItem) => {
    navigate({ section: 'tasks', search: null })
    setActiveListFilter(task.listId)
    openEditTaskModal(task)
  }

  // 숫자를 1 올려 위의 useEffect가 달력을 다시 요청하게 해요. 이 함수를 await해도 조회 응답이 올 때까지 기다리는 건 아니에요.
  async function reloadAfterChange() {
    setReloadKey((n) => n + 1)
  }

  // 편집 화면의 기타는 -1이지만 옛 데이터의 비교·삭제에는 실제 서버 번호를 씁니다.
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

  // [중요] EventModal.tsx가 입력한 일정과 수정할 번호(있을 때만)를 넘겨요.
  async function handleSaveEvent(data: Omit<CalendarEvent, 'id'>, existingId?: string, dayLabelPicked = false, other?: DayCustomization, repeat?: RepeatDraft): Promise<boolean | string | null> {
    const series = existingId ? editingSeries : null
    const range = series ? await askScope(series, false, memoNotice(series.schedule, data.notes ?? '', Boolean(data.memoShared))) : null
    if (series && !range) return null
    // 고른 라벨은 이 일정에만 저장하고 날짜 라벨은 바꾸지 않아요. null은 따로 정한 라벨을 뗐다는 뜻이라 번호 0을 보내요.
    const occurrenceLabel = data.occurrenceLabel === null ? { labelId: 0 } : selectedLabel(dayLabelPicked, data.calendarId, other)
    const rule = repeat && { ...repeat, occurrenceLabel }
    setBusy(true)
    setLoadError('')
    // payload는 서버에 보낼 내용을 묶은 객체예요. 화면용 색·아이콘은 보내지 않고 메모는 notes에서 memo로 이름을 맞춰요.
    // 종료 날짜가 없으면 시작일을 써요. 종료 시각이 비어 있으면 null을 보내서 종료 미정이라는 뜻을 보존해요.
    const payload = {
      date: data.date, endDate: data.endDate ?? data.date,
      startTime: data.startTime, endTime: data.endTime || null,
      title: data.title, remindMinutes: data.remindMinutes ?? null, privateToMe: Boolean(data.privateToMe),
      memo: data.notes, memoShared: Boolean(data.memoShared), address: data.address ?? '',
      meetingUrl: data.meetingUrl ?? '', eventColor: data.eventColor ?? '',
      ...(!series && !repeat && { occurrenceLabel }),
    }
    // 추가 요청의 답을 받지 못해 똑같은 내용을 다시 보낼 때는 requestIds.ts가 같은 요청 번호를 돌려줘요. 중복 저장을 막기 위한 번호예요.
    if (!existingId) createAttempt.current = pendingRequest(createAttempt.current, { payload, repeat: rule })
    // 수정이라면 's-17'에서 17을 꺼내 PUT과 판 번호를 보내요. 새 일정은 POST와 요청 번호를 보내요.
    // 예를 들어 '치과 예약' 추가는 자바의 CalendarController.createSchedule로 이어져요. 주소 /api/schedules/range를 검색해 보세요.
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
    // 실패하면 저장 중 표시를 내리고 서버가 알려 준 이유를 보여 줘요. 다른 곳에서 먼저 고친 경우에는 달력도 다시 읽어요.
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
    // 여기까지 왔으면 일정 저장은 성공했어요. 다음에 새로 만들 일정은 새 요청 번호를 받아야 하니 기존 번호를 비워요.
    const saved = result.data
    createAttempt.current = null
    // 수정 뒤에도 선택일이 일정에 포함되면 그대로 두고, 벗어나면 시작일로 옮겨요. 서버가 준 진짜 번호로 상세를 열어요.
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

  // 휴지통으로 옮기기 전 개인 일정인지, 지금 가진 원본에서 찾을 수 있는지 확인해요.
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
    // 여러 날에 걸치면 전 기간이 영향을 받는다고 알려요. 취소하면 여기서 끝나요.
    // 삭제도 판 번호를 보내 오래된 화면에서 지우는 실수를 막아요.
    const period = original.endDate && original.endDate !== original.date ? tr(' ({0} ~ {1}) 전체', original.date, original.endDate) : ''
    if (!window.confirm(tr('\'{0}\'{1} 일정을 휴지통으로 옮길까요? 30일 동안 복원할 수 있어요.', original.title, period))) return
    setBusy(true)
    const result = await api<null>('DELETE', `/api/schedules/${id}?revision=${original.revision}`)
    setBusy(false)
    // 이미 없어졌거나 다른 곳에서 수정했다면 새로 읽어요. 성공한 경우에만 아래에서 실행 취소를 제안해요.
    if (!result.ok) {
      setToastMessage(result.message)
      if (result.status === 404 || result.code === 'SCHEDULE_CHANGED') await reloadAfterChange()
      return
    }
    setSelectedEventId(null)
    if (!isDesktop) closePanel('inspector')
    // 휴지통에 들어가며 판 번호도 하나 올라가요. 되돌리기에 성공하면 이때 넘긴 함수가 다시 읽기 신호를 보내요.
    offerTrashUndo(id, original.revision + 1, () => { void reloadAfterChange() }, original)
    await reloadAfterChange()
  }

  // 산책 버튼은 선택한 날 15:30~15:50을 바로 등록해요. 서버의 성공 응답이 온 뒤에만 walkAdded 표시를 켜요.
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

  // 옆 메뉴에서 산책을 추가했다면 팀 달력에서도 내 일정으로 넣어요. void는 작업을 시작하되 이 자리에서 결과를 기다리지 않는다는 표시예요.
  const handleSidebarRecovery = () => {
    // 팀 달력에서도 회복 일정은 내 달력에 들어가고, 팀원에게 함께 보인다
    void quickAddRecovery()
  }

  // 원본이 끝나는 시점에 15분짜리 휴식 일정을 별도로 추가해요. 예를 들어 23:55에 끝나면 다음 날 00:10까지예요.
  async function handleAddRestBuffer(targetEvent: CalendarEvent) {
    if (scope === 'team' && myScheduleIdFromEvent(targetEvent.id) === null) {
      setToastMessage(tr('휴식 버퍼는 내 일정에만 붙일 수 있어요.'))
      return
    }
    // ui/utils/restBuffer.ts가 종료 미정이나 종일 등으로 시각을 정할 수 없으면 null을 줘요. 이때는 요청을 보내지 않아요.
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

  // [할 일 관리] 할 일은 서버(/api/tasks)에 저장해요.
  // 화면을 먼저 바꿔 보여 주고, 서버가 받으면 돌려준 값으로 다시 맞춰요. 서버가 받지 않으면
  // 보여 주던 것을 저장 전 값으로 되돌려서, 저장된 것처럼 보이지 않게 해요.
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

  // 완료 여부를 뒤집어 서버에 저장해요. 이제 다 한 일은 보관함으로 옮겨서 할 일 목록에서 사라져요.
  // 다시 열면(completed -> false) 보관도 함께 풀려 목록으로 돌아와요.
  const handleToggleTask = (taskId: string) => {
    const task = tasks.find((t) => t.id === taskId)
    if (!task) return
    if (!task.completed) {
      persistTask({ ...task, completed: true, archivedAt: Date.now(), archiveReason: 'completed' })
    } else {
      persistTask({ ...task, completed: false, archivedAt: undefined, archiveReason: undefined })
    }
  }

  // 완료 여부는 그대로 두고 중요 표시만 반대로 바꿔요.
  const handleToggleStar = (taskId: string) => {
    const task = tasks.find((t) => t.id === taskId)
    if (task) persistTask({ ...task, starred: !task.starred })
  }

  // 큰 할 일 안에 작은 할 일 배열이 있어요. 먼저 바깥 할 일을 찾고 그 안에서 작은 일 하나의 완료만 바꿔요.
  const handleToggleSubtask = (taskId: string, subtaskId: string) => {
    const task = tasks.find((t) => t.id === taskId)
    if (!task) return
    persistTask({
      ...task,
      subtasks: task.subtasks.map((st) => (st.id === subtaskId ? { ...st, completed: !st.completed } : st)),
    })
  }

  // 제목만 적어 빠르게 추가할 때 목록의 색으로 기본 분류와 부담을 정해요. 마감일은 현재 선택일로 채워요.
  const handleQuickAddTask = (listId: string, title: string) => {
    const list = taskLists.find((l) => l.id === listId)
    const layer: EnergyLayer =
      list?.color === 'tertiary' ? 'recovery' : list?.color === 'secondary' ? 'collab' : 'focus'
    const spoons = layer === 'recovery' ? -1 : 1.5
    // newRequestId()는 겹치지 않는 요청 번호를 만들어요. 여기서는 할 일 이름표의 일부로 써요.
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

  // 자세한 입력 창에서 온 값이에요. 기존 번호가 있으면 새 입력만 덮어써서 만든 시각과 번호를 유지해요.
  // 새 할 일이면 번호를 만들어 서버에 넣어요.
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

  // 번호가 다른 할 일만 남기면 고른 하나가 사라져요. 서버 일정의 휴지통에는 들어가지 않아요.
  // 서버가 지우지 못하면(이미 지워진 404는 빼고) 목록에 되돌려요.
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

  // 보관함에서 꺼내요. 다 해서 보관한 일은 다시 할 일로 되돌리고, 마감이 지나 보관한 일은 그대로 둬요.
  // 마감일은 보관할 때 지우지 않았으므로 복원하면 원래 날짜가 다시 보여요.
  const handleRestoreTask = (shown: TaskItem) => {
    // 화면의 할 일은 예시 글자가 번역돼 있을 수 있어요. 저장에는 원래 내용을 써요.
    const task = tasks.find((t) => t.id === shown.id) ?? shown
    const completed = task.archiveReason === 'completed' ? false : task.completed
    persistTask({ ...task, completed, archivedAt: undefined, archiveReason: undefined })
    setToastMessage(tr('보관함에서 복원했어요.'))
  }

  // 새 목록을 만들어요. TaskList['color']는 이미 정해 둔 목록 색의 허용 범위를 가져와요.
  // 서버가 받지 못하면 화면에서도 지워요.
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

  // 마지막 목록 하나는 남겨요. 목록을 지우면 그 목록 안의 할 일도 같이 제거하고, 보던 목록이 사라지면 전체로 돌아가요.
  // 서버가 지우지 못하면 목록과 할 일을 함께 되돌려요.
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

  // 사용자 아이콘에서 여는 계정 설정은 달력 위의 가운데 창으로 띄워요.
  // 닫으면 초점을 다시 사용자 아이콘으로 돌려놓아 키보드로도 이어서 쓸 수 있게 해요.
  const openSettings = () => {
    openPanel('account')
  }
  const closeSettings = () => {
    closePanel('account')
    window.setTimeout(() => {
      document.querySelector<HTMLElement>('header button[aria-label="설정 및 프로필"]')?.focus()
    }, 0)
  }

  // 팀 관리 창을 닫으면 그사이 가입·탈퇴했을 수 있어 소속을 다시 확인해요.
  const closeFeaturePanel = () => {
    closePanel(panel)
  }

  // 달력 칸이나 오른쪽 날짜 패널에서 고른 날짜예요.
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
  // 예전 기기 설정의 단일 플래그 대신 해당 날짜에 실제 저장된 산책이 있는지 확인해요.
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

  // 작은 프로필 그림에는 닉네임의 맨 앞을 쓰고 꺼낼 글자가 없으면 '나'라고 써요.
  const profileInitial = me.nickname.slice(0, 1) || tr('나')

  // [화면 조립] 아래 <TopBar ... /> 같은 대문자 태그는 다른 파일에서 가져온 컴포넌트예요.
  // onPrev={handlePrev}는 지금 실행하지 않고, 버튼을 누르면 실행할 함수를 건네는 문법이에요.
  // 원하는 기능을 찾을 때는 화면 태그의 on... 이름을 보고 중괄호 안 함수 이름을 위로 찾아가 보세요.
  return (
    <div className="h-screen supports-[height:100dvh]:h-dvh flex flex-col bg-light-surface dark:bg-dark-surface text-light-on-surface dark:text-dark-on-surface overflow-hidden font-body antialiased">
      {/* 상단 바에 현재 날짜와 할 일 개수, 주간 합계 등을 보내요. 오늘·이전·다음 버튼은 위에서 만든 함수를 받아요. */}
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

      {/* inert가 켜지면 보이지 않는 메뉴나 덮인 달력 안의 버튼까지 Tab 키로 이동하지 않아요. */}
      <div className="flex-1 flex min-h-0 relative" inert={drawerOpen || featurePanel !== null || searchOpen || settingsOpen}>
        {/* 왼쪽 고정 메뉴예요. 접혔을 때는 아이콘만 남겨요. aria-label은 화면을 읽어 주는 도구에 버튼의 뜻을 알려 줘요. */}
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
              {/* 같은 + 버튼이라도 현재 탭에 따라 할 일 창이나 일정 창을 열어요. */}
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

              {/* 할 일 탭은 전체·중요 선택, 달력 탭은 각 라벨 표시 여부와 회복 시간 추가를 보여 줘요. */}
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

            {/* 펼친 메뉴에는 SidebarContent를 넣어요. 달력을 바꿀 때 이전 달력의 상세 선택은 해제해요. */}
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
          {/* 일정 도구에서 반복·휴지통 등을 처리해요. 개인 일정의 s- 접두사를 떼어 번호만 넘기고, 바뀐 뒤에는 다시 읽어요. */}
          {activeSection === 'calendar' && (
            <div className="flex items-center justify-between lg:justify-end gap-1 px-2 sm:px-3 py-1 border-b border-light-outline-variant/40 dark:border-dark-outline-variant/40">
              {/* PC 상단에 있는 이전·다음 버튼을 휴대폰에서도 같은 단위로 움직여요. */}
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
          {/* 팀 조회 전(undefined)과 팀을 확인하지 못한 경우(null)를 구별해요. 안쪽 클릭은 바깥의 닫기 동작까지 전달되지 않게 해요. */}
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

          {/* 팀 달력: 내 일정과 팀원 일정을 따로 켜고 끈다 (구분을 분명히) */}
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

          {/* 가운데 화면의 큰 갈림길이에요. 할 일 탭은 TasksView에 그릴 자료와 저장·삭제 동작을 넘겨요. 나머지는 달력이에요. */}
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
          {/* 달력에서 하단 버튼을 별도 줄에 두어 작은 화면에서도 일정 위를 가리지 않아요. */}
          <div className={activeSection === 'calendar' ? 'shrink-0 flex items-center gap-2 px-2 py-2 md:px-4 md:py-3' : ''}>
            {activeSection === 'calendar' && (
              <BottomCapacityDock
                selectedDate={selectedDate}
                summary={selectedDaySummary}
                dailyCapacity={dailyCapacity}
                walkAdded={hasWalk}
                onAcceptSuggestedWalk={quickAddRecovery}
                onQuickAddRecovery={quickAddRecovery}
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

        {/* 선택한 날과 일정 상세를 보여 줘요. 팀 보기면 readOnly를 켜고, 개인 보기의 라벨 선택·수정·삭제는 위의 함수들과 연결해요. */}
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

      {/* Mobile drawer */}
      {/* 작은 화면 메뉴에도 같은 SidebarContent를 사용해요. 메뉴 바깥을 클릭하면 닫고 안쪽 클릭은 전파를 멈춰요. */}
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

      {/* 검색은 현재 달 자료와 서버 검색을 구분해요. 다른 달 또는 다른 팀의 임시 자료가 섞이지 않도록 일치할 때만 events를 넘겨요.
          검색 결과를 고르면 찾은 날짜(matchDate)로 가고, 검색어로 새로 만들면 그 글자가 제목 칸에 들어가요. */}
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

      {/* 일정 저장의 연결점이에요. 창에서 onSave를 호출하면 이 파일의 handleSaveEvent가 실행돼요. */}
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

      {/* 할 일 창은 별도의 handleSaveTask로 연결돼요. 캘린더의 일정 저장 요청과 나란히 비교해 보세요. */}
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

      {/* 프로필 창에는 로그인 정보와 화면 설정을 넘겨요. 하루 기준량·테마가 바뀌면 이 화면의 상태도 바뀌어요. */}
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

      {/* 사용자 아이콘에서 연 계정 설정 창이에요. 다른 모달처럼 달력 위에 가운데로 떠요. */}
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

      {/* 기존 기능 화면 (목표·면접·추천·설정·팀 관리) */}
      {/* 메뉴에서 선택한 이름과 같은 기능만 그려요. 예를 들어 'goals'면 GoalsPage를 열고 뒤로 가기로 닫을 수 있어요. */}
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
                  // 팀 관리에서 "내 일정 추가"를 누르면 팀 달력으로 돌아가 일정 만들기 창을 연다.
                  // 팀 달력은 각자의 일정을 모아 보여 주므로, 내 달력에 넣은 일정이 팀원에게 함께 보인다
                  setTeamReloadKey(n => n + 1)
                  navigate({ section: 'calendar', date }, 'replace', true, 'team')
                  openCreateModal(date, 10)
                }}
              />
            )}
            {featurePanel === 'goals' && <GoalsPage onBack={closeFeaturePanel} />}
            {featurePanel === 'interview' && <InterviewPage onBack={closeFeaturePanel} />}
            {featurePanel === 'shop' && <ShopPage onBack={closeFeaturePanel} onOpenKokedama={() => openFeaturePanel('kokedama')} onSpoonsChange={setSpoonStatus} />}
            {featurePanel === 'kokedama' && <KokedamaPage onBack={closeFeaturePanel} onOpenShop={() => openFeaturePanel('shop')} />}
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

      {/* busy가 참인 동안만 진행 중임을 알려요. 아래의 status는 성공 또는 실패 안내를 화면 읽기 도구에도 전달해요. */}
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

// App.tsx가 이 파일에서 기본으로 가져가는 화면이에요.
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
