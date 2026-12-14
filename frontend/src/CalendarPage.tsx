import { useCallback, useEffect, useRef, useState, useSyncExternalStore, type CSSProperties } from 'react'
import { createPortal } from 'react-dom'
import { clearedAfterAdd, readAddDraft, type AddDraft, type AddFormValues } from './addForm'
import { api, getCurrentUserId, isStale } from './api'
import DayLabelPicker from './DayLabelPicker'
import { inMonthView, koreanDate, monthKey, schedulesOn, showsOn, sortByTime, todayKey } from './dates'
import { loadDraft, saveDraft, SCHEDULE_DRAFT } from './drafts'
import { msUntilSeoulMidnight } from './koreaTime'
import { colorOf } from './labelColors'
import MiniCalendar from './MiniCalendar'
import MonthGrid from './MonthGrid'
import MonthNav from './MonthNav'
import { pendingRequest } from './requestIds'
import type { ScheduleEditValues } from './ScheduleFields'
import ScheduleForm from './ScheduleForm'
import ScheduleList from './ScheduleList'
import type { DayLabel, MonthData, Schedule } from './types'
import BatchDates from './BatchDates'
import { registerBatch, type BatchSelection } from './batchRegistration'
import CalendarTools from './CalendarTools'
import './PlannerCalendar.css'
import './CalendarActions.css'

const compactSidebar = '(max-width: 1099px)'
const emptyBatch: BatchSelection = { dates: [], labelId: null }
const smallScreen = '(max-width: 700px)'
function watchSmallScreen(notify: () => void) {
  const media = window.matchMedia(smallScreen)
  media.addEventListener('change', notify)
  return () => media.removeEventListener('change', notify)
}
function watchWidth(notify: () => void) {
  const media = window.matchMedia(compactSidebar)
  media.addEventListener('change', notify)
  return () => media.removeEventListener('change', notify)
}

function PlannerIcon({ name, size = 18 }: { name: 'left' | 'right' | 'plus' | 'calendar' | 'clock' | 'tag'; size?: number }) {
  const paths = {
    left: 'm14.5 5-7 7 7 7', right: 'm9.5 5 7 7-7 7', plus: 'M12 4v16M4 12h16',
    calendar: 'M4 7a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2ZM4 10h16M8 3v4m8-4v4',
    clock: 'M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0ZM12 7v5l3.5 2',
    tag: 'M3.5 4h8l9 9-7.5 7.5-9.5-9.5ZM8 8h.01',
  }
  return <svg width={size} height={size} aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.65" strokeLinecap="round" strokeLinejoin="round"><path d={paths[name]} /></svg>
}

