// 이 파일 한눈에 보기: NotificationBell.tsx
// ==========================================================================
// [달력 위의 종을 눌렀을 때]
// App에서 만든 이 버튼을 PlannerApp이 받아 보여 줘요. 닫혀 있을 때는 안 읽은 개수를 표시해요.
// 클릭하면 toggle이 알림 목록을 가져오고, showList가 목록을 그린 뒤 이번에 보여 준 새 알림의
// 번호만 모아 읽음으로 표시해 달라고 해요. 서버 쪽 입구는 NotificationController예요.
//
// [33개를 아직 읽지 않았다면]
// 서버가 새 알림을 최대 30개 먼저 돌려줘요. 이 30개만 읽음으로 바꾸고 나면 종에는 3개가 남아요.
// 닫고 다시 열면 아직 못 본 3개를 먼저 볼 수 있어요. 분마다 알림 자체를 만드는 건 서버의
// ReminderJob이고, 여기서 분마다 하는 일은 서버에 이미 있는 알림을 조회하는 거예요.
// ==========================================================================

// import로 React 도구를 가져와요. NotificationItem은 알림 한 건, NotificationList는
// items라는 목록과 unreadCount라는 안 읽은 개수를 담은 서버 응답의 모양이에요.
import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react'
import { useSettingsPreferences } from './settingsPreferences'
import { api, getCurrentUserId } from './api'
import { ddayBadgeClass } from './dday'
import { shortDateTime } from './dates'
import { createLatest } from './latest'
import {
  countUnseenTaskDeadlines,
  markTaskDeadlinesSeen,
  TASKS_CHANGED_EVENT,
  upcomingTaskDeadlines,
  type TaskDeadline,
} from './ui/data/taskDeadlines'
import { readLegacyBoard } from './ui/data/serverTasks'
import type { NotificationItem, NotificationList } from './types'
import { tr, trServer } from './i18n'

// 안 읽은 알림 수를 다시 받아 오는 간격 (60초)
// 60_000은 읽기 편하게 구분한 60000밀리초예요. 1000밀리초가 1초예요.
const REFRESH_MS = 60_000

// 화면 오른쪽 위의 종 버튼. 안 읽은 알림 수를 보여 주고, 누르면 알림 목록(안 읽은 것 먼저, 최대 30개)이 열린다.
// 로그인한 동안 60초마다 서버에 다시 묻는다. 다른 탭을 보고 있거나 창을 내려 두었을 때는 묻지 않는다
function NotificationBell() {
  const { preferences } = useSettingsPreferences()
  return preferences.appNotifications ? <ActiveNotificationBell /> : null
}

