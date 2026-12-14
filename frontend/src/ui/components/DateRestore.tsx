import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import { api, getCurrentUserId } from '../../api'
import { restoreSchedule } from '../../review/trashUndo'
import './EventQuickMenu.css'

type Props = { selectedDate: string; onRestored: (date: string) => void }
type Item = { id: number; revision: number; date: string; endDate: string | null }
type Page = { items: Item[]; hasMore: boolean }
type Menu = { date: string; x: number; y: number; trigger: HTMLElement }

export default function DateRestore({ selectedDate, onRestored }: Props) {
  const [menu, setMenu] = useState<Menu | null>(null)
  const [notice, setNotice] = useState('')
  const [busy, setBusy] = useState(false)
  const restoring = useRef(false)
  const more = useRef<HTMLButtonElement>(null)
  const popup = useRef<HTMLDivElement>(null)

  useEffect(() => {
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
  }, [])

  useLayoutEffect(() => {
    if (!menu) return
    const node = popup.current!
    const rect = node.getBoundingClientRect()
    node.style.left = `${Math.max(8, Math.min(menu.x, window.innerWidth - rect.width - 8))}px`
    node.style.top = `${Math.max(8, Math.min(menu.y, window.innerHeight - rect.height - 8))}px`
    node.querySelector('button')?.focus({ preventScroll: true })
    function outside(event: Event) {
      const target = event.target as Node
      if (!node.contains(target) && !more.current?.contains(target)) setMenu(null)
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
    setNotice('삭제한 일정을 찾고 있어요.')
    const owner = getCurrentUserId()
    try {
      // 서버가 복원 기한 안의 일정만 삭제 시각 내림차순으로 보내요.
      for (let page = 0; ; page++) {
        const result = await api<Page>('GET', `/api/calendar/trash?page=${page}`)
        if (!more.current || owner !== getCurrentUserId()) return setNotice('')
        if (!result.ok || !result.data) return setNotice(result.message || '일정을 불러오지 못했어요.')
        const item = result.data.items.find(row => row.date <= date && date <= (row.endDate ?? row.date))
        if (item) {
          const restored = await restoreSchedule(item.id, item.revision)
          if (!more.current || owner !== getCurrentUserId()) return setNotice('')
          if (!restored.ok) return setNotice(restored.message)
          setNotice(`${date} 일정을 복원했어요.`)
          onRestored(date)
          return
        }
        if (!result.data.hasMore) return setNotice(`${date}에 최근 30일 이내 삭제한 일정이 없어요.`)
      }
    } finally {
      restoring.current = false
      setBusy(false)
    }
  }

  return <>
    <button ref={more} type="button" aria-label="날짜 더보기" aria-haspopup="menu" aria-expanded={!!menu}
      disabled={busy} className="inline-flex size-8 shrink-0 items-center justify-center rounded-full hover:bg-current/10"
      onClick={event => {
        event.stopPropagation()
        const trigger = event.currentTarget
        const rect = trigger.getBoundingClientRect()
        setMenu(menu ? null : { date: selectedDate, x: rect.left, y: rect.bottom + 4, trigger })
      }}>
      <span className="material-symbols-outlined" aria-hidden="true">more_horiz</span>
    </button>
    {menu && createPortal(<div ref={popup} role="menu" aria-label={`${menu.date} 일정`} className="event-quick-menu"
      style={{ position: 'fixed', zIndex: 70, maxWidth: 'calc(100vw - 16px)', maxHeight: 'calc(100vh - 16px)' }}
      onKeyDown={event => {
        event.stopPropagation()
        if (event.key === 'Escape' || event.key === 'Tab') {
          event.preventDefault()
          setMenu(null)
          menu.trigger.focus()
        }
      }}>
      <div className="event-quick-title">{menu.date}</div>
      <button type="button" role="menuitem" className="event-quick-item"
        onClick={event => { event.stopPropagation(); void restore(menu.date) }}>
        <span className="material-symbols-outlined" aria-hidden="true">restore</span>
        <span>삭제한 일정 복원<small>최근 30일 중 마지막 삭제 1건</small></span>
      </button>
    </div>, document.body)}
    {notice && createPortal(<div className="planner-trash-undo" role="status">{notice}</div>, document.body)}
  </>
}
