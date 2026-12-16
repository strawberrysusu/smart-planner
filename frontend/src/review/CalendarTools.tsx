import { lazy, Suspense, useEffect, useRef, useState } from 'react'
import type { Schedule } from '../types'
import './calendarTools.css'
import { tr } from '../i18n'

const panels = {
  repeat: lazy(() => import('./RepeatPanel').then(m => ({ default: m.RepeatPanel }))),
  reminders: lazy(() => import('./RemindersPanel').then(m => ({ default: m.RemindersPanel }))),
  team: lazy(() => import('./TeamToolsPanel').then(m => ({ default: m.TeamToolsPanel }))),
  trash: lazy(() => import('./TrashPanel').then(m => ({ default: m.TrashPanel }))),
  files: lazy(() => import('./IcsPanel').then(m => ({ default: m.IcsPanel }))),
}
const labels = { repeat: '반복 일정', reminders: '추가 알림', team: '팀 약속·부재중', trash: '휴지통', files: '일정 파일' }
type Tool = keyof typeof panels
export function CalendarTools({ initialId, schedules, onClose, onChanged }: {
  initialId: number | null; schedules: Schedule[]; onClose: () => void; onChanged: () => void
}) {
  const dialog = useRef<HTMLDialogElement>(null)
  const [tool, setTool] = useState<Tool>(initialId ? 'repeat' : 'team')
  const [picked, setPicked] = useState<number | null>(initialId)
  const scheduleId = schedules.some(s => s.id === picked) ? picked : null
  useEffect(() => { const el = dialog.current; el?.showModal(); return () => el?.close() }, [])
  const Panel = panels[tool]
  return <dialog ref={dialog} aria-labelledby="calendar-tools-title" className="calendar-tools" onCancel={onClose}>
    <header><div><p className="tools-kicker">{tr('스마트 플래너')}</p><h2 id="calendar-tools-title">{tr('일정 도구')}</h2></div><button type="button" onClick={onClose} aria-label={tr('일정 도구 닫기')}>{tr('닫기')}</button></header>
    <nav aria-label={tr('일정 도구 선택')}>{(Object.keys(labels) as Tool[]).map(key => <button key={key} type="button" aria-pressed={tool === key} onClick={() => setTool(key)}>{tr(labels[key])}</button>)}</nav>
    {(tool === 'repeat' || tool === 'reminders' || tool === 'team' || tool === 'files') && <label className="tools-target">{tr('대상 일정')}<select value={scheduleId ?? ''} onChange={e => setPicked(e.target.value ? Number(e.target.value) : null)}><option value="">{tr('내 일정 선택')}</option>{schedules.map(s => <option key={s.id} value={s.id}>{s.date} · {s.title}</option>)}</select><small>{tr('내 달력에서 보고 있는 달의 저장된 일정을 선택하세요. 받은 초대는 일정 선택 없이 확인할 수 있어요.')}</small></label>}
    <section key={`${tool}:${scheduleId ?? '-'}`} className="tools-body" aria-label={tr(labels[tool])}><Suspense fallback={<p role="status">{tr('불러오는 중…')}</p>}><Panel scheduleId={scheduleId} onChanged={onChanged}/></Suspense></section>
  </dialog>
}
