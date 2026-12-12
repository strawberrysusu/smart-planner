// 이 파일 한눈에 보기: CalendarPage.tsx
// [지금 사이트와 연결되는 부분부터 확인해요]
// 이 파일은 기존 개인 달력이에요. 현재 App.tsx 가 로그인 뒤에 여는 주 달력은 PlannerApp.tsx 예요.
// 지금 사이트에서 일정을 추가하는 버튼을 따라갈 때는 PlannerApp 의 handleSaveEvent 와
// ui/components/EventModal.tsx 의 handleSubmit 을 보세요. 이 파일에서는 예전 구성의 흐름을 공부할 수 있어요.
//
// [이 화면을 읽는 순서]
// ① load 가 달력을 한 달씩 읽어요. 예를 들어 2026년 12월이면 GET /api/calendar?month=2026-12 예요.
// ② 아래 MonthGrid 가 날짜 칸을 그려요. 12일을 누르면 selected 에 "2026-12-12"가 들어가요.
// ③ ScheduleForm 에 "치과"를 쓰고 추가하면 addSchedule 이 날짜·제목과 요청 번호를 POST 로 보내요.
// ④ 서버의 CalendarController 가 받으면 서비스가 검사·저장해요. 성공 응답의 일정이 목록에 들어가요.
// ⑤ ScheduleList 에서 고치거나 지우면 updateSchedule 또는 deleteSchedule 이 불려요.
//
// [처음 보는 말]
// - React 는 현재 값으로 화면을 그려요. 화면 조각을 컴포넌트, 기억한 값을 상태(state)라고 불러요.
// - useState 는 화면을 바꾸는 값, useRef 는 화면을 바로 다시 그리지 않고도 읽고 쓰는 칸이에요.
// - useEffect 는 화면이 나타나거나 지정한 값이 바뀐 뒤 할 일을 등록해요. return 으로 정리할 동작도 정해요.
// - API 는 화면과 서버가 어떤 주소로 어떤 내용을 주고받을지 정한 약속이에요. GET 은 읽기, POST 는 추가,
//   PUT 은 변경, DELETE 는 삭제에 써요. await 는 서버의 답이 올 때까지 그 함수의 다음 줄을 기다려요.

// import 는 같은 프로젝트의 다른 파일이나 React 에 있는 도구를 이 파일에서 쓰게 해요.
// 아래 type 은 일정 한 건이나 한 달치 응답에 어떤 이름의 값이 들어오는지 확인할 때만 쓰는 표시예요.
import { useCallback, useEffect, useRef, useState } from 'react'
import { clearedAfterAdd, readAddDraft, type AddDraft, type AddFormValues } from './addForm'
import { api, getCurrentUserId, isStale } from './api'
import DayLabelPicker from './DayLabelPicker'
import { inMonthView, koreanDate, monthKey, schedulesOn, showsOn, sortByTime, todayKey } from './dates'
import { loadDraft, saveDraft, SCHEDULE_DRAFT } from './drafts'
import { msUntilSeoulMidnight } from './koreaTime'
import { colorOf } from './labelColors'
// MonthNav 는 달을 넘기는 단추, MonthGrid 는 한 달의 칸, ScheduleForm 은 새 일정 입력, ScheduleList 는 목록이에요.
import MonthGrid from './MonthGrid'
import MonthNav from './MonthNav'
import { pendingRequest } from './requestIds'
import type { ScheduleEditValues } from './ScheduleFields'
import ScheduleForm from './ScheduleForm'
import ScheduleList from './ScheduleList'
import type { DayLabel, MonthData, Schedule } from './types'

