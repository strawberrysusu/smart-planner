import { lazy, Suspense, useLayoutEffect, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import type { ComponentType, KeyboardEvent, RefObject } from 'react'
import type { Schedule, TeamBrief } from '../types'
import './calendarTools.css'
import { tr } from '../i18n'
import { useEscapeOutside } from './useEscapeOutside'

const panels = {
  repeat: lazy(() => import('./RepeatPanel').then(m => ({ default: m.RepeatPanel }))),
  reminders: lazy(() => import('./RemindersPanel').then(m => ({ default: m.RemindersPanel }))),
  team: lazy(() => import('./TeamToolsPanel').then(m => ({ default: m.TeamToolsPanel }))),
  trash: lazy(() => import('./TrashPanel').then(m => ({ default: m.TrashPanel }))),
  files: lazy(() => import('./IcsPanel').then(m => ({ default: m.IcsPanel }))),
}
const labels = { repeat: '반복 일정', reminders: '추가 알림', team: '팀 약속·부재중', trash: '휴지통', files: '일정 파일' }
const icons = { repeat: 'repeat', reminders: 'notifications', team: 'group', trash: 'delete', files: 'swap_vert' }
type Tool = keyof typeof panels
type PanelProps = { scheduleId: number | null; onChanged: () => void; onNotice?: (text: string) => void; noEvents?: boolean; teams?: TeamBrief[]; teamId?: number }
export function CalendarTools({ initialId, schedules, onClose, onChanged, restoreTarget, anchorRef, teams, teamId }: {
  teams?: TeamBrief[]; teamId?: number
  initialId: number | null; schedules: Schedule[]; onClose: () => void; onChanged: () => void
  restoreTarget?: (node: HTMLDivElement | null) => void
  anchorRef?: RefObject<HTMLElement | null>
}) {
  const panel = useRef<HTMLDivElement>(null)
  const closeButton = useRef<HTMLButtonElement>(null)
  const [tool, setTool] = useState<Tool>(initialId ? 'repeat' : 'team')
  const [picked, setPicked] = useState<number | null>(initialId)
  const scheduleId = schedules.some(s => s.id === picked) ? picked : null
  // 대상 일정을 지우면 패널이 새로 만들어지므로 결과 안내는 여기에서 보여 준다.
  const [notice, setNotice] = useState('')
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

  // 팀 달력에서는 목록이 늘 비어 있으므로 내 달력(restoreTarget이 있을 때)만 판단한다.
  const noEvents = Boolean(restoreTarget) && schedules.length === 0
  const Panel: ComponentType<PanelProps> = panels[tool]
  const needsTarget = tool === 'repeat' || tool === 'reminders' || tool === 'team' || tool === 'files'
  return createPortal(
    <div className="calendar-tools-backdrop animate-backdrop-enter" onClick={event => {
      if (event.target === event.currentTarget) onClose()
    }}>
      <div ref={panel} onKeyDown={handleKey} role="dialog" aria-modal="true" aria-labelledby="calendar-tools-title" tabIndex={-1} className="calendar-tools animate-modal-enter">
        <header>
          <div className="tools-heading">
            <span className="tools-mark material-symbols-outlined" aria-hidden="true">tune</span>
            <div className="tools-heading-text">
              <h2 id="calendar-tools-title">{tr('일정 도구')}</h2>
              <p className="tools-subtitle">{tr('반복, 알림, 팀 약속, 휴지통과 일정 파일을 한곳에서 관리해요.')}</p>
            </div>
          </div>
          <button ref={closeButton} type="button" className="tools-close" onClick={onClose} aria-label={tr('일정 도구 닫기')}>
            <span className="material-symbols-outlined" aria-hidden="true">close</span>
          </button>
        </header>
        <nav aria-label={tr('일정 도구 선택')}>{(Object.keys(labels) as Tool[]).map(key => <button key={key} type="button" aria-pressed={tool === key} onClick={() => { setTool(key); setNotice('') }}>
          <span className="material-symbols-outlined" aria-hidden="true">{icons[key]}</span><span>{tr(labels[key])}</span>
        </button>)}</nav>
        <div key={tool} className="tools-content">
          {needsTarget && <label className="tools-target">
            <span className="tools-target-label">{tr('대상 일정')}</span>
            <select value={scheduleId ?? ''} onChange={e => { setPicked(e.target.value ? Number(e.target.value) : null); setNotice('') }}>
              <option value="">{tr('내 일정 선택')}</option>{schedules.map(s => <option key={s.id} value={s.id}>{s.date} · {s.title}</option>)}
            </select>
            <small>{tr('내 달력에서 보고 있는 달의 저장된 일정을 선택하세요. 받은 초대는 일정 선택 없이 확인할 수 있어요.')}</small>
          </label>}
          {notice && <p role="status" className="tools-status">{notice}</p>}
          <section key={scheduleId} className="tools-body" aria-label={tr(labels[tool])}>
            {tool === 'trash' && restoreTarget && <div ref={restoreTarget} />}
            <Suspense fallback={<p role="status" className="tools-status">{tr('불러오는 중…')}</p>}><Panel scheduleId={scheduleId} onChanged={onChanged} onNotice={setNotice} noEvents={noEvents} {...(tool === 'team' && { teams, teamId })}/></Suspense>
          </section>
        </div>
        {/* 날짜 입력의 연·월·일 사이에서도 Tab을 사용하므로 마지막 필드를 지난 뒤에만 순환한다. */}
        <span tabIndex={0} className="sr-only" onFocus={() => closeButton.current?.focus()} />
      </div>
    </div>,
    document.body
  )
}
