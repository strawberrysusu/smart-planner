import { useCallback, useEffect, useRef, useState } from 'react'
import { api } from './api'
import { shortDateTime } from './dates'
import { createLatest } from './latest'
import type { NotificationItem, NotificationList } from './types'

// 안 읽은 알림 수를 다시 받아 오는 간격 (60초)
const REFRESH_MS = 60_000

// 화면 오른쪽 위의 종 버튼. 안 읽은 알림 수를 보여 주고, 누르면 알림 목록(안 읽은 것 먼저, 최대 30개)이 열린다.
// 로그인한 동안 60초마다 서버에 다시 묻는다. 다른 탭을 보고 있거나 창을 내려 두었을 때는 묻지 않는다
function NotificationBell() {
  const [unread, setUnread] = useState(0)
  const [open, setOpen] = useState(false)
  // 목록을 열 때 받아 온 알림들. null = 받는 중
  const [items, setItems] = useState<NotificationItem[] | null>(null)
  const [error, setError] = useState('')
  // 이번에 열었을 때 목록에 다 들지 못해 아직 안 읽은 채로 남은 알림 수
  const [left, setLeft] = useState(0)
  const boxRef = useRef<HTMLDivElement>(null)
  const buttonRef = useRef<HTMLButtonElement>(null)
  // 목록을 열고 닫을 때마다 1씩 늘어나는 번호. 닫았다가 다시 열었을 때 앞서 보낸 요청의 답이 늦게 와도 무시하려고 쓴다
  const openCount = useRef(0)
  // 안 읽은 수를 바꾸는 요청(1분 조회, 목록 받기, 읽음 처리)의 순서표. 먼저 보낸 요청의 답이 늦게 와서 더 새 숫자를 덮지 않게 한다
  const unreadOrder = useRef(createLatest())
  // 열린 목록의 내용을 바꾸는 답(열 때 받은 목록, 열려 있는 동안 1분 조회가 받은 목록)의 순서표. 늦게 온 예전 목록이 새 목록을 덮지 않게 한다
  const listOrder = useRef(createLatest())
  // 몇 번째 열기의 목록이 지금 화면에 있는지, 몇 번째 열기의 목록 받기가 실패했는지 (-1 = 없음)
  const listShownFor = useRef(-1)
  const listFailedFor = useRef(-1)
  // 종 위에 지금 보이는 안 읽은 수. 1분 조회가 "숫자가 바뀌었는지" 비교할 때 쓴다 (타이머 안에서는 상태 값이 처음 값으로 보여서 따로 적어 둔다)
  const unreadNow = useRef(0)

  // 종 위의 숫자를 바꾼다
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
      const shownUnread = list.items.filter((item) => !item.read).map((item) => item.id)
      if (shownUnread.length === 0) {
        setLeft(0)
        return
      }
      const readSeq = unreadOrder.current.next()
      const marked = await api<NotificationList>('POST', '/api/notifications/read', { ids: shownUnread }, { background })
      if (marked.ok && marked.data !== null) {
        // 종 위의 숫자는 목록을 닫았어도 바꾼다 (서버는 이미 읽음으로 바꿨다. 예전에는 닫으면 예전 숫자가 1분 동안 남았다)
        if (unreadOrder.current.apply(readSeq)) {
          showUnread(marked.data.unreadCount)
        }
        if (openCount.current === mine) {
          setLeft(marked.data.unreadCount)
        }
      }
    },
    [showUnread],
  )

  // 안 읽은 수를 처음 한 번, 그리고 60초마다 받아 온다.
  // 사람이 누른 요청이 아니므로 background 로 보낸다. 그래야 창을 띄워 두기만 한 채 30분이 지나면 로그인이 풀린다.
  // 목록이 열려 있는데 안 읽은 수가 바뀌었으면(새 알림이 왔거나 다른 탭에서 읽음) 열린 목록도 이 답으로 바꾼다.
  // 예전에는 숫자만 바뀌어서, 열린 목록은 "아직 알림이 없어요"인데 종 위에는 1이 떠 있었다 (Codex 3차 4번).
  // 열었을 때 목록 받기가 실패해서 오류만 보이던 목록도, 1분 조회가 성공하면 그 목록으로 바꾼다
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
      const result = await api<NotificationList>('GET', '/api/notifications', undefined, { background: true })
      // 서버에 닿지 못했으면 조용히 넘어가고 1분 뒤에 다시 묻는다. 더 나중에 보낸 요청의 답이 이미 반영됐으면 이 답은 버린다
      if (cancelled || !result.ok || result.data === null || !unreadOrder.current.apply(seq)) {
        return
      }
      const changed = result.data.unreadCount !== unreadNow.current
      showUnread(result.data.unreadCount)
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
    return () => {
      cancelled = true
      window.clearInterval(timer)
      document.removeEventListener('visibilitychange', refresh)
    }
  }, [showList, showUnread])

  // 목록이 열려 있는 동안: 바깥을 누르거나 Esc 를 누르면 닫는다
  useEffect(() => {
    if (!open) {
      return
    }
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
    const mine = openCount.current
    setOpen(true)
    setItems(null)
    setError('')
    setLeft(0)

    const seq = unreadOrder.current.next()
    const listSeq = listOrder.current.next()
    const result = await api<NotificationList>('GET', '/api/notifications')
    if (openCount.current !== mine) {
      return
    }
    if (!result.ok || result.data === null) {
      setError(result.message)
      listFailedFor.current = mine
      return
    }
    // 목록은 받아 온 그대로(안 읽은 것은 진하게, 맨 위에) 보여 준다.
    // 목록을 받는 동안에는 1분 조회가 목록을 건드리지 않으므로, 이 답이 이번 열기의 첫 목록이다
    listOrder.current.apply(listSeq)
    if (unreadOrder.current.apply(seq)) {
      showUnread(result.data.unreadCount)
    }
    await showList(mine, result.data, false)
  }

  return (
    <div className="bell" ref={boxRef}>
      <button
        ref={buttonRef}
        type="button"
        className="icon-button bell-button"
        aria-label={unread > 0 ? `알림, 안 읽은 알림 ${unread}개` : '알림'}
        aria-expanded={open}
        aria-controls="notification-panel"
        onClick={toggle}
      >
        <svg aria-hidden="true" width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
          <path d="M6 16v-5a6 6 0 0 1 12 0v5l1.5 2h-15z"></path>
          <path d="M10 20.5a2 2 0 0 0 4 0"></path>
        </svg>
        {unread > 0 && (
          <span className="bell-badge" aria-hidden="true">
            {unread > 99 ? '99+' : unread}
          </span>
        )}
      </button>

      {open && (
        <section id="notification-panel" className="bell-panel" aria-label="알림 목록">
          <h2>알림</h2>
          {error !== '' && (
            <p className="error" role="alert">
              {error}
            </p>
          )}
          {items === null && error === '' && <p className="sub small">불러오는 중...</p>}
          {items !== null && items.length === 0 && (
            <p className="sub small">아직 알림이 없어요. 일정을 넣을 때 알림을 고르면 그 시각에 여기에 떠요.</p>
          )}
          {/* 목록에 다 들지 못한 안 읽은 알림이 남아 있으면 알려 준다 (닫았다 다시 열면 맨 위에 보인다) */}
          {items !== null && left > 0 && (
            <p className="sub small">아직 못 본 알림이 {left}개 더 있어요. 닫았다가 다시 열면 보여요.</p>
          )}
          {items !== null && items.length > 0 && (
            <ul className="bell-list">
              {items.map((item) => (
                <li key={item.id} className={item.read ? undefined : 'unread'}>
                  <span className="bell-message">
                    {!item.read && <span className="visually-hidden">새 알림: </span>}
                    {item.message}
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
