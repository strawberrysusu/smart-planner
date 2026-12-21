import { useContext, useEffect, useLayoutEffect, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import { api, getCurrentUserId } from '../../api'
import { restoreSchedule } from '../../review/trashUndo'
import { defaultFrame, PhotoContext, usePhoto, usePhotoFrame } from '../../calendarPhoto'
import { resizePhoto } from '../../resizePhoto'
import { useSettingsPreferences } from '../../settingsPreferences'
import './EventQuickMenu.css'
import { tr } from '../../i18n'

type Props = { mobile?: boolean; onTools?: () => void; selectedDate: string; onRestored: (date: string) => void }
type Item = { id: number; revision: number; date: string; endDate: string | null }
type Page = { items: Item[]; hasMore: boolean }
type Menu = { toolbar?: boolean; date: string; x: number; y: number; trigger: HTMLElement }

export default function DateRestore({ mobile, onTools, selectedDate, onRestored }: Props) {
  const [menu, setMenu] = useState<Menu | null>(null)
  const [notice, setNotice] = useState('')
  const [busy, setBusy] = useState(false)
  const photos = useContext(PhotoContext)
  const photo = usePhoto()
  const frame = usePhotoFrame()
  const contain = frame.fit === 'contain'
  const [suggest, setSuggest] = useState(false)
  function dismiss() {
    setSuggest(false)
    setNotice('')
    more.current?.focus()
  }
  async function adjust(next: typeof frame) {
    try { await photos?.saveFrame(next) } catch {
      setNotice(tr('배경을 저장하지 못했어요. 저장 공간과 권한을 확인해 주세요.'))
    }
  }
  const { preferences, update } = useSettingsPreferences()
  const changeButton = useRef<HTMLButtonElement>(null)
  const picker = useRef<HTMLInputElement>(null)
  const focusAfterChange = useRef<HTMLButtonElement | null>(null)
  useLayoutEffect(() => {
    if (busy) return
    focusAfterChange.current?.focus()
    focusAfterChange.current = null
  }, [busy, menu, notice])
  async function changePhoto(file: File | null) {
    setBusy(true)
    setNotice('')
    const owner = getCurrentUserId()
    let decoding = !!file
    try {
      let hints = { small: false, suggestFit: false, width: 0, height: 0 }
      const value = file ? await resizePhoto(file, size => { hints = size }) : null
      decoding = false
      if (!more.current || owner !== getCurrentUserId()) return
      if (!photos) throw new Error('Storage unavailable')
      await photos.savePhoto(value)
      if (!more.current || owner !== getCurrentUserId()) return
      setSuggest(hints.suggestFit && !contain)
      if (file) setNotice([
        tr('저장 해상도 {0} × {1}px', hints.width, hints.height),
        hints.small && !contain ? tr('사진이 작아 흐릿할 수 있어요') : '',
        hints.suggestFit && !contain ? tr('채우면 사진의 일부가 잘려요.') : '',
      ].filter(Boolean).join(' · '))
      setMenu(null)
      if (!hints.suggestFit || contain) focusAfterChange.current = more.current
    } catch {
      setNotice(decoding ? tr('사진을 열 수 없어요. JPG나 PNG로 다시 시도해 주세요.') : tr('배경을 저장하지 못했어요. 저장 공간과 권한을 확인해 주세요.'))
      focusAfterChange.current = changeButton.current
    } finally { setBusy(false) }
  }
  const restoring = useRef(false)
  const more = useRef<HTMLButtonElement>(null)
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
    setNotice(tr('삭제한 일정을 찾고 있어요.'))
    const owner = getCurrentUserId()
    try {
      const result = await api<Page>('GET', `/api/calendar/trash/latest?date=${date}`)
      if (!more.current || owner !== getCurrentUserId()) return setNotice('')
      if (!result.ok || !result.data) return setNotice(result.message || tr('일정을 불러오지 못했어요.'))
      const item = result.data.items[0]
      if (!item) return setNotice(tr('{0}에 최근 30일 이내 삭제한 일정이 없어요.', date))
      const restored = await restoreSchedule(item.id, item.revision)
      if (!more.current || owner !== getCurrentUserId()) return setNotice('')
      if (!restored.ok) return setNotice(restored.message)
      setNotice(tr('{0} 일정을 복원했어요.', date))
      onRestored(date)
    } finally {
      restoring.current = false
      setBusy(false)
    }
  }

  return <>
    <button ref={more} type="button" aria-label={tr('날짜 더보기')} aria-haspopup="menu" aria-expanded={!!menu}
      disabled={busy} className="inline-flex size-8 shrink-0 items-center justify-center rounded-full hover:bg-current/10"
      onClick={event => {
        event.stopPropagation()
        const trigger = event.currentTarget
        const rect = trigger.getBoundingClientRect()
        setMenu(menu ? null : { toolbar: true, date: selectedDate, x: rect.left, y: rect.bottom + 4, trigger })
      }}>
      <span className="material-symbols-outlined" aria-hidden="true">more_horiz</span>
    </button>
    {menu && createPortal(<div ref={popup} role="menu" aria-label={tr('{0} 일정', menu.date)} className="event-quick-menu"
      style={{ position: 'fixed', zIndex: 70, maxWidth: 'calc(100vw - 16px)', maxHeight: 'calc(100vh - 16px)' }}
      onKeyDown={event => {
        event.stopPropagation()
        if (event.target instanceof window.HTMLButtonElement && ['ArrowUp', 'ArrowDown', 'Home', 'End'].includes(event.key)) {
          event.preventDefault()
          const items = Array.from(event.currentTarget.querySelectorAll<HTMLElement>('button:not(:disabled), input:not(:disabled)'))
          const step = event.key === 'ArrowUp' ? -1 : 1
          const next = (items.indexOf(event.target) + step + items.length) % items.length
          items[event.key === 'Home' ? 0 : event.key === 'End' ? items.length - 1 : next]?.focus()
        }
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
        <span>{tr('삭제한 일정 복원')}<small>{tr('최근 30일 중 마지막 삭제 1건')}</small></span>
      </button>
      {menu.toolbar && <>
        {onTools && <button type="button" role="menuitem" className="event-quick-item" onClick={() => {
          setMenu(null)
          onTools()
        }}>
          <span className="material-symbols-outlined" aria-hidden="true">tune</span>
          <span>{tr('일정 도구')}<small>{tr('Google 캘린더 가져오기')}</small></span>
        </button>}
        <button ref={changeButton} type="button" role="menuitem" className="event-quick-item" disabled={busy} onClick={() => picker.current?.click()}>
          <span className="material-symbols-outlined" aria-hidden="true">palette</span>
          <span>{tr('배경 이미지 변경')}<small>{tr('이 브라우저에만 저장돼요.')}</small></span>
        </button>
        {photo && <>
          <button type="button" role="menuitem" className="event-quick-item" disabled={busy} onClick={() => changePhoto(null)}>
            <span className="material-symbols-outlined" aria-hidden="true">delete</span>{tr('배경 이미지 해제')}
          </button>
          <div role="group" aria-label={tr('맞춤 방식')} className="px-2 py-1 text-sm">
            <div className="mb-1 font-semibold">{tr('맞춤 방식')}</div>
            <div className="flex rounded-xl bg-current/5 p-1">
              {(['cover', 'contain'] as const).map(fit => (
                <button key={fit} type="button" role="menuitemradio" disabled={busy}
                  aria-checked={contain === (fit === 'contain')} onClick={() => adjust({ ...frame, fit })}
                  className="min-h-9 flex-1 rounded-lg aria-checked:bg-(--quick-accent) aria-checked:text-light-on-primary aria-checked:dark:text-dark-on-primary">
                  {fit === 'cover' ? tr('채우기') : tr('전체 보기')}
                </button>
              ))}
            </div>
            {contain && <p className="mt-1 text-xs text-(--quick-muted)">{tr('확대와 위치는 채우기에서 조절할 수 있어요.')}</p>}
          </div>
          {([
            ['shade', tr('투명도'), 100 - preferences.photoShade],
            ['zoom', tr('사진 확대'), frame.zoom],
            ['x', tr('가로 위치'), frame.x],
            ['y', tr('세로 위치'), frame.y],
          ] as const).map(([key, label, value]) => (
            <label key={key} className="event-quick-item flex-wrap justify-between gap-y-0! has-disabled:opacity-50">
              {label}<span className="tabular-nums">{value}%</span>
              <input type="range" aria-label={label} aria-valuetext={`${value}%`} className="h-7 w-full min-w-0"
                min={key === 'zoom' ? 100 : 0} max={key === 'zoom' ? 250 : 100} value={value} disabled={busy || (contain && key !== 'shade')}
                onChange={e => {
                  const v = e.target.valueAsNumber
                  if (key === 'shade') update('photoShade', 100 - v)
                  else void adjust({ ...frame, [key]: v })
                }} />
            </label>
          ))}
          <button type="button" role="menuitem" disabled={busy || contain} className="event-quick-item disabled:opacity-50" onClick={() => adjust(defaultFrame)}>
            <span className="material-symbols-outlined" aria-hidden="true">restore</span>{tr('원래대로')}
          </button>
        </>}
      </>}
    </div>, document.body)}
    {menu?.toolbar && <input ref={picker} hidden type="file" accept="image/*" onChange={e => {
      const file = e.target.files?.[0]
      e.target.value = ''
      if (file) void changePhoto(file)
    }} />}
    {notice && !suggest && createPortal(<div className="planner-trash-undo" role="status">{notice}</div>, document.body)}
    {suggest && createPortal(<div className="planner-trash-undo"
      onBlur={event => { if (!event.currentTarget.contains(event.relatedTarget)) setSuggest(false) }}
      onKeyDown={event => { if (event.key === 'Escape') dismiss() }}>
      <span role="status">{tr('전체 보기로 볼까요?')}{notice && <small className="block">{notice}</small>}</span>
      <button autoFocus type="button" onClick={() => { dismiss(); void adjust({ ...frame, fit: 'contain' }) }}>{tr('적용')}</button>
      <button type="button" onClick={dismiss}>{tr('닫기')}</button>
    </div>, document.body)}
  </>
}
