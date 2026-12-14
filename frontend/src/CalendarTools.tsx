import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import { api } from './api'
import type { Schedule } from './types'
import './CalendarTools.css'

type Props = {
  selected: string
  busy: boolean
  onJump: (date: string) => void
  context: { date: string; x: number; y: number } | null
  onClose: () => void
}

function SearchResults({ query, busy, onJump }: Pick<Props, 'busy' | 'onJump'> & { query: string }) {
  const [items, setItems] = useState<Schedule[] | null>(null)
  const [error, setError] = useState('')

  useEffect(() => {
    let active = true
    const timer = window.setTimeout(async () => {
      const result = await api<Schedule[]>('GET', `/api/schedules/search?q=${encodeURIComponent(query)}`)
      if (!active) return
      if (result.ok && result.data) setItems(result.data)
      else setError(result.message || '일정을 검색하지 못했어요.')
    }, 250)
    return () => {
      active = false
      window.clearTimeout(timer)
    }
  }, [query])

  if (error) return <p role="alert">{error}</p>
  if (!items) return <p role="status">검색 중…</p>
  if (!items.length) return <p role="status">일치하는 일정이 없어요.</p>
  return (
    <div className="calendar-tools-results">
      {items.map(item => (
        <button type="button" key={item.id} disabled={busy} onClick={() => onJump(item.date)}>
          <small>{item.date} · {item.allDay ? '종일' : item.startTime}</small>
          <span>{item.title}</span>
          {(item.location || item.memo) && <small className="calendar-tools-detail">{[item.location, item.memo].filter(Boolean).join(' · ')}</small>}
        </button>
      ))}
    </div>
  )
}

function Search({ busy, onJump }: Pick<Props, 'busy' | 'onJump'>) {
  const [value, setValue] = useState('')
  const query = value.trim()
  return (
    <>
      <input autoFocus type="search" aria-label="일정 검색" placeholder="제목, 메모, 장소 검색"
        value={value} onChange={event => setValue(event.target.value)} />
      {query && <SearchResults key={query} query={query} busy={busy} onJump={onJump} />}
    </>
  )
}

export default function CalendarTools({ selected, busy, onJump, context, onClose }: Props) {
  const [panel, setPanel] = useState<'search' | 'more' | null>(null)
  const [restoring, setRestoring] = useState(false)
  const [notice, setNotice] = useState('')
  const tools = useRef<HTMLDivElement>(null)
  const popup = useRef<HTMLDivElement>(null)
  const open = context ? 'context' : panel
  const date = context?.date ?? selected
  const locked = busy || restoring

  const close = useCallback(() => {
    setPanel(null)
    if (context) onClose()
  }, [context, onClose])

  function toggle(next: 'search' | 'more') {
    if (context) onClose()
    setPanel(open === next ? null : next)
  }

  useEffect(() => {
    if (!notice) return
    const timer = window.setTimeout(() => setNotice(''), 5000)
    return () => window.clearTimeout(timer)
  }, [notice])

  useLayoutEffect(() => {
    const box = popup.current
    const anchor = tools.current
    if (!box || !anchor) return
    const position = () => {
      const rect = anchor.getBoundingClientRect()
      const x = context?.x ?? rect.right - box.offsetWidth
      const y = context?.y ?? rect.bottom + 6
      box.style.left = `${Math.max(8, Math.min(x, window.innerWidth - box.offsetWidth - 8))}px`
      box.style.top = `${Math.max(8, Math.min(y, window.innerHeight - box.offsetHeight - 8))}px`
    }
    position()
    const observer = new ResizeObserver(position)
    observer.observe(box)
    window.addEventListener('resize', position)
    return () => {
      observer.disconnect()
      window.removeEventListener('resize', position)
    }
  }, [open, context])

  useEffect(() => {
    if (!open) return
    function outside(event: Event) {
      const target = event.target
      if (target instanceof Node && !tools.current?.contains(target) && !popup.current?.contains(target)) close()
    }
    function escape(event: KeyboardEvent) {
      if (event.key !== 'Escape' || event.isComposing) return
      close()
      tools.current?.querySelector<HTMLButtonElement>('[aria-expanded="true"]')?.focus()
    }
    document.addEventListener('pointerdown', outside, true)
    document.addEventListener('focusin', outside)
    document.addEventListener('keydown', escape)
    return () => {
      document.removeEventListener('pointerdown', outside, true)
      document.removeEventListener('focusin', outside)
      document.removeEventListener('keydown', escape)
    }
  }, [open, close])

  async function restore() {
    if (locked) return
    setRestoring(true)
    setNotice('')
    close()
    const result = await api<Schedule>('POST', '/api/schedules/restore', { date })
    setRestoring(false)
    if (!result.ok || !result.data) {
      setNotice(result.message || '일정을 복원하지 못했어요.')
      return
    }
    setNotice(`${result.data.date} · “${result.data.title}” 일정을 복원했어요.`)
    onJump(result.data.date)
  }

  return (
    <div className="calendar-tools" ref={tools}>
      <button type="button" aria-label="일정 검색" title="일정 검색" disabled={locked}
        aria-expanded={open === 'search'} onClick={() => toggle('search')}>
        <svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" stroke="currentColor" strokeWidth="1.8" fill="none" strokeLinecap="round">
          <circle cx="10.5" cy="10.5" r="7" /><path d="m16 16 5 5" />
        </svg>
      </button>
      <button type="button" aria-label="더보기" title="더보기" disabled={locked}
        aria-expanded={open === 'more'} onClick={() => toggle('more')}>
        <svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="currentColor">
          <circle cx="4" cy="12" r="2" /><circle cx="12" cy="12" r="2" /><circle cx="20" cy="12" r="2" />
        </svg>
      </button>
      {open && createPortal(
        <div ref={popup} className={`calendar-tools-popup calendar-tools-${open}`} role="dialog"
          aria-label={open === 'search' ? '일정 검색' : `${date} 일정 관리`}>
          {open === 'search' ? (
            <Search busy={locked} onJump={day => { close(); onJump(day) }} />
          ) : (
            <>
              <p>{date} · 최근 삭제 1건</p>
              <button autoFocus type="button" disabled={locked} onClick={restore}>삭제한 일정 복원</button>
            </>
          )}
        </div>, document.body)}
      {(restoring || notice) && createPortal(
        <div className="calendar-tools-notice" role="status">{restoring ? '일정 복원 중…' : notice}</div>, document.body)}
    </div>
  )
}
