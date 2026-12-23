import { lazy, Suspense, useLayoutEffect, useRef } from 'react'
import { createPortal } from 'react-dom'
import type { KeyboardEvent, RefObject } from 'react'
import { tr } from '../i18n'
import { useEscapeOutside } from './useEscapeOutside'
import './calendarTools.css'

const GoogleImport = lazy(() => import('./GoogleImport').then(m => ({ default: m.GoogleImport })))

export function GoogleCalendarDialog({ onClose, onChanged, anchorRef }: {
  onClose: () => void
  onChanged: () => void
  anchorRef?: RefObject<HTMLElement | null>
}) {
  const panel = useRef<HTMLDivElement>(null)
  const closeButton = useRef<HTMLButtonElement>(null)
  useEscapeOutside(onClose)

  useLayoutEffect(() => {
    const returnFocus = () => anchorRef?.current?.focus({ preventScroll: true })
    const anchor = anchorRef?.current
    const planner = anchor?.closest<HTMLElement>('.planner-viewport')
    const wasInert = planner?.inert ?? false
    if (planner) planner.inert = true
    panel.current?.focus({ preventScroll: true })
    return () => {
      if (planner) planner.inert = wasInert
      returnFocus()
    }
  }, [anchorRef])

  function handleKey(event: KeyboardEvent<HTMLDivElement>) {
    if (event.nativeEvent.isComposing) return
    if (event.key === 'Escape') {
      event.stopPropagation()
      onClose()
    }
    if (event.key !== 'Tab' || !event.shiftKey) return
    if (event.target !== closeButton.current && event.target !== event.currentTarget) return
    const controls = event.currentTarget.querySelectorAll<HTMLElement>(
      'button:enabled, input:enabled:not([type="hidden"]), select:enabled, textarea:enabled, a[href]'
    )
    event.preventDefault()
    controls[controls.length - 1]?.focus()
  }

  return createPortal(
    <div className="calendar-tools-backdrop animate-backdrop-enter" onClick={event => {
      if (event.target === event.currentTarget) onClose()
    }}>
      <div ref={panel} onKeyDown={handleKey} role="dialog" aria-modal="true" aria-labelledby="google-calendar-title" tabIndex={-1} className="calendar-tools animate-modal-enter">
        <header>
          <div className="tools-heading">
            <span className="tools-mark material-symbols-outlined" aria-hidden="true">calendar_month</span>
            <div className="tools-heading-text">
              <h2 id="google-calendar-title">{tr('Google 캘린더 연결')}</h2>
            </div>
          </div>
          <button ref={closeButton} type="button" className="tools-close" onClick={onClose} aria-label={tr('닫기')}>
            <span className="material-symbols-outlined" aria-hidden="true">close</span>
          </button>
        </header>
        <div className="tools-content">
          <section className="tools-body" aria-label={tr('Google 캘린더 가져오기')}>
            <Suspense fallback={<p role="status" className="tools-status">{tr('불러오는 중…')}</p>}>
              <GoogleImport onChanged={onChanged} />
            </Suspense>
          </section>
        </div>
        {/* 날짜 입력의 연·월·일 사이에서도 Tab을 사용하므로 마지막 필드를 지난 뒤에만 순환한다. */}
        <span tabIndex={0} className="sr-only" onFocus={() => closeButton.current?.focus()} />
      </div>
    </div>,
    document.body
  )
}
