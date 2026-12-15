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

const REFRESH_MS = 60_000

function NotificationBell() {
  const { preferences } = useSettingsPreferences()
  return preferences.appNotifications ? <ActiveNotificationBell /> : null
}

function ActiveNotificationBell() {
  const [unread, setUnread] = useState(0)
  const [open, setOpen] = useState(false)
  const [deadlines, setDeadlines] = useState<TaskDeadline[]>([])
  const [taskUnread, setTaskUnread] = useState(0)
  const [serverFailed, setServerFailed] = useState(false)
  const [items, setItems] = useState<NotificationItem[] | null>(null)
  const [error, setError] = useState('')
  const [left, setLeft] = useState(0)
  const boxRef = useRef<HTMLDivElement>(null)
  const buttonRef = useRef<HTMLButtonElement>(null)
  const openCount = useRef(0)
  useLayoutEffect(() => () => { openCount.current += 1 }, [])
  const unreadOrder = useRef(createLatest())
  const listOrder = useRef(createLatest())
  const listShownFor = useRef(-1)
  const listFailedFor = useRef(-1)
  const unreadNow = useRef(0)

  const showUnread = useCallback((count: number) => {
    unreadNow.current = count
    setUnread(count)
  }, [])

  const showList = useCallback(
    async (mine: number, list: NotificationList, background: boolean) => {
      setItems(list.items)
      listShownFor.current = mine
      listFailedFor.current = -1
      const shownUnread = list.items.filter((item) => !item.read).map((item) => item.id)
      if (shownUnread.length === 0) {
        setLeft(0)
        return
      }
      const readSeq = unreadOrder.current.next()
      const marked = await api<NotificationList>('POST', '/api/notifications/read', { ids: shownUnread }, { background })
      if (marked.ok && marked.data !== null) {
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

  useEffect(() => {
    let cancelled = false
    async function refresh() {
      if (document.visibilityState !== 'visible') {
        return
      }
      const seq = unreadOrder.current.next()
      const listSeq = listOrder.current.next()
      const openedAs = openCount.current
      const result = await api<NotificationList>('GET', '/api/notifications', undefined, { background: true })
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
    document.addEventListener('visibilitychange', refresh)
    return () => {
      cancelled = true
      window.clearInterval(timer)
      document.removeEventListener('visibilitychange', refresh)
    }
  }, [showList, showUnread, markServerFailed, syncTaskDeadlines])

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
    if (document.visibilityState !== 'visible') {
      listFailedFor.current = mine
      return
    }
    if (!result.ok || result.data === null) {
      setError(result.message)
      listFailedFor.current = mine
      markServerFailed(true)
      syncTaskDeadlines()
      return
    }
    markServerFailed(false)
    syncTaskDeadlines()
    listOrder.current.apply(listSeq)
    if (unreadOrder.current.apply(seq)) {
      showUnread(result.data.unreadCount)
    }
    await showList(mine, result.data, false)
  }

  const totalUnread = serverFailed ? unread + taskUnread : unread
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