function ActiveNotificationBell() {
  // useState는 React가 기억하는 값과 바꾸는 함수를 줘요. setUnread(3)을 부르면
  // 다음에 그리는 화면에서 unread는 3이에요. open은 종의 목록이 열렸는지 기억해요.
  const [unread, setUnread] = useState(0)
  const [open, setOpen] = useState(false)
  // 이 브라우저에만 있는 할 일 마감 알림. 서버 알림을 받지 못할 때만 대신 보여 줘요
  const [deadlines, setDeadlines] = useState<TaskDeadline[]>([])
  const [taskUnread, setTaskUnread] = useState(0)
  // 서버 알림을 받지 못했는지. 그동안은 기기에 남아 있는 할 일로 마감을 대신 세요
  const [serverFailed, setServerFailed] = useState(false)
  // 목록을 열 때 받아 온 알림들. null = 받는 중
  // null이면 아직 받기 전, []이면 성공했지만 보여 줄 알림이 0개예요.
  const [items, setItems] = useState<NotificationItem[] | null>(null)
  const [error, setError] = useState('')
  // 이번에 열었을 때 목록에 다 들지 못해 아직 안 읽은 채로 남은 알림 수
  const [left, setLeft] = useState(0)
  // useRef의 .current에 다시 그려도 유지할 값을 담아요. 아래 JSX의 ref가 실제 버튼과
  // 목록 상자를 이어 줘서 어디를 눌렀는지 확인하고 키보드 초점을 옮길 수 있어요.
  const boxRef = useRef<HTMLDivElement>(null)
  const buttonRef = useRef<HTMLButtonElement>(null)
  // 목록을 열고 닫을 때마다 1씩 늘어나는 번호. 닫았다가 다시 열었을 때 앞서 보낸 요청의 답이 늦게 와도 무시하려고 쓴다
  const openCount = useRef(0)
  useLayoutEffect(() => () => { openCount.current += 1 }, [])
  // 안 읽은 수를 바꾸는 요청(1분 조회, 목록 받기, 읽음 처리)의 순서표. 먼저 보낸 요청의 답이 늦게 와서 더 새 숫자를 덮지 않게 한다
  const unreadOrder = useRef(createLatest())
  // 열린 목록의 내용을 바꾸는 답(열 때 받은 목록, 열려 있는 동안 1분 조회가 받은 목록)의 순서표. 늦게 온 예전 목록이 새 목록을 덮지 않게 한다
  // 숫자와 목록을 따로 비교하는 이유가 있어요. 읽음 처리 결과로 숫자가 0이 돼도
  // 방금 펼쳐서 보고 있는 목록의 새 알림 표시는 그대로 두고 싶기 때문이에요.
  const listOrder = useRef(createLatest())
  // 몇 번째 열기의 목록이 지금 화면에 있는지, 몇 번째 열기의 목록 받기가 실패했는지 (-1 = 없음)
  const listShownFor = useRef(-1)
  const listFailedFor = useRef(-1)
  // 종 위에 지금 보이는 안 읽은 수. 1분 조회가 "숫자가 바뀌었는지" 비교할 때 쓴다 (타이머 안에서는 상태 값이 처음 값으로 보여서 따로 적어 둔다)
  const unreadNow = useRef(0)

  // 종 위의 숫자를 바꾼다
  // useCallback은 다음에 화면을 다시 그려도 같은 함수를 쓸 수 있게 해요.
  // 타이머가 읽을 최신 개수와 화면에서 보여 줄 개수를 한 번에 맞춰요.
  const showUnread = useCallback((count: number) => {
    unreadNow.current = count
    setUnread(count)
  }, [])

  // 받아 온 목록을 그리고, 그중 안 읽은 알림을 서버에 "읽음"으로 알린다 (목록을 열어 보여 준 것은 읽은 것으로 본다).
  // mine = 몇 번째 열기의 목록인지, background = 사람이 누르지 않은 요청인지 (열린 목록을 1분 조회가 새로 바꿀 때)
  const showList = useCallback(
    async (mine: number, list: NotificationList, background: boolean) => {
      setItems(list.items)
      listShownFor.current = mine
      listFailedFor.current = -1
      // 서버에는 "이번에 보여 준 안 읽은 알림은 이것들"이라고 번호로 알린다. 목록에 들지 못한 알림은 안 읽은 채로 남는다
      // filter는 조건에 맞는 것만 남기고 map은 원하는 값만 꺼내요. 예를 들어 7번과 5번은
      // 새 알림이고 6번만 읽었다면 서버에 보낼 번호는 [7, 5]예요.
      const shownUnread = list.items.filter((item) => !item.read).map((item) => item.id)
      if (shownUnread.length === 0) {
        setLeft(0)
        return
      }
      // 읽음 요청을 보내기 직전에 번호를 받아 둬요. await를 지나는 동안 그보다 더 최신의 답이
      // 먼저 반영됐다면 apply가 false를 주므로 종의 숫자를 예전 값으로 되돌리지 않아요.
      const readSeq = unreadOrder.current.next()
      const marked = await api<NotificationList>('POST', '/api/notifications/read', { ids: shownUnread }, { background })
      if (marked.ok && marked.data !== null) {
        // 종 위의 숫자는 목록을 닫았어도 바꾼다 (서버는 이미 읽음으로 바꿨다. 예전에는 닫으면 예전 숫자가 1분 동안 남았다)
        if (unreadOrder.current.apply(readSeq)) {
          showUnread(marked.data.unreadCount)
        }
        // 목록 안의 '더 있어요' 안내는 그동안 닫았다가 다시 열지 않았을 때만 바꿔요.
        if (openCount.current === mine) {
          setLeft(marked.data.unreadCount)
        }
      // 읽음 처리에 실패하면 이 자리에서 개수를 임의로 빼지 않아요. 이후 서버 조회로 다시 확인해요.
      }
    },
    [showUnread],
  )

  // 할 일 마감을 다시 계산해요. 서버 알림이 살아 있으면 서버가 보내 주므로 여기서는 세지 않아요.
  // 서버에 닿지 못할 때만 기기에 남아 있는 할 일로 마감을 대신 보여 줘요.
  // 서버에 닿지 못했는지와 종이 열렸는지는 ref로도 기억해, 60초 조회가 이 함수를 바로 부를 수 있게 해요.
  const openRef = useRef(false)
  useLayoutEffect(() => { openRef.current = open }, [open])
  const serverFailedRef = useRef(false)
  const markServerFailed = useCallback((failed: boolean) => {
    serverFailedRef.current = failed
    setServerFailed(failed)
  }, [])
  const syncTaskDeadlines = useCallback(() => {
    if (!serverFailedRef.current) {
      setDeadlines([])
      setTaskUnread(0)
      return
    }
    const userId = getCurrentUserId()
    const localTasks = userId === null ? [] : readLegacyBoard(userId).tasks
    const next = upcomingTaskDeadlines(localTasks)
    setDeadlines(next)
    if (openRef.current && document.visibilityState === 'visible') {
      markTaskDeadlinesSeen(next)
      setTaskUnread(0)
    } else {
      setTaskUnread(countUnseenTaskDeadlines(next))
    }
  }, [])

  // 처음 한 번과 할 일이 바뀔 때(같은 탭·다른 탭), 탭으로 돌아올 때 마감을 다시 세요.
  // 날짜가 바뀌면 D-day도 달라지므로 60초 조회(refresh)가 끝날 때도 함께 다시 계산해요.
  useEffect(() => {
    syncTaskDeadlines()
    window.addEventListener(TASKS_CHANGED_EVENT, syncTaskDeadlines)
    window.addEventListener('storage', syncTaskDeadlines)
    document.addEventListener('visibilitychange', syncTaskDeadlines)
    return () => {
      window.removeEventListener(TASKS_CHANGED_EVENT, syncTaskDeadlines)
      window.removeEventListener('storage', syncTaskDeadlines)
      document.removeEventListener('visibilitychange', syncTaskDeadlines)
    }
  }, [syncTaskDeadlines])

  // 안 읽은 수를 처음 한 번, 그리고 60초마다 받아 온다.
  // 자동 조회는 background로 보내요. '로그인 유지'를 끈 경우 화면을 켜 두기만 해도 사용자 활동으로 기록되는 일을 막아요.
  // 목록이 열려 있는데 안 읽은 수가 바뀌었으면(새 알림이 왔거나 다른 탭에서 읽음) 열린 목록도 이 답으로 바꾼다.
  // 예전에는 숫자만 바뀌어서, 열린 목록은 "아직 알림이 없어요"인데 종 위에는 1이 떠 있었다 (Codex 3차 4번).
  // 열었을 때 목록 받기가 실패해서 오류만 보이던 목록도, 1분 조회가 성공하면 그 목록으로 바꾼다
  // useEffect는 화면에 나타난 뒤 이어서 할 일을 정해요. refresh를 한 번 실행하고
  // setInterval로 반복해요. 마지막에 반환하는 함수는 화면을 떠날 때 반복을 정리해요.
  useEffect(() => {
    let cancelled = false
    async function refresh() {
      if (document.visibilityState !== 'visible') {
        return
      }
      const seq = unreadOrder.current.next()
      const listSeq = listOrder.current.next()
      // 보내는 순간 목록이 몇 번째 열기였는지 적어 둔다. 답이 오기 전에 닫거나 다시 열었으면 목록은 건드리지 않는다
      const openedAs = openCount.current
      // GET은 목록을 읽는 요청이에요. 본문이 없어 undefined를 넣고, 그다음에 자동 조회임을 표시해요.
      const result = await api<NotificationList>('GET', '/api/notifications', undefined, { background: true })
      // 서버에 닿지 못했으면 기기에 남아 있는 할 일로 마감을 대신 보여 주고, 1분 뒤에 다시 물어요.
      // 더 나중에 보낸 요청의 답이 이미 반영됐으면 이 답은 버려요
      if (cancelled || document.visibilityState !== 'visible') {
        return
      }
      if (!result.ok || result.data === null) {
        markServerFailed(true)
        syncTaskDeadlines()
        return
      }
      markServerFailed(false)
      syncTaskDeadlines()
      if (!unreadOrder.current.apply(seq)) {
        return
      }
      const changed = result.data.unreadCount !== unreadNow.current
      showUnread(result.data.unreadCount)
      // 보내기 전에 열려 있던 바로 그 목록이고, 숫자가 바뀌었거나 처음 읽기에 실패했다면
      // 목록을 다시 보여 줘요. 닫아 둔 목록에 도착한 알림까지 자동으로 읽음 처리하지 않게 해요.
      const sameOpening = openCount.current === openedAs
      const listNeedsIt =
        (listShownFor.current === openedAs && changed) || listFailedFor.current === openedAs
      if (sameOpening && listNeedsIt && listOrder.current.apply(listSeq)) {
        setError('')
        await showList(openedAs, result.data, true)
      }
    }
    refresh()
    const timer = window.setInterval(refresh, REFRESH_MS)
    // 다른 탭에 있다가 돌아오면 1분을 기다리지 않고 바로 묻는다
    document.addEventListener('visibilitychange', refresh)
    // 반복 실행과 탭 전환 감지를 해제해요. 이미 출발한 요청에는 cancelled로 '이제 쓰지 않음'을 표시해요.
    return () => {
      cancelled = true
      window.clearInterval(timer)
      document.removeEventListener('visibilitychange', refresh)
    }
  }, [showList, showUnread, markServerFailed, syncTaskDeadlines])

  // 목록이 열려 있는 동안: 바깥을 누르거나 Esc 를 누르면 닫는다
  useEffect(() => {
    if (!open) {
      return
    }
    // 누른 위치가 종 상자 안에 있는지 contains로 봐요. 안쪽이라면 그대로 두고 바깥일 때만 닫아요.
    // 번호도 바꿔서 닫기 전에 출발한 목록 응답을 구분해요.
    function onPointerDown(event: PointerEvent) {
      if (boxRef.current !== null && !boxRef.current.contains(event.target as Node)) {
        openCount.current += 1
        listShownFor.current = -1
        listFailedFor.current = -1
        setOpen(false)
      }
    }
    function onKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        openCount.current += 1
        listShownFor.current = -1
        listFailedFor.current = -1
        setOpen(false)
        // 키보드로 닫았으면 원래 버튼으로 초점을 돌려줘요. ?.는 아직 버튼이 없으면 건너뛰어요.
        buttonRef.current?.focus()
      }
    }
    document.addEventListener('pointerdown', onPointerDown)
    document.addEventListener('keydown', onKeyDown)
    return () => {
      document.removeEventListener('pointerdown', onPointerDown)
      document.removeEventListener('keydown', onKeyDown)
    }
  }, [open])

  // 종 버튼: 닫혀 있으면 열고 목록을 받아 온 뒤 읽음으로 바꾼다. 열려 있으면 닫는다
  async function toggle() {
    openCount.current += 1
    listShownFor.current = -1
    listFailedFor.current = -1
    if (open) {
      setOpen(false)
      return
    }
    // 닫힌 상태에서 눌렀다면 이번 열기 번호를 기억하고 이전 내용과 오류를 비워요.
    // setItems(null) 때문에 기다리는 동안 '불러오는 중...'이 표시돼요.
    const mine = openCount.current
    setOpen(true)
    setItems(null)
    setError('')
    setLeft(0)

    const seq = unreadOrder.current.next()
    const listSeq = listOrder.current.next()
    const result = await api<NotificationList>('GET', '/api/notifications')
    // 예를 들어 1번 열기 중 닫고 다시 열어 3번이 됐다면 1번에서 보낸 답을 여기서 버려요.
    if (openCount.current !== mine) {
      return
    }
    // 열기를 누른 뒤 탭을 떠났다면 보지 못한 목록을 읽음으로 바꾸지 않아요.
    // 돌아올 때 자동 조회가 이 열기의 첫 목록을 다시 받아요.
    if (document.visibilityState !== 'visible') {
      listFailedFor.current = mine
      return
    }
    if (!result.ok || result.data === null) {
      setError(result.message)
      // 실패한 열기 번호를 기억하므로 다음 자동 조회가 성공할 때 다시 열지 않아도 복구할 수 있어요.
      listFailedFor.current = mine
      markServerFailed(true)
      syncTaskDeadlines()
      return
    }
    markServerFailed(false)
    syncTaskDeadlines()
    // 목록은 받아 온 그대로(안 읽은 것은 진하게, 맨 위에) 보여 준다.
    // 목록을 받는 동안에는 1분 조회가 목록을 건드리지 않으므로, 이 답이 이번 열기의 첫 목록이다
    listOrder.current.apply(listSeq)
    if (unreadOrder.current.apply(seq)) {
      showUnread(result.data.unreadCount)
    }
    await showList(mine, result.data, false)
  }

  // 아래 JSX에서 onClick={toggle}은 버튼을 누를 때 이 함수를 실행하라는 뜻이에요.
  // 0이면 배지를 숨겨요. 배지와 화면 읽기 프로그램 모두 서버가 센 전체 개수를 알려 줘요.
  // 서버에 닿지 못할 때는 기기의 할 일 마감 수를 더해요.
  const totalUnread = serverFailed ? unread + taskUnread : unread
  // {open && (...)} 안은 열렸을 때만 나타나요. items.map은 알림마다 줄을 하나씩 만들어요.
  // item.message는 서버가 만든 문장이고, shortDateTime은 알림을 만든 시각을 읽기 쉽게 바꿔요.
  return (
    <div className="bell" ref={boxRef}>
      <button
        ref={buttonRef}
        type="button"
        className="icon-button bell-button"
        data-long-count={totalUnread >= 1000 || undefined}
        aria-label={totalUnread > 0 ? tr('알림, 안 읽은 알림 {0}개', totalUnread) : tr('알림')}
        aria-expanded={open}
        aria-controls="notification-panel"
        onClick={toggle}
      >
        <svg aria-hidden="true" width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
          <path d="M6 16v-5a6 6 0 0 1 12 0v5l1.5 2h-15z"></path>
          <path d="M10 20.5a2 2 0 0 0 4 0"></path>
        </svg>
        {totalUnread > 0 && (
          <span className="bell-badge" aria-hidden="true">
            {totalUnread}
          </span>
        )}
      </button>

      {open && (
        <section id="notification-panel" className="bell-panel" aria-label={tr('알림 목록')}>
          <h2>{tr('알림')}</h2>
          {/* 서버 알림을 받지 못할 때만, 기기에 남아 있는 할 일로 마감을 대신 보여 줘요 */}
          {serverFailed && deadlines.length > 0 && (
            <div className="flex flex-col gap-1">
              <h3 className="m-0 font-label text-label-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                {tr('할 일 마감')}
              </h3>
              <ul className="bell-list">
                {deadlines.map((deadline) => (
                  <li key={deadline.key}>
                    <span className="bell-message">
                      <span
                        className={`inline-flex items-center rounded-full px-1.5 py-0.5 mr-1.5 font-mono text-[0.6875rem] font-semibold align-middle ${ddayBadgeClass(
                          deadline.tone,
                        )}`}
                      >
                        {deadline.label}
                      </span>
                      {deadline.task.title}
                    </span>
                    <span className="bell-time">{deadline.caption}</span>
                  </li>
                ))}
              </ul>
            </div>
          )}
          {error !== '' && (
            <p className="error" role="alert">
              {error}
            </p>
          )}
          {items === null && error === '' && <p className="sub small">{tr('불러오는 중...')}</p>}
          {items !== null && items.length === 0 && deadlines.length === 0 && (
            <p className="sub small">
              {tr('아직 알림이 없어요. 일정을 넣을 때 알림을 고르면 그 시각에, 마감이 가까운 할 일이 있으면 여기에 떠요.')}
            </p>
          )}
          {/* 목록에 다 들지 못한 안 읽은 알림이 남아 있으면 알려 준다 (닫았다 다시 열면 맨 위에 보인다) */}
          {items !== null && left > 0 && (
            <p className="sub small">{tr('아직 못 본 알림이 {0}개 더 있어요. 닫았다가 다시 열면 보여요.', left)}</p>
          )}
          {items !== null && items.length > 0 && (
            <ul className="bell-list">
              {items.map((item) => (
                <li key={item.id} className={item.read ? undefined : 'unread'}>
                  <span className="bell-message">
                    {!item.read && <span className="visually-hidden">{tr('새 알림: ')}</span>}
                    {trServer(item.message)}
                  </span>
                  <span className="bell-time">{shortDateTime(item.createdAt)}</span>
                </li>
              ))}
            </ul>
          )}
        </section>
      )}
    </div>
  )
}

export default NotificationBell