// 내 캘린더. 날짜를 고르고, 라벨을 붙이고, 시간이 있는 일정을 넣는다.
// 이 파일은 한 달 치 데이터와 서버 요청(붙이기·넣기·고치기·지우기)을 맡고,
// 화면 조각은 DayLabelPicker(라벨 고르기), ScheduleList(일정 목록·고치기 칸), ScheduleForm(일정 추가 칸)이 그린다
function CalendarPage() {
  // todayKey 는 한국 기준 오늘을 글자로 알려 줘요. 아래 useState 는 현재 값과 값을 바꿀 함수 한 쌍을 줘요.
  const today = todayKey()
  // slice(0, 4) 는 첫 네 글자인 연도예요. 월은 자바스크립트가 0부터 세므로 12월이면 11을 기억해요.
  const [year, setYear] = useState(() => Number(today.slice(0, 4)))
  const [month, setMonth] = useState(() => Number(today.slice(5, 7)) - 1)
  const [selected, setSelected] = useState(today)
  // 서버에서 받은 한 달 치. null = 아직 받는 중
  // MonthData | null 은 한 달치 자료가 있거나 아직 없다는 뜻이에요. 오류 문구는 따로 보관해요.
  const [data, setData] = useState<MonthData | null>(null)
  const [loadError, setLoadError] = useState('')
  // 서버에 저장하는 동안 true. 버튼을 여러 번 누르지 못하게 하고, 달 넘기기·날짜 고르기·입력도 막는다.
  // (저장 답이 오기 전에 다른 달로 가면, 늦게 온 답이 지금 보는 달과 엇갈린다 — Codex 재현 3번, 6번)
  const [busy, setBusy] = useState(false)
  const [panelError, setPanelError] = useState('')
  // 여러 일정을 동시에 편집하지 않게 어떤 줄의 고치기 칸을 열었는지 번호 하나로 기억해요.
  // 고치고 있는 일정 번호 (없으면 null)
  const [editingId, setEditingId] = useState<number | null>(null)
  // 한 달 치를 다시 받아 오고 싶을 때 1 늘린다 (다른 탭에서 라벨·일정이 바뀐 것을 알았을 때)
  const [reloadKey, setReloadKey] = useState(0)
  // 지금 화면에 보이는 달 ("2026-12"). 늦게 온 답을 처리할 때 "요청을 보낸 때의 달"이 아니라 "지금 달"과 비교하려고 쓴다
  const viewing = useRef(monthKey(year, month))
  // 예를 들어 조회 3번을 보내고 바로 일정을 추가했다면 3번 응답에는 새 일정이 없을 수 있어요.
  // 번호를 4로 올리면 나중에 3번 응답이 와도 구별해 버릴 수 있어요.
  // 한 달 치 받아 오기의 번호와 "받아 오는 중"인지. 바꾸는 요청(라벨 붙이기, 일정 넣기 등)을 보낼 때 번호를 올려서
  // 그 전에 보낸 받아 오기의 답(바꾸기 전의 내용일 수 있다)이 방금 바꾼 화면을 덮지 않게 하고, 바꾸기가 끝난 뒤 다시 받아 온다
  const loadSeq = useRef(0)
  const loading = useRef(false)
  // 지금 진행 중인 바꾸는 요청의 수 (startChange 에서 늘고 finishChange 에서 준다).
  // 바꾸는 중에는 다시 받아 오지 않는다. 받아 온 답이 바꾸기 전의 내용이면, 방금 바꾼 화면을 덮기 때문이다
  const changing = useRef(0)
  // 바꾸기가 끝나면 이 달을 다시 받아 와야 하는지 (받아 오던 답을 버렸거나, 바꾸는 사이 이 탭으로 돌아왔다)
  const reloadWanted = useRef(false)
  // 사용자가 직접 누른 새로고침과 다른 창에서 돌아왔을 때의 자동 조회를 구분해요.
  // 다음 받아 오기가 사람이 누른 것이 아닌지 (이 탭으로 돌아와서 다시 받기). 이런 요청은 서버의 30분 로그아웃 시계를 늘리지 않는다
  const quietReload = useRef(false)
  // 이 탭으로 돌아와서 마지막으로 다시 받은 때 (visibilitychange 와 focus 가 거의 같이 와도 한 번만 받으려고)
  const lastWake = useRef(0)
  // 한국 자정이 지날 때마다 1씩 늘어난다. 화면을 다시 그려서 "오늘" 동그라미와 오늘 버튼이 다음 날을 가리키게 한다
  const [midnightTick, setMidnightTick] = useState(0)

  // "일정 추가" 칸. 이 화면이 쥐고 탭에 맡겨 두어서, 달력을 다시 받아 오거나 다른 메뉴에 다녀와도 쓰던 값이 남는다 (Codex 3차 3번).
  // pending = 보냈는데 성공을 확인하지 못한 추가 (같은 내용으로 다시 누르면 같은 요청 번호를 보내서 두 개 생기지 않는다, 독립 리뷰 C3)
  // 처음 그릴 때 로그인한 회원 번호를 읽어요. 초안은 회원별로 구분해 이 브라우저 탭에서 꺼내요.
  const [meId] = useState(getCurrentUserId)
  const [addDraft, setAddDraft] = useState<AddDraft>(() =>
    readAddDraft(meId === null ? null : loadDraft(SCHEDULE_DRAFT, meId, 'new')),
  )
  const [addError, setAddError] = useState('')

  // 이 부분이 첫 조회의 출발점이에요. 맨 끝 [year, month, reloadKey] 중 하나가 바뀌어도 다시 실행돼요.
  // 보고 있는 달이 바뀔 때마다(또는 다시 받아 오기를 부탁받으면) 그 달을 서버에서 받아 온다.
  // 같은 달을 다시 받아 올 때는 받는 동안에도 지금 화면을 그대로 둔다 (칸이 깜빡이며 사라지지 않게)
  useEffect(() => {
    let cancelled = false
    const key = monthKey(year, month)

    // + 는 1을 더해요. 앞에 붙였으니 번호를 먼저 올리고 이번 요청의 번호를 mine 에 기억해요.
    const mine = ++loadSeq.current
    loading.current = true
    const background = quietReload.current
    quietReload.current = false
    // load 는 현재 월을 확인하고 자료를 받아요. prev 는 React 가 건네는 바로 직전 값이에요.
    async function load() {
      setData((prev) => (prev !== null && prev.month === key ? prev : null))
      setLoadError('')
      // 주소 안의 중괄호 자리에 실제 연월을 넣어요. <MonthData> 는 성공했을 때 기대하는 응답의 모양이에요.
      const result = await api<MonthData>('GET', `/api/calendar?month=${key}`, undefined, { background })
      // || 는 어느 한쪽만 참이어도 돼요. 취소한 조회나 가장 최근 번호와 다른 조회는 여기서 끝내요.
      if (cancelled || mine !== loadSeq.current) {
        return
      }
      loading.current = false
      // 성공하면 한 달치 자료를 넣고, 실패하면 화면에 설명할 문장을 보관해요.
      if (result.ok && result.data !== null) {
        setData(result.data)
      } else {
        setLoadError(result.message)
      }
    }
    load()
    // 창이 사라지거나 다른 달을 읽기 직전에 정리해요. 이전 요청이 도착해도 결과를 쓰지 않게 표시해요.
    return () => {
      cancelled = true
    }
  }, [year, month, reloadKey])

  // startChange 와 finishChange 는 저장 요청의 앞뒤에 한 번씩 나와요. 무엇을 저장하든 같은 방식으로 조회를 관리해요.
  // 바꾸는 요청을 보내기 직전에 부른다. 받아 오는 중이던 답은 버리고(true 를 돌려준다), 바꾸기가 끝나면 finishChange 가 다시 받아 온다
  function startChange() {
    const interrupted = loading.current
    loadSeq.current++
    loading.current = false
    // 진행 중인 변경 수에 1을 더해요. 반환값으로 방금 읽던 자료를 중간에 포기한 상황인지 알려요.
    changing.current++
    return interrupted
  }

  // 바꾸는 요청의 답을 받은 뒤에 부른다. 받아 오던 답을 버렸거나, 바꾸는 사이 다시 받아 오기를 부탁받았으면(이 탭으로 돌아옴)
  // 진행 중인 바꾸기가 모두 끝난 지금 받아 온다
  function finishChange(interrupted: boolean) {
    // Math.max 로 작은 실수가 있어도 변경 수가 음수가 되지 않게 해요. 일단 다시 읽어야 한다는 표시만 남겨요.
    changing.current = Math.max(0, changing.current - 1)
    if (interrupted) {
      reloadWanted.current = true
    }
    // 마지막 변경까지 끝났으면 reloadKey 를 올려 위쪽 useEffect 에 새로 조회하라고 알려요.
    if (reloadWanted.current && changing.current === 0) {
      reloadWanted.current = false
      setReloadKey((n) => n + 1)
    }
  }

  // 이 달을 다시 받아 온다. 바꾸는 요청이 진행 중이면 그것이 끝난 뒤에 받는다 (finishChange).
  // quiet = 사람이 누른 것이 아님 (이 탭으로 돌아옴). ref 와 setState 만 쓰므로 한 번 만든 함수를 계속 쓴다
  // useCallback 은 같은 함수를 다시 사용할 수 있게 해요. 변경 도중이면 지금 요청하지 않고 먼저 예약만 해요.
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
    // wake 는 탭이 다시 보일 때 불려요. document 는 페이지 문서, window 는 브라우저 창이에요.
    function wake() {
      if (document.visibilityState !== 'visible') {
        return
      }
      // Date.now() 의 단위는 밀리초예요. 탭이 보이고 창이 활성화되는 신호가 1초 안에 이어지면 한 번만 요청해요.
      const now = Date.now()
      if (now - lastWake.current < 1000) {
        return
      }
      lastWake.current = now
      reloadMonth(true)
    }
    // addEventListener 로 신호가 왔을 때 실행할 함수를 등록하고, 화면을 떠나면 같은 함수를 빼요.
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
    // 다음 자정보다 1초 뒤에 숫자를 하나 올려요. 화면을 닫으면 예약한 타이머도 지워요.
    const id = window.setTimeout(() => setMidnightTick((n) => n + 1), msUntilSeoulMidnight(new Date()) + 1000)
    return () => window.clearTimeout(id)
  }, [midnightTick])
  // "일정 추가" 칸의 값을 바꾸고 탭에 맡겨 둔다
  // 입력할 때 당장 보여 줄 값과 이 탭에 보관할 초안을 함께 갱신해요. 회원을 모를 때는 저장소에 쓰지 않아요.
  function changeAddDraft(next: AddDraft) {
    setAddDraft(next)
    if (meId !== null) {
      saveDraft(SCHEDULE_DRAFT, meId, 'new', next)
    }
  }

  // 다른 달로 넘어가면 그 달의 1일을 고른다 (이번 달이면 오늘).
  // "오늘"은 누른 순간의 한국 날짜로 다시 구한다 (화면을 그린 때의 오늘을 쓰면, 자정을 넘겨 열어 둔 화면에서 어제를 고른다)
  function showMonth(nextYear: number, nextMonth: number) {
    // 대상 연월을 "2026-12"처럼 만들어요. startsWith 는 오늘 날짜가 그 글자로 시작하는지 봐요.
    const key = monthKey(nextYear, nextMonth)
    const now = todayKey()
    viewing.current = key
    setYear(nextYear)
    setMonth(nextMonth)
    setSelected(now.startsWith(`${key}-`) ? now : `${key}-01`)
    // 달이 바뀔 때 지난 날짜의 실패 안내나 고치기 칸이 남지 않게 정리해요.
    setPanelError('')
    setAddError('')
    setEditingId(null)
  }

  // "오늘" 버튼: 누른 순간의 한국 날짜를 고른다. 이미 이번 달을 보고 있으면 달은 그대로 두고 오늘을 고른 뒤,
  // 이 달을 다시 받아 온다 (다른 탭·휴대폰에서 바뀐 것이 있을 수 있다, 독립 리뷰 C8)
  function goToday() {
    const now = todayKey()
    // 지금 달이 아니라면 showMonth 가 이동과 날짜 선택을 맡아요. 이미 이번 달이라면 아래에서 오늘을 고르고 다시 읽어요.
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
    // isStale 은 다른 화면에서 이미 바뀌어 여기서 보던 값이 낡았는지 응답을 보고 판별해요.
    if (isStale(result, staleStatuses)) {
      setEditingId(null)
      setReloadKey((n) => n + 1)
    }
  }

  // 그 날짜에 붙은 라벨 줄 (없으면 undefined)
  function dayLabelOf(key: string) {
    // ?. 는 월 자료가 있을 때만 찾으라는 뜻이에요. find 는 조건에 맞는 첫 줄, 없으면 undefined 를 줘요.
    return data?.dayLabels.find((d) => d.date === key)
  }

  // 날짜별 기록에는 라벨 번호가 있어요. 이 함수로 해당 번호의 이름과 색을 찾아요.
  function labelById(id: number) {
    return data?.labels.find((l) => l.id === id)
  }

  // 라벨을 누르면 붙이고, 이미 붙은 라벨을 다시 누르면 뗀다
  async function pickLabel(labelId: number) {
    // 클릭한 순간의 날짜와 현재 라벨을 기억하고 저장 중 표시를 켜요.
    const date = selected
    const current = dayLabelOf(date)
    setBusy(true)
    setPanelError('')
    const interrupted = startChange()

    // 그 날짜에 이 화면이 보던 라벨을 같이 보낸다 (없으면 0). 그사이 다른 화면에서 그 날짜의 라벨이 바뀌었으면
    // 서버가 아무것도 바꾸지 않고 409 로 답하고, 이 달을 다시 받아 와서 지금 라벨을 보여 준다 (Codex 3차 8번)
    if (current !== undefined && current.labelId === labelId) {
      // 같은 라벨을 또 눌렀으므로 그날의 연결만 지워요. 설정에 있는 라벨 종류 자체는 남아요.
      const result = await api<null>('DELETE', `/api/day-labels/${date}?labelId=${current.labelId}`)
      if (result.ok) {
        // filter 로 해당 날짜만 제외한 새 목록을 만들어요. ...prev 로 이전 월 자료의 나머지 항목은 유지해요.
        setData((prev) => prev && { ...prev, dayLabels: prev.dayLabels.filter((d) => d.date !== date) })
      } else {
        showError(result, [409])
      }
    } else {
      // 다른 라벨을 고르면 새 번호와 화면이 기억하던 이전 번호를 함께 보내요.
      const result = await api<DayLabel>('PUT', `/api/day-labels/${date}`, {
        labelId,
        previousLabelId: current === undefined ? 0 : current.labelId,
      })
      const saved = result.data
      if (result.ok && saved !== null) {
        // 받아 둔 달과 같은 달일 때만 화면에 넣는다
        // 날짜당 한 줄만 남기려고 같은 날짜의 이전 항목을 걸러 내고 서버에서 확인한 줄을 붙여요.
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
    // 성공과 실패 모두 저장 중 표시를 풀고 미뤘던 조회가 있는지 확인해요.
    setBusy(false)
    finishChange(interrupted)
  }

  // 일정 넣기. 고른 날짜에 "일정 추가" 칸의 값으로 넣는다.
  // 요청 번호를 붙여 보낸다: 앞서 보냈는데 답을 받지 못한 것(20초 멈춤, 연결 끊김, 저장 중 다른 메뉴로 감)과 내용이 같으면
  // 같은 번호라서 서버가 먼저 만든 일정을 돌려준다. 같은 일정이 두 개 생기지 않는다 (독립 리뷰 C3)
  async function addSchedule() {
    // 1단계. 날짜를 포함한 주문서를 만들어요. 같은 내용을 재전송할 때 알아볼 수 있도록 번호까지 초안에 남겨요.
    const values: AddFormValues = addDraft.values
    const pending = pendingRequest(addDraft.pending, { ...values, date: selected })
    changeAddDraft({ values, pending })
    setBusy(true)
    setAddError('')
    setPanelError('')
    const interrupted = startChange()
    // 2단계. 서버에 보내요. ...pending.sent 는 앞서 준비한 일정의 각 칸을 펼쳐 새 상자에 넣는 문법이에요.
    const result = await api<Schedule>('POST', '/api/schedules/range', { ...pending.sent, requestId: pending.requestId })
    setBusy(false)
    finishChange(interrupted)
    const saved = result.data
    // 3단계. 저장된 일정을 받지 못하면 안내를 보이고 입력을 비우기 전에 끝내요.
    if (!result.ok || saved === null) {
      // 실패하면 칸을 그대로 둔다 (다시 누르면 같은 요청 번호로 간다). 까닭은 칸 바로 아래에 보인다
      setAddError(result.message)
      return
    }
    // 성공했을 때만 칸을 비운다. 이 화면이 이미 사라졌어도(다른 메뉴로 감) 맡겨 둔 칸을 비워서, 돌아왔을 때 같은 글이 남지 않게 한다
    finishAdd(pending.requestId)
    // 4단계. 이달에 걸친 일정이면 같은 번호를 중복으로 남기지 않게 교체하고 시작일과 시각 순으로 정리해요.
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
      // 응답을 기다리는 사이 탭에 맡긴 초안이 달라졌을 수 있어 다시 읽고 요청 번호를 비교해요.
      const stored = readAddDraft(loadDraft(SCHEDULE_DRAFT, meId, 'new'))
      if (stored.pending?.requestId === requestId) {
        saveDraft(SCHEDULE_DRAFT, meId, 'new', { values: clearedAfterAdd(stored.values), pending: null })
      }
    }
    // 화면 안의 초안도 따로 확인해요. clearedAfterAdd 는 제목·종료일·끝 시각만 비우고 시작 시각 등은 유지해요.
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
    // 예를 들어 일정 42번은 /api/schedules/range/42 로 보내요. 편집을 시작할 때의 변경 번호도 values 에 들어 있어요.
    const result = await api<Schedule>('PUT', `/api/schedules/range/${id}`, values)
    setBusy(false)
    finishChange(interrupted)
    const saved = result.data
    if (!result.ok || saved === null) {
      // 404 = 다른 탭에서 이 일정을 지웠다. 409 = 다른 탭·다른 기기에서 이 일정을 고쳤다 (판 번호가 다름).
      // 둘 다 저장되지 않았으므로, 고치기 칸을 닫고 이 달을 다시 받아 와서 지금 내용을 보여 준다
      showError(result, [404, 409])
      return false
    }
    // 저장에 성공한 내용만 반영해요. 자료가 없는 상태라면 이번 결과로 목록 전체를 만들지 않아요.
    setData((prev) => {
      if (prev === null) {
        return prev
      }
      // 먼저 수정 전 줄을 뺀 뒤 이달에 계속 보인다면 새 줄을 넣어요. 다른 달로 완전히 옮겼다면 빼기만 해요.
      const others = prev.schedules.filter((s) => s.id !== id)
      // 이 달 화면에 계속 보이는 일정이면 넣고(이달에 시작하거나, 이전 달부터 이어짐), 아니면 뺀다
      const schedules = inMonthView(saved, prev.month) ? sortByTime([...others, saved]) : others
      return { ...prev, schedules }
    })
    // 같은 달의 다른 날짜로 옮겼거나, 고른 날짜에 더는 보이지 않으면(밤을 넘기지 않게 고침) 그 일정의 날짜를 보여 준다.
    // 전날부터 이어지는 줄에서 고쳤고 여전히 이어지면 고른 날짜에 그대로 둔다 (독립 리뷰 E6).
    // 요청을 보낼 때의 달(year, month)이 아니라 지금 보고 있는 달과 비교한다 (그사이 달이 바뀌었으면 고르지 않는다)
    // 날짜 글자의 첫 일곱 자리가 연월이에요. 지금 보는 달 안에서 옮겼으면 해당 일정이 있는 날짜를 골라요.
    if (saved.date.slice(0, 7) === viewing.current) {
      setSelected((day) => (saved.date !== beforeDate || !showsOn(saved, day) ? saved.date : day))
    }
    setEditingId(null)
    return true
  }

  // 일정 지우기. 먼저 한 번 묻는다 (휴대폰에서 바로 옆의 "고치기"를 누르려다 잘못 누르는 일이 있다. 되돌리기는 없다 — 독립 리뷰 C10).
  // 화면이 받은 판 번호를 같이 보낸다
  async function deleteSchedule(schedule: Schedule) {
    // 확인 창에서 취소를 누르면 서버 요청 없이 끝나요. 승인하면 본인이 마지막으로 읽었던 변경 번호와 함께 요청해요.
    if (!window.confirm(`'${schedule.title}' 일정을 지울까요? 휴지통에서 30일 안에 복원할 수 있어요.`)) {
      return
    }
    setBusy(true)
    setPanelError('')
    const interrupted = startChange()
    const result = await api<null>('DELETE', `/api/schedules/${schedule.id}?revision=${schedule.revision}`)
    // 서버가 성공했다고 한 경우에만 목록에서 지워요. 실제 장부에서는 휴지통으로 옮겨요.
    if (result.ok) {
      setData((prev) => prev && { ...prev, schedules: prev.schedules.filter((s) => s.id !== schedule.id) })
    } else {
      // 404 = 다른 탭에서 이미 지웠다. 409 = 다른 화면에서 고쳤다 (지우지 않았다). 이 달을 다시 받아 온다
      showError(result, [404, 409])
    }
    setBusy(false)
    finishChange(interrupted)
  }

  // 고른 날짜에 보이는 일정: 이전 날짜에 시작해 이날까지 이어지는 일정(먼저) + 이날 시작하는 일정 (독립 리뷰 E6)
  const dayEntries = data === null ? [] : schedulesOn(data.schedules, selected)
  const selectedLabel = dayLabelOf(selected)
  // 고치기 칸을 연 일정이 고른 날짜에 아직 있는지. 이 탭으로 돌아와 다시 받은 달에서 그 일정이 없어졌으면
  // (다른 화면에서 지웠거나 다른 날로 옮김) 고치기 칸은 사라진다. 그때는 "일정 추가" 칸을 다시 보이고 까닭을 알려 준다
  // some 은 조건에 맞는 항목이 하나라도 있는지 확인해요. 목록이 바뀌어 편집 대상이 사라졌다면 다시 추가할 수 있게 해요.
  const editingShown = editingId !== null && dayEntries.some((entry) => entry.schedule.id === editingId)
  const editingLost = editingId !== null && data !== null && !editingShown

  // 그 날짜 칸에 보이는 일정 수 (전날부터 이어지는 일정도 센다)
  // 이 날짜에 조금이라도 걸친 일정을 골라 개수를 세어요. 시작일만 보면 전날 밤부터 이어진 일정을 놓쳐요.
  function countOn(key: string) {
    return data === null ? 0 : data.schedules.filter((s) => showsOn(s, key)).length
  }

  // 아래 JSX 는 HTML 처럼 생긴 화면 설명이에요. {조건 && 화면} 은 조건에 맞을 때만 해당 부분을 그려요.
  // 달 이동 단추 → 달력 → 고른 날의 라벨 → 일정 목록 → 추가 양식 순서로 읽어 보세요.
  return (
    <>
      <MonthNav year={year} month={month} onChange={showMonth} onToday={goToday} disabled={busy} />

      {loadError !== '' && (
        <p className="error" role="alert">
          {loadError}
        </p>
      )}
      {data === null && loadError === '' && <p className="sub">불러오는 중...</p>}

      {data !== null && (
        <div className="calendar-layout">
          <section aria-label="달력">
            {/* 라벨마다 이번 달에 몇 번 붙였는지 */}
            <div className="legend">
              {data.labels.map((label) => {
                // map 은 라벨마다 아래 코드를 실행해요. color.fg 는 글자색이고 count 는 해당 라벨이 붙은 날짜의 수예요.
                const color = colorOf(label.color)
                // 이전 달에서 넘어온 일정의 시작일 라벨은 이달 사용 횟수에서 제외한다.
                const count = data.dayLabels.filter((d) => d.labelId === label.id && d.date.startsWith(`${data.month}-`)).length
                return (
                  <span key={label.id} className="legend-item">
                    <span className="legend-dot" style={{ background: color.fg }} aria-hidden="true"></span>
                    {label.name} {count}
                  </span>
                )
              })}
            </div>

            <MonthGrid
              year={year}
              month={month}
              selected={selected}
              today={today}
              disabled={busy}
              onSelect={(key) => {
                // 날짜를 새로 누르면 선택일을 바꾸고 이전 날짜에서 남았던 안내와 편집 상태를 지워요.
                setSelected(key)
                setPanelError('')
                setAddError('')
                setEditingId(null)
              }}
              describe={(key) => {
                // describe 는 눈으로 보는 점과 색을 날짜·라벨 이름·일정 개수로 풀어 화면 읽기 도구에 알려 줘요.
                const dayLabel = dayLabelOf(key)
                const label = dayLabel ? labelById(dayLabel.labelId) : undefined
                const count = countOn(key)
                return `${koreanDate(key)}${label ? `, ${label.name}` : ''}${count > 0 ? `, 일정 ${count}개` : ''}`
              }}
              renderCell={(key) => {
                // renderCell 은 실제 한 칸에 넣을 라벨과 점을 그려요. 색 정보가 있을 때만 라벨에 바탕과 글자색을 칠해요.
                const dayLabel = dayLabelOf(key)
                const label = dayLabel ? labelById(dayLabel.labelId) : undefined
                const hasSchedule = countOn(key) > 0
                const color = label ? colorOf(label.color) : null
                return (
                  <>
                    {label && color && (
                      <span className="tag" style={{ background: color.bg, color: color.fg }}>
                        {label.name}
                      </span>
                    )}
                    {hasSchedule && <span className="dot" aria-hidden="true"></span>}
                  </>
                )
              }}
            />
          </section>

          <section className="panel day-panel" aria-labelledby="day-title">
            <h2 id="day-title">{koreanDate(selected)}</h2>

            <DayLabelPicker
              labels={data.labels}
              selectedLabelId={selectedLabel ? selectedLabel.labelId : null}
              busy={busy}
              onPick={pickLabel}
            />

            {panelError !== '' && (
              <p className="error" role="alert">
                {panelError}
              </p>
            )}
            {editingLost && (
              <p className="error" role="alert">
                고치던 일정이 다른 화면에서 지워졌거나 바뀌어서 이 날짜에 더는 없어요. 고치던 내용은 저장하지 않았어요.
              </p>
            )}

            <h3>일정</h3>
            <ScheduleList
              entries={dayEntries}
              editingId={editingId}
              busy={busy}
              onEdit={(id) => {
                // "고치기"를 누르면 바로 서버에 보내지 않고 편집하고 있는 일정 번호만 기억해요.
                setEditingId(id)
                setPanelError('')
              }}
              onCancelEdit={() => setEditingId(null)}
              onSave={updateSchedule}
              onDelete={deleteSchedule}
            />

            {/* 일정을 고치는 동안에는 추가 칸을 숨긴다 (비슷한 칸 두 개가 같이 보이면 헷갈린다). 숨겨도 입력한 값은 남는다 */}
            <ScheduleForm
              date={selected}
              values={addDraft.values}
              onChange={(values) => {
                // 글자가 바뀔 때마다 초안을 다시 기억해요. 추가 버튼을 눌렀을 때 이전 요청과 같은 내용인지 비교할 수 있어요.
                changeAddDraft({ values, pending: addDraft.pending })
                setAddError('')
              }}
              error={addError}
              busy={busy}
              hidden={editingShown}
              onAdd={addSchedule}
            />
          </section>
        </div>
      )}
    </>
  )
}

export default CalendarPage