// 내 캘린더. 날짜를 고르고, 라벨을 붙이고, 시간이 있는 일정을 넣는다.
// 이 파일은 한 달 치 데이터와 서버 요청(붙이기·넣기·고치기·지우기)을 맡고,
// 화면 조각은 DayLabelPicker(라벨 고르기), ScheduleList(일정 목록·고치기 칸), ScheduleForm(일정 추가 칸)이 그린다
function CalendarPage() {
  const today = todayKey()
  const small = useSyncExternalStore(watchSmallScreen, () => window.matchMedia(smallScreen).matches, () => false)
  const maxVisibleEvents = small ? 1 : 3
  const [context, setContext] = useState<{ date: string; x: number; y: number } | null>(null)
  const [batch, setBatch] = useState<BatchSelection>(emptyBatch)
  const [batchNotice, setBatchNotice] = useState('')
  const closeContext = useCallback(() => setContext(null), [])
  const [year, setYear] = useState(() => Number(today.slice(0, 4)))
  const [month, setMonth] = useState(() => Number(today.slice(5, 7)) - 1)
  const [selected, setSelected] = useState(today)
  // 포털의 목적지는 같은 커밋에서 셸이 만든다. 독립 화면에서는 본문 위에 그대로 표시한다.
  const [toolbarHost, setToolbarHost] = useState<HTMLElement | null>(null)
  const connectToolbar = useCallback((node: HTMLDivElement | null) => {
    if (node) setToolbarHost(node.ownerDocument.getElementById('calendar-toolbar'))
  }, [])
  const compact = useSyncExternalStore(watchWidth, () => window.matchMedia(compactSidebar).matches, () => false)
  const [leftChoice, setLeftChoice] = useState<boolean | null>(null)
  const leftOpen = leftChoice ?? !compact
  const [rightOpen, setRightOpen] = useState(true)
  const addBox = useRef<HTMLDetailsElement>(null)
  const dayBox = useRef<HTMLElement>(null)
  const [focusAdd, setFocusAdd] = useState(0)
  useEffect(() => {
    if (focusAdd === 0 || !addBox.current) return
    addBox.current.open = true
    const title = addBox.current.querySelector<HTMLInputElement>('input[type="text"]')
    title?.focus({ preventScroll: true })
    addBox.current.scrollIntoView({ block: 'nearest' })
  }, [focusAdd])
  // 서버에서 받은 한 달 치. null = 아직 받는 중
  const [data, setData] = useState<MonthData | null>(null)
  const [loadError, setLoadError] = useState('')
  // 서버에 저장하는 동안 true. 버튼을 여러 번 누르지 못하게 하고, 달 넘기기·날짜 고르기·입력도 막는다.
  // (저장 답이 오기 전에 다른 달로 가면, 늦게 온 답이 지금 보는 달과 엇갈린다 — Codex 재현 3번, 6번)
  const [busy, setBusy] = useState(false)
  const [panelError, setPanelError] = useState('')
  // 고치고 있는 일정 번호 (없으면 null)
  const [editingId, setEditingId] = useState<number | null>(null)
  // 한 달 치를 다시 받아 오고 싶을 때 1 늘린다 (다른 탭에서 라벨·일정이 바뀐 것을 알았을 때)
  const [reloadKey, setReloadKey] = useState(0)
  // 지금 화면에 보이는 달 ("2026-12"). 늦게 온 답을 처리할 때 "요청을 보낸 때의 달"이 아니라 "지금 달"과 비교하려고 쓴다
  const viewing = useRef(monthKey(year, month))
  // 한 달 치 받아 오기의 번호와 "받아 오는 중"인지. 바꾸는 요청(라벨 붙이기, 일정 넣기 등)을 보낼 때 번호를 올려서
  // 그 전에 보낸 받아 오기의 답(바꾸기 전의 내용일 수 있다)이 방금 바꾼 화면을 덮지 않게 하고, 바꾸기가 끝난 뒤 다시 받아 온다
  const loadSeq = useRef(0)
  const loading = useRef(false)
  // 지금 진행 중인 바꾸는 요청의 수 (startChange 에서 늘고 finishChange 에서 준다).
  // 바꾸는 중에는 다시 받아 오지 않는다. 받아 온 답이 바꾸기 전의 내용이면, 방금 바꾼 화면을 덮기 때문이다
  const changing = useRef(0)
  // 바꾸기가 끝나면 이 달을 다시 받아 와야 하는지 (받아 오던 답을 버렸거나, 바꾸는 사이 이 탭으로 돌아왔다)
  const reloadWanted = useRef(false)
  // 다음 받아 오기가 사람이 누른 것이 아닌지 (이 탭으로 돌아와서 다시 받기). 이런 요청은 서버의 30분 로그아웃 시계를 늘리지 않는다
  const quietReload = useRef(false)
  // 이 탭으로 돌아와서 마지막으로 다시 받은 때 (visibilitychange 와 focus 가 거의 같이 와도 한 번만 받으려고)
  const lastWake = useRef(0)
  // 한국 자정이 지날 때마다 1씩 늘어난다. 화면을 다시 그려서 "오늘" 동그라미와 오늘 버튼이 다음 날을 가리키게 한다
  const [midnightTick, setMidnightTick] = useState(0)

  // "일정 추가" 칸. 이 화면이 쥐고 탭에 맡겨 두어서, 달력을 다시 받아 오거나 다른 메뉴에 다녀와도 쓰던 값이 남는다 (Codex 3차 3번).
  // pending = 보냈는데 성공을 확인하지 못한 추가 (같은 내용으로 다시 누르면 같은 요청 번호를 보내서 두 개 생기지 않는다, 독립 리뷰 C3)
  const [meId] = useState(getCurrentUserId)
  const [addDraft, setAddDraft] = useState<AddDraft>(() =>
    readAddDraft(meId === null ? null : loadDraft(SCHEDULE_DRAFT, meId, 'new')),
  )
  const [addError, setAddError] = useState('')

  // 보고 있는 달이 바뀔 때마다(또는 다시 받아 오기를 부탁받으면) 그 달을 서버에서 받아 온다.
  // 같은 달을 다시 받아 올 때는 받는 동안에도 지금 화면을 그대로 둔다 (칸이 깜빡이며 사라지지 않게)
  useEffect(() => {
    let cancelled = false
    const key = monthKey(year, month)
    const mine = ++loadSeq.current
    loading.current = true
    const background = quietReload.current
    quietReload.current = false
    async function load() {
      setData((prev) => (prev !== null && prev.month === key ? prev : null))
      setLoadError('')
      const result = await api<MonthData>('GET', `/api/calendar?month=${key}`, undefined, { background })
      if (cancelled || mine !== loadSeq.current) {
        return
      }
      loading.current = false
      if (result.ok && result.data !== null) {
        setData(result.data)
      } else {
        setLoadError(result.message)
      }
    }
    load()
    return () => {
      cancelled = true
    }
  }, [year, month, reloadKey])

  // 바꾸는 요청을 보내기 직전에 부른다. 받아 오는 중이던 답은 버리고(true 를 돌려준다), 바꾸기가 끝나면 finishChange 가 다시 받아 온다
  function startChange() {
    const interrupted = loading.current
    loadSeq.current++
    loading.current = false
    changing.current++
    return interrupted
  }

  // 바꾸는 요청의 답을 받은 뒤에 부른다. 받아 오던 답을 버렸거나, 바꾸는 사이 다시 받아 오기를 부탁받았으면(이 탭으로 돌아옴)
  // 진행 중인 바꾸기가 모두 끝난 지금 받아 온다
  function finishChange(interrupted: boolean) {
    changing.current = Math.max(0, changing.current - 1)
    if (interrupted) {
      reloadWanted.current = true
    }
    if (reloadWanted.current && changing.current === 0) {
      reloadWanted.current = false
      setReloadKey((n) => n + 1)
    }
  }

  // 이 달을 다시 받아 온다. 바꾸는 요청이 진행 중이면 그것이 끝난 뒤에 받는다 (finishChange).
  // quiet = 사람이 누른 것이 아님 (이 탭으로 돌아옴). ref 와 setState 만 쓰므로 한 번 만든 함수를 계속 쓴다
  const reloadMonth = useCallback((quiet: boolean) => {
    if (changing.current > 0) {
      reloadWanted.current = true
      return
    }
    quietReload.current = quiet
    setReloadKey((n) => n + 1)
  }, [])

  // 다른 탭·다른 앱을 보다가 이 탭으로 돌아오면 보고 있는 달을 다시 받아 온다 (독립 리뷰 C8).
  // 예전에는 한 번 받은 달력을 다시 받지 않아서, 다른 탭이나 휴대폰에서 넣은 일정이 달을 넘기기 전까지 보이지 않았다.
  // 받는 동안 늦게 온 옛 답은 순서 번호(loadSeq)가, 다른 달로 넘어간 뒤 온 답은 cancelled 가 버린다
  useEffect(() => {
    function wake() {
      if (document.visibilityState !== 'visible') {
        return
      }
      const now = Date.now()
      if (now - lastWake.current < 1000) {
        return
      }
      lastWake.current = now
      reloadMonth(true)
    }
    document.addEventListener('visibilitychange', wake)
    window.addEventListener('focus', wake)
    return () => {
      document.removeEventListener('visibilitychange', wake)
      window.removeEventListener('focus', wake)
    }
  }, [reloadMonth])

  // 한국 자정이 지나면 다시 그린다 ("오늘" 동그라미, 오늘 버튼). 고른 날짜는 사람이 고른 것이라 그대로 둔다.
  // 타이머가 깨어날 때마다 다음 자정으로 다시 건다 (컴퓨터가 잠들었다 깨서 늦게 깨어나도 그때 다시 그린다)
  useEffect(() => {
    const id = window.setTimeout(() => setMidnightTick((n) => n + 1), msUntilSeoulMidnight(new Date()) + 1000)
    return () => window.clearTimeout(id)
  }, [midnightTick])
  // "일정 추가" 칸의 값을 바꾸고 탭에 맡겨 둔다
  function changeAddDraft(next: AddDraft) {
    setAddDraft(next)
    if (meId !== null) {
      saveDraft(SCHEDULE_DRAFT, meId, 'new', next)
    }
  }

  // 다른 달로 넘어가면 그 달의 1일을 고른다 (이번 달이면 오늘).
  // "오늘"은 누른 순간의 한국 날짜로 다시 구한다 (화면을 그린 때의 오늘을 쓰면, 자정을 넘겨 열어 둔 화면에서 어제를 고른다)
  function showMonth(nextYear: number, nextMonth: number) {
    const key = monthKey(nextYear, nextMonth)
    const now = todayKey()
    viewing.current = key
    setYear(nextYear)
    setMonth(nextMonth)
    setSelected(now.startsWith(`${key}-`) ? now : `${key}-01`)
    setPanelError('')
    setAddError('')
    setEditingId(null)
  }

  // "오늘" 버튼: 누른 순간의 한국 날짜를 고른다. 이미 이번 달을 보고 있으면 달은 그대로 두고 오늘을 고른 뒤,
  // 이 달을 다시 받아 온다 (다른 탭·휴대폰에서 바뀐 것이 있을 수 있다, 독립 리뷰 C8)
  function goToday() {
    const now = todayKey()
    if (!now.startsWith(`${viewing.current}-`)) {
      showMonth(Number(now.slice(0, 4)), Number(now.slice(5, 7)) - 1)
      return
    }
    setSelected(now)
    setPanelError('')
    setAddError('')
    setEditingId(null)
    reloadMonth(false)
  }

  // 실패한 까닭이 "화면이 낡아서"(다른 탭에서 라벨이 지워짐, 일정이 지워지거나 바뀜)면 이 달을 다시 받아 온다.
  // 고치던 일정이 없어졌거나 바뀌었으므로 고치기 칸도 닫는다 (닫지 않으면 "일정 추가" 칸까지 숨은 채로 남는다).
  // 안내 문장(panelError)은 다시 받아 온 뒤에도 남아서, 왜 칸이 닫혔는지 알려 준다
  function showError(result: { message: string; status: number; code: string }, staleStatuses: number[]) {
    setPanelError(result.message)
    if (isStale(result, staleStatuses)) {
      setEditingId(null)
      setReloadKey((n) => n + 1)
    }
  }

  // 그 날짜에 붙은 라벨 줄 (없으면 undefined)
  function dayLabelOf(key: string) {
    return data?.dayLabels.find((d) => d.date === key)
  }

  function labelById(id: number) {
    return data?.labels.find((l) => l.id === id)
  }

  // 라벨을 누르면 붙이고, 이미 붙은 라벨을 다시 누르면 뗀다
  async function pickLabel(labelId: number) {
    const date = selected
    const current = dayLabelOf(date)
    setBusy(true)
    setPanelError('')
    const interrupted = startChange()

    // 그 날짜에 이 화면이 보던 라벨을 같이 보낸다 (없으면 0). 그사이 다른 화면에서 그 날짜의 라벨이 바뀌었으면
    // 서버가 아무것도 바꾸지 않고 409 로 답하고, 이 달을 다시 받아 와서 지금 라벨을 보여 준다 (Codex 3차 8번)
    if (current !== undefined && current.labelId === labelId) {
      const result = await api<null>('DELETE', `/api/day-labels/${date}?labelId=${current.labelId}`)
      if (result.ok) {
        setData((prev) => prev && { ...prev, dayLabels: prev.dayLabels.filter((d) => d.date !== date) })
      } else {
        showError(result, [409])
      }
    } else {
      const result = await api<DayLabel>('PUT', `/api/day-labels/${date}`, {
        labelId,
        previousLabelId: current === undefined ? 0 : current.labelId,
      })
      const saved = result.data
      if (result.ok && saved !== null) {
        // 받아 둔 달과 같은 달일 때만 화면에 넣는다
        setData((prev) =>
          prev && prev.month === saved.date.slice(0, 7)
            ? { ...prev, dayLabels: [...prev.dayLabels.filter((d) => d.date !== saved.date), saved] }
            : prev,
        )
      } else {
        // 400 = 그 라벨이 다른 탭(설정)에서 지워졌다. 409 = 그 날짜의 라벨이 다른 화면에서 바뀌었다. 이 달을 다시 받아 온다
        showError(result, [400, 409])
      }
    }
    setBusy(false)
    finishChange(interrupted)
  }

  // 일정 넣기. 고른 날짜에 "일정 추가" 칸의 값으로 넣는다.
  // 요청 번호를 붙여 보낸다: 앞서 보냈는데 답을 받지 못한 것(20초 멈춤, 연결 끊김, 저장 중 다른 메뉴로 감)과 내용이 같으면
  // 같은 번호라서 서버가 먼저 만든 일정을 돌려준다. 같은 일정이 두 개 생기지 않는다 (독립 리뷰 C3)
  async function addSchedule() {
    const values: AddFormValues = addDraft.values
    setBatchNotice('')
    if (batch.dates.length) {
      setBusy(true)
      setAddError('')
      setPanelError('')
      startChange()
      try {
        const result = await registerBatch(batch, values, (message) => window.confirm(message))
        if (result.failed.length) {
          setBatch({ ...batch, dates: result.failed })
          setAddError(result.message)
        } else {
          setBatch(emptyBatch)
          if (batch.labelId === null) changeAddDraft({ values: clearedAfterAdd(values), pending: null })
          setBatchNotice(result.message || '선택한 ' + batch.dates.length + '일에 등록했어요.')
        }
      } finally {
        setBusy(false)
        finishChange(true)
      }
      return
    }
    const pending = pendingRequest(addDraft.pending, { ...values, date: selected })
    changeAddDraft({ values, pending })
    setBusy(true)
    setAddError('')
    setPanelError('')
    const interrupted = startChange()
    const result = await api<Schedule>('POST', '/api/schedules', { ...pending.sent, requestId: pending.requestId })
    setBusy(false)
    finishChange(interrupted)
    const saved = result.data
    if (!result.ok || saved === null) {
      // 실패하면 칸을 그대로 둔다 (다시 누르면 같은 요청 번호로 간다). 까닭은 칸 바로 아래에 보인다
      setAddError(result.message)
      return
    }
    // 성공했을 때만 칸을 비운다. 이 화면이 이미 사라졌어도(다른 메뉴로 감) 맡겨 둔 칸을 비워서, 돌아왔을 때 같은 글이 남지 않게 한다
    finishAdd(pending.requestId)
    setData((prev) =>
      prev && inMonthView(saved, prev.month)
        ? {
            ...prev,
            // 같은 번호의 일정이 이미 목록에 있으면(그사이 달을 다시 받아 왔으면) 바꿔 넣는다. 두 개로 보이지 않게
            schedules: sortByTime([...prev.schedules.filter((s) => s.id !== saved.id), saved]),
          }
        : prev,
    )
  }

  // 이 요청 번호의 추가가 성공했다: 칸(과 탭에 맡긴 칸)이 아직 그 추가의 것이면 비운다
  function finishAdd(requestId: string) {
    if (meId !== null) {
      const stored = readAddDraft(loadDraft(SCHEDULE_DRAFT, meId, 'new'))
      if (stored.pending?.requestId === requestId) {
        saveDraft(SCHEDULE_DRAFT, meId, 'new', { values: clearedAfterAdd(stored.values), pending: null })
      }
    }
    setAddDraft((prev) =>
      prev.pending?.requestId === requestId ? { values: clearedAfterAdd(prev.values), pending: null } : prev,
    )
  }

  // 일정 고치기. values 에는 고치기 칸을 열 때 받은 판 번호(revision)가 들어 있다. 성공하면 true (고치는 칸을 닫는다)
  async function updateSchedule(id: number, values: ScheduleEditValues) {
    // 고치기 전의 날짜 (날짜를 옮겼는지 볼 때 쓴다)
    const beforeDate = data?.schedules.find((s) => s.id === id)?.date
    setBusy(true)
    setPanelError('')
    const interrupted = startChange()
    const result = await api<Schedule>('PUT', `/api/schedules/${id}`, values)
    setBusy(false)
    finishChange(interrupted)
    const saved = result.data
    if (!result.ok || saved === null) {
      // 404 = 다른 탭에서 이 일정을 지웠다. 409 = 다른 탭·다른 기기에서 이 일정을 고쳤다 (판 번호가 다름).
      // 둘 다 저장되지 않았으므로, 고치기 칸을 닫고 이 달을 다시 받아 와서 지금 내용을 보여 준다
      showError(result, [404, 409])
      return false
    }
    setData((prev) => {
      if (prev === null) {
        return prev
      }
      const others = prev.schedules.filter((s) => s.id !== id)
      // 이 달 화면에 계속 보이는 일정이면 넣고(이달에 시작하거나, 지난달 마지막 날 밤에 시작해 1일로 이어짐), 아니면 뺀다
      const schedules = inMonthView(saved, prev.month) ? sortByTime([...others, saved]) : others
      return { ...prev, schedules }
    })
    // 같은 달의 다른 날짜로 옮겼거나, 고른 날짜에 더는 보이지 않으면(밤을 넘기지 않게 고침) 그 일정의 날짜를 보여 준다.
    // 전날부터 이어지는 줄에서 고쳤고 여전히 이어지면 고른 날짜에 그대로 둔다 (독립 리뷰 E6).
    // 요청을 보낼 때의 달(year, month)이 아니라 지금 보고 있는 달과 비교한다 (그사이 달이 바뀌었으면 고르지 않는다)
    if (saved.date.slice(0, 7) === viewing.current) {
      setSelected((day) => (saved.date !== beforeDate || !showsOn(saved, day) ? saved.date : day))
    }
    setEditingId(null)
    return true
  }

  // 일정 지우기. 먼저 한 번 묻는다 (휴대폰에서 바로 옆의 "고치기"를 누르려다 잘못 누르는 일이 있다. 삭제한 날짜에서 복원할 수 있다 — 독립 리뷰 C10).
  // 화면이 받은 판 번호를 같이 보낸다
  async function deleteSchedule(schedule: Schedule) {
    if (!window.confirm(`'${schedule.title}' 일정을 지울까요? 시작 날짜에서 30일 이내에 복원할 수 있어요.`)) {
      return
    }
    setBusy(true)
    setPanelError('')
    const interrupted = startChange()
    const result = await api<null>('DELETE', `/api/schedules/${schedule.id}?revision=${schedule.revision}`)
    if (result.ok) {
      setData((prev) => prev && { ...prev, schedules: prev.schedules.filter((s) => s.id !== schedule.id) })
    } else {
      // 404 = 다른 탭에서 이미 지웠다. 409 = 다른 화면에서 고쳤다 (지우지 않았다). 이 달을 다시 받아 온다
      showError(result, [404, 409])
    }
    setBusy(false)
    finishChange(interrupted)
  }

  // 고른 날짜에 보이는 일정: 전날 밤에 시작해 이날 새벽까지 이어지는 일정(먼저) + 이날 시작하는 일정 (독립 리뷰 E6)
  const dayEntries = data === null ? [] : schedulesOn(data.schedules, selected)
  const selectedLabel = dayLabelOf(selected)
  // 고치기 칸을 연 일정이 고른 날짜에 아직 있는지. 이 탭으로 돌아와 다시 받은 달에서 그 일정이 없어졌으면
  // (다른 화면에서 지웠거나 다른 날로 옮김) 고치기 칸은 사라진다. 그때는 "일정 추가" 칸을 다시 보이고 까닭을 알려 준다
  const editingShown = editingId !== null && dayEntries.some((entry) => entry.schedule.id === editingId)
  const editingLost = editingId !== null && data !== null && !editingShown

  const [pendingDetail, setPendingDetail] = useState('')
  useEffect(() => {
    if (!pendingDetail || !data || !pendingDetail.startsWith(data.month)) return
    const frame = requestAnimationFrame(() => {
      if (selected === pendingDetail) dayBox.current?.scrollIntoView({ block: 'start' })
      setPendingDetail('')
    })
    return () => cancelAnimationFrame(frame)
  }, [pendingDetail, data, selected])
  const monthNav = <div className="planner-toolbar-row">
    <MonthNav year={year} month={month} onChange={showMonth} onToday={goToday} disabled={busy} />
    <CalendarTools selected={selected} busy={busy} context={context} onClose={closeContext} onJump={(date) => {
      selectDay(date)
      if (date.startsWith(monthKey(year, month))) reloadMonth(false)
      if (small) setPendingDetail(date)
    }} />
  </div>
  const dayTitle = koreanDate(selected)
  const activeLabel = selectedLabel ? labelById(selectedLabel.labelId) : undefined
  const labelCounts = new Map<number, number>()
  data?.dayLabels.forEach(({ labelId }) => labelCounts.set(labelId, (labelCounts.get(labelId) ?? 0) + 1))
  const ownSchedules = data?.schedules.filter((s) => s.date.startsWith(`${data.month}-`)) ?? []

  function selectDay(key: string) {
    if (busy) return
    // 작은 달력에서 앞/뒤 달의 날짜를 골라도 화면과 받아 올 달을 맞춘다.
    if (key.slice(0, 7) !== viewing.current) showMonth(Number(key.slice(0, 4)), Number(key.slice(5, 7)) - 1)
    setSelected(key)
    setPanelError('')
    setAddError('')
    setEditingId(null)
    setRightOpen(true)
  }

  function newEvent() {
    if (busy || editingShown || !data) return
    setRightOpen(true)
    setFocusAdd((n) => n + 1)
  }

  function showDayDetails() {
    setRightOpen(true)
    requestAnimationFrame(() => {
      dayBox.current?.scrollIntoView({ block: 'nearest' })
      dayBox.current?.querySelector<HTMLElement>('#day-title')?.focus({ preventScroll: true })
    })
  }

  return (
    <>
      {toolbarHost ? createPortal(monthNav, toolbarHost) : <div className="planner-nav-fallback" ref={connectToolbar}>{monthNav}</div>}
      {loadError && <p className="planner-load-error error" role="alert">{loadError} <button type="button" disabled={busy} onClick={() => reloadMonth(false)}>다시 시도</button></p>}
      {!data && !loadError && <p className="planner-loading sub" role="status">달력을 불러오는 중...</p>}
      {data && (
        <div className="planner-layout" data-left={leftOpen ? 'open' : 'closed'} data-right={rightOpen ? 'open' : 'closed'}>
          <aside className="planner-sidebar" aria-label="캘린더 도구">
            <div className="planner-pane-tools">
              <button type="button" className="planner-pane-toggle" aria-label={`작은 달력과 라벨 ${leftOpen ? '접기' : '펼치기'}`} aria-controls="planner-left-content" aria-expanded={leftOpen} title={`작은 달력과 라벨 ${leftOpen ? '접기' : '펼치기'}`} onClick={() => setLeftChoice(!leftOpen)}>
                <PlannerIcon name={leftOpen ? 'left' : 'right'} size={16} /><span>작은 달력 · 라벨</span>
              </button>
            </div>
            <div id="planner-left-content" className="planner-side-body" hidden={!leftOpen}>
              <button type="button" className="planner-new-event" disabled={busy || editingShown} onClick={newEvent}><PlannerIcon name="plus" size={19} />새 일정</button>
              <MiniCalendar year={year} month={month} selected={selected} today={today} disabled={busy} onSelect={selectDay} onMonthChange={showMonth} />
              <section className="planner-index" aria-labelledby="planner-index-title">
                <div className="planner-section-title"><h2 id="planner-index-title">내 라벨</h2><span>{data.labels.length}개</span></div>
                {data.labels.length > 0 ? (
                  <ul className="planner-label-index">
                    {data.labels.map((label) => <li key={label.id}>
                      <span className="planner-swatch" style={{ background: colorOf(label.color).fg }} aria-hidden="true" />
                      <span className="planner-label-name">{label.name}</span><span className="planner-label-count" title="이달에 라벨을 붙인 날짜 수">{labelCounts.get(label.id) ?? 0}일</span>
                    </li>)}
                  </ul>
                ) : <p className="planner-hint">설정에서 내 라벨을 추가할 수 있어요.</p>}
              </section>
              <section className="planner-overview" aria-labelledby="planner-overview-title">
                <div className="planner-section-title"><h2 id="planner-overview-title">이달의 기록</h2></div>
                <dl>
                  <div><dt><PlannerIcon name="calendar" size={15} />등록한 일정</dt><dd>{ownSchedules.length}개</dd></div>
                  <div><dt><PlannerIcon name="tag" size={15} />라벨을 붙인 날</dt><dd>{data.dayLabels.length}일</dd></div>
                </dl>
              </section>
            </div>
          </aside>

          <section className="planner-month-pane" aria-label="달력">
            <div className="planner-grid-stage" onContextMenu={(event) => {
              const date = (event.target as HTMLElement).closest<HTMLElement>('[data-date]')?.dataset.date
              if (!date || busy) return
              event.preventDefault()
              setContext({ date, x: event.clientX, y: event.clientY })
            }}>
              <MonthGrid year={year} month={month} selected={selected} today={today} disabled={busy} onSelect={(key) => {
                  selectDay(key)
                  if (small && data.schedules.some((s) => showsOn(s, key))) setPendingDetail(key)
                  else if (!small) dayBox.current?.querySelector('.planner-day-content')?.scrollTo(0, 0)
                }}
                describe={(key) => {
                  const dayLabel = dayLabelOf(key)
                  const label = dayLabel ? labelById(dayLabel.labelId) : undefined
                  const count = data.schedules.filter((s) => showsOn(s, key)).length
                  return `${koreanDate(key)}${label ? `, ${label.name}` : ''}${count > 0 ? `, 일정 ${count}개` : ''}`
                }}
                renderCell={(key) => {
                  const dayLabel = dayLabelOf(key)
                  const label = dayLabel ? labelById(dayLabel.labelId) : undefined
                  const color = label ? colorOf(label.color) : null
                  const entries = schedulesOn(data.schedules, key)
                  return <>
                    {label && color && <span className="planner-date-label" style={{ color: color.fg, background: color.bg }} title={label.name}>{label.name}</span>}
                    {entries.slice(0, maxVisibleEvents).map(({ schedule, continued }) => {
                      const time = schedule.allDay ? '종일' : continued ? `~${schedule.endTime}` : schedule.startTime
                      return <span key={schedule.id} className="planner-event" style={{ '--planner-event-color': color?.fg ?? '#315d62' } as CSSProperties} title={`${continued ? '전날부터 ' : ''}${time} ${schedule.title}`}>
                        <span className={schedule.allDay ? 'planner-event-time planner-all-day' : 'planner-event-time'}>{time}</span> <span className="planner-event-title">{schedule.title}</span>
                      </span>
                    })}
                    {entries.length > maxVisibleEvents && <span className="planner-event-more">
                      +{entries.length - maxVisibleEvents}개<span className="planner-more-full">의 일정이 있습니다</span>
                    </span>}
                  </>
                }}
              />
            </div>
            <footer className="planner-month-footer">
              <div className="planner-day-summary">
                <span className="planner-summary-icon"><PlannerIcon name="calendar" size={17} /></span>
                <div className="planner-summary-copy"><strong>{selected === today ? '오늘' : '선택한 날'} · {dayTitle}</strong><span>일정 {dayEntries.length}개{activeLabel ? ` · ${activeLabel.name}` : ''}</span></div>
                <button type="button" onClick={showDayDetails}>상세 보기<PlannerIcon name="right" size={12} /></button>
              </div>
            </footer>
          </section>

          <aside className="planner-inspector" aria-label="선택한 날짜 상세" ref={dayBox}>
            <div className="planner-pane-tools">
              <button type="button" className="planner-pane-toggle" aria-label={`날짜 상세 ${rightOpen ? '접기' : '펼치기'}`} aria-controls="planner-day-content" aria-expanded={rightOpen} title={`날짜 상세 ${rightOpen ? '접기' : '펼치기'}`} onClick={() => setRightOpen(!rightOpen)}>
                <PlannerIcon name={rightOpen ? 'right' : 'left'} size={16} /><span>선택한 날짜 상세</span>
              </button>
            </div>
            <div id="planner-day-content" className="planner-day-content" hidden={!rightOpen}>
              <div className="planner-day-head">
                <div><p>선택한 날짜</p><h2 id="day-title" tabIndex={-1}>{dayTitle}</h2></div>
                <button type="button" className="planner-day-add" aria-label="선택한 날짜에 새 일정" title="새 일정" disabled={busy || editingShown} onClick={newEvent}><PlannerIcon name="plus" size={18} /></button>
              </div>
              {panelError && <p className="error" role="alert">{panelError}</p>}
              {editingLost && <p className="error" role="alert">고치던 일정이 다른 화면에서 지워졌거나 바뀌어서 이 날짜에 더는 없어요. 고치던 내용은 저장하지 않았어요.</p>}
              <section className="planner-agenda" aria-labelledby="planner-agenda-title">
                <div className="planner-agenda-bar"><h3 id="planner-agenda-title"><PlannerIcon name="clock" size={15} />하루 일정</h3><strong>{dayEntries.length}개</strong></div>
                <ScheduleList entries={dayEntries} editingId={editingId} busy={busy}
                  onEdit={(id) => { setEditingId(id); setPanelError('') }} onCancelEdit={() => setEditingId(null)}
                  onSave={updateSchedule} onDelete={deleteSchedule} />
              </section>
              <details className="planner-detail-card planner-label-picker">
                <summary><span><PlannerIcon name="tag" size={16} />날짜 라벨</span><small>{activeLabel?.name ?? '선택 안 함'}</small></summary>
                {data.labels.length > 0 ? <DayLabelPicker labels={data.labels} selectedLabelId={selectedLabel?.labelId ?? null} busy={busy} onPick={pickLabel} /> : <p className="planner-hint">설정에서 먼저 라벨을 추가해 주세요.</p>}
              </details>
              {/* 편집 중에는 숨기기만 한다. 기존 추가 초안 및 요청 번호를 유지한다. */}
              <details className="planner-detail-card planner-add-card" ref={addBox} hidden={editingShown} open>
                <summary><span><PlannerIcon name="plus" size={17} />일정 추가</span></summary>
                <BatchDates selected={selected} labels={data.labels} busy={busy} value={batch}
                  onChange={(next) => { setBatch(next); setBatchNotice(''); setAddError('') }} />
                {batchNotice && <p className="planner-batch-status" role="status">{batchNotice}</p>}
                {batch.labelId !== null ? <div className="schedule-form">
                  {addError && <p className="error" role="alert">{addError}</p>}
                  <button className="btn-primary" type="button" disabled={busy} onClick={addSchedule}>
                    선택한 {batch.dates.length}일에 라벨 붙이기
                  </button>
                </div> : <ScheduleForm submitLabel={batch.dates.length ? '선택한 ' + batch.dates.length + '일에 일정 등록' : undefined} values={addDraft.values} onChange={(values) => { changeAddDraft({ values, pending: addDraft.pending }); setAddError('') }} error={addError} busy={busy} hidden={editingShown} onAdd={addSchedule} />}
              </details>
            </div>
          </aside>
        </div>
      )}
    </>
  )
}

export default CalendarPage
