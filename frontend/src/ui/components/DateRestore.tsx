import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import { api, getCurrentUserId } from '../../api'
import { restoreSchedule } from '../../review/trashUndo'
import './EventQuickMenu.css'
import { tr } from '../../i18n'

type Props = { mobile?: boolean; target?: HTMLElement | null; selectedDate: string; onRestored: (date: string) => void }
type Item = { id: number; revision: number; date: string; endDate: string | null }
type Page = { items: Item[]; hasMore: boolean }
type Menu = { date: string; x: number; y: number; trigger: HTMLElement }

export default function DateRestore({ mobile, target, selectedDate, onRestored }: Props) {
  const [menu, setMenu] = useState<Menu | null>(null)
  const [notice, setNotice] = useState('')
  const [busy, setBusy] = useState(false)
  const restoring = useRef(false)
  const mounted = useRef(false)
  useLayoutEffect(() => {
    mounted.current = true
    return () => { mounted.current = false }
  }, [])
  const popup = useRef<HTMLDivElement>(null)

  useEffect(() => {
    if (mobile) return
    function open(event: MouseEvent) {
      if (event.defaultPrevented || !(event.target instanceof window.Element)) return
      const trigger = event.target.closest<HTMLElement>('[data-restore-date]')
      const date = trigger?.dataset.restoreDate
      if (!trigger || !date || !/^\d{4}-\d{2}-\d{2}$/.test(date)) return
      event.preventDefault()
      if (!restoring.current) setMenu({ date, x: event.clientX, y: event.clientY, trigger })
    }
    document.addEventListener('contextmenu', open)
    return () => document.removeEventListener('contextmenu', open)
  }, [mobile])

  useLayoutEffect(() => {
    if (!menu) return
    const node = popup.current!
    const rect = node.getBoundingClientRect()
    node.style.left = `${Math.max(8, Math.min(menu.x, window.innerWidth - rect.width - 8))}px`
    node.style.top = `${Math.max(8, Math.min(menu.y, window.innerHeight - rect.height - 8))}px`
    node.querySelector('button')?.focus({ preventScroll: true })
    function outside(event: Event) {
      const target = event.target as Node
      if (!node.contains(target)) setMenu(null)
    }
    document.addEventListener('pointerdown', outside, true)
    document.addEventListener('focusin', outside)
    return () => {
      document.removeEventListener('pointerdown', outside, true)
      document.removeEventListener('focusin', outside)
    }
  }, [menu])

  useEffect(() => {
    if (!notice || busy) return
    const timer = window.setTimeout(() => setNotice(''), 4000)
    return () => window.clearTimeout(timer)
  }, [notice, busy])

  async function restore(date: string) {
    if (restoring.current) return
    restoring.current = true
    setBusy(true)
    setMenu(null)
    setNotice(tr('삭제한 일정을 찾고 있어요.'))
    const owner = getCurrentUserId()
    try {
      const result = await api<Page>('GET', `/api/calendar/trash/latest?date=${date}`)
      if (!mounted.current || owner !== getCurrentUserId()) return setNotice('')
      if (!result.ok || !result.data) return setNotice(result.message || tr('일정을 불러오지 못했어요.'))
      const item = result.data.items[0]
      if (!item) return setNotice(tr('{0}에 최근 30일 이내 삭제한 일정이 없어요.', date))
      const restored = await restoreSchedule(item.id, item.revision)
      if (!mounted.current || owner !== getCurrentUserId()) return setNotice('')
      if (!restored.ok) return setNotice(restored.message)
      setNotice(tr('{0} 일정을 복원했어요.', date))
      onRestored(date)
    } finally {
      restoring.current = false
      setBusy(false)
    }
  }

  return <>
    {target && createPortal(
      <button type="button" className="tools-restore" disabled={busy} onClick={() => void restore(selectedDate)}>
        <span className="material-symbols-outlined" aria-hidden="true">restore</span>
        <span>{tr('삭제한 일정 복원')}<small>{selectedDate} · {tr('이 날짜에서 가장 최근에 지운 일정 1건을 되살려요. 최근 30일 안에 지운 것만 돼요.')}</small></span>
      </button>, target)}
    {menu && createPortal(<div ref={popup} role="menu" aria-label={tr('{0} 일정', menu.date)} className="event-quick-menu"
      style={{ position: 'fixed', zIndex: 70, maxWidth: 'calc(100vw - 16px)', maxHeight: 'calc(100vh - 16px)' }}
      onKeyDown={event => {
        event.stopPropagation()
        if (event.key === 'Escape') {
          event.preventDefault()
          setMenu(null)
          menu.trigger.focus()
        }
      }}>
      <div className="event-quick-title">{menu.date}</div>
      <button type="button" role="menuitem" className="event-quick-item" disabled={busy}
        onClick={event => { event.stopPropagation(); void restore(menu.date) }}>
        <span className="material-symbols-outlined" aria-hidden="true">restore</span>
        <span>{tr('삭제한 일정 복원')}<small>{tr('이 날짜에서 가장 최근에 지운 일정 1건을 되살려요. 최근 30일 안에 지운 것만 돼요.')}</small></span>
      </button>
    </div>, document.body)}
    {notice && (target
      ? createPortal(<p className="tools-status" role="status">{notice}</p>, target)
      : createPortal(<div className="planner-trash-undo" role="status">{notice}</div>, document.body))}
  </>
}
