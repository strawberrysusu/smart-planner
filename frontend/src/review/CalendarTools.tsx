// 이 파일 한눈에 보기: CalendarTools.tsx
// [무엇이 보이나요]
// 현재 달력(PlannerApp)의 "일정 도구" 창이에요. 위에는 다섯 도구와 대상 일정 선택 칸이 있고
// 아래에는 고른 도구 한 가지만 보여요. 예전 CalendarPage 와 별도로 현재 화면에서 직접 열어요.
//
// [버튼에서 서버까지]
// 예를 들어 내 달력에서 저장한 일정을 선택해 창을 열면 "반복 일정"으로 시작해요.
// 여기서는 도구를 고르고, 실제 서버 요청은 아래 RepeatPanel 같은 각 화면 조각이 맡아요.
// 저장이 끝나면 onChanged 로 바깥 달력에 새로 읽으라고 알려요.
//
// [낱말 풀이]
// React 는 값을 바탕으로 화면을 만드는 도구예요. 컴포넌트는 이 창처럼 다시 쓸 수 있는 화면 조각이고
// props 는 바깥에서 건네준 값과 동작, state 는 창 안에서 고르고 기억한 값이에요.

import { lazy, Suspense, useEffect, useLayoutEffect, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import type { RefObject } from 'react'
import type { Schedule } from '../types'
import './calendarTools.css'
import { tr } from '../i18n'

// lazy 는 해당 탭을 처음 그릴 때 코드를 불러와요. 예를 들어 휴지통을 열기 전에는 TrashPanel 을 미리 받을 필요가 없어요.
// .then 안에서 받은 모듈의 화면 조각을 React 가 찾는 default 라는 이름에 맞춰 줘요.
const panels = {
  repeat: lazy(() => import('./RepeatPanel').then(m => ({ default: m.RepeatPanel }))),
  google: lazy(() => import('./GoogleImport').then(m => ({ default: m.GoogleImport }))),
  reminders: lazy(() => import('./RemindersPanel').then(m => ({ default: m.RemindersPanel }))),
  team: lazy(() => import('./TeamToolsPanel').then(m => ({ default: m.TeamToolsPanel }))),
  trash: lazy(() => import('./TrashPanel').then(m => ({ default: m.TrashPanel }))),
  files: lazy(() => import('./IcsPanel').then(m => ({ default: m.IcsPanel }))),
}
const labels = { repeat: '반복 일정', google: 'Google 캘린더', reminders: '추가 알림', team: '팀 약속·부재중', trash: '휴지통', files: '일정 파일' }
const icons = { repeat: 'repeat', google: 'calendar_month', reminders: 'notifications', team: 'group', trash: 'delete', files: 'swap_vert' }
const GAP = 8
const TRIGGER_OFFSET = 6
// 모바일에서 트리거가 없는 경로(검사관의 반복 관리)로 열면 상단 바 아래에 펼친다.
const FLOATING_TOP = 64
type Tool = keyof typeof panels
export function CalendarTools({ initialId, schedules, onClose, onChanged, anchorRef }: {
  initialId: number | null; schedules: Schedule[]; onClose: () => void; onChanged: () => void
  anchorRef?: RefObject<HTMLElement | null>
}) {
  const panel = useRef<HTMLDivElement>(null)
  const closeRef = useRef(onClose)
  useEffect(() => { closeRef.current = onClose })
  // 일정 번호가 있으면 반복 탭, 없으면 팀 약속 탭으로 열어요. 탭과 선택한 일정은 별도로 기억해요.
  const [tool, setTool] = useState<Tool>(initialId ? 'repeat' : 'team')
  const [picked, setPicked] = useState<number | null>(initialId)
  // 새 목록에 선택한 일정이 남아 있는지 some 으로 확인해요. 삭제 등으로 사라졌다면 null(선택 없음)로 넘겨요.
  const scheduleId = schedules.some(s => s.id === picked) ? picked : null

  useLayoutEffect(() => {
    const place = () => {
      const el = panel.current
      if (!el) return
      const vw = window.innerWidth
      const vh = window.innerHeight
      const rect = anchorRef?.current?.getBoundingClientRect()
      const anchored = rect && rect.width > 0 && rect.height > 0 && rect.bottom > 0 && rect.top < vh
      const width = Math.min(704, vw - GAP * 2)
      const top = anchored ? rect.bottom + TRIGGER_OFFSET : FLOATING_TOP
      el.style.top = `${top}px`
      el.style.width = `${width}px`
      el.style.maxHeight = `${Math.max(220, vh - top - GAP)}px`
      if (anchored) {
        el.style.left = 'auto'
        el.style.right = `${Math.max(GAP, vw - rect.right)}px`
      } else {
        el.style.left = `${(vw - width) / 2}px`
        el.style.right = 'auto'
      }
    }
    place()
    panel.current?.focus({ preventScroll: true })
    window.addEventListener('resize', place)
    return () => window.removeEventListener('resize', place)
  }, [anchorRef])

  useEffect(() => {
    const onPointerDown = (event: PointerEvent) => {
      const target = event.target as Node | null
      if (!target || panel.current?.contains(target) || anchorRef?.current?.contains(target)) return
      closeRef.current()
    }
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key !== 'Escape' || event.isComposing) return
      event.stopPropagation()
      closeRef.current()
    }
    document.addEventListener('pointerdown', onPointerDown, true)
    window.addEventListener('keydown', onKeyDown, true)
    return () => {
      document.removeEventListener('pointerdown', onPointerDown, true)
      window.removeEventListener('keydown', onKeyDown, true)
    }
  }, [anchorRef])

  const Panel = panels[tool]
  const needsTarget = tool === 'repeat' || tool === 'reminders' || tool === 'team' || tool === 'files'
  return createPortal(
    <div ref={panel} role="dialog" aria-modal="false" aria-labelledby="calendar-tools-title" tabIndex={-1} className="calendar-tools">
      <header>
        <div className="tools-heading">
          <span className="tools-mark material-symbols-outlined" aria-hidden="true">tune</span>
          <div className="tools-heading-text">
            <h2 id="calendar-tools-title">{tr('일정 도구')}</h2>
            <p className="tools-subtitle">{tr('반복, 알림, 팀 약속, 휴지통과 일정 파일을 한곳에서 관리해요.')}</p>
          </div>
        </div>
        <button type="button" className="tools-close" onClick={onClose} aria-label={tr('일정 도구 닫기')}>
          <span className="material-symbols-outlined" aria-hidden="true">close</span>
        </button>
      </header>
      <nav aria-label={tr('일정 도구 선택')}>{(Object.keys(labels) as Tool[]).map(key => <button key={key} type="button" aria-pressed={tool === key} onClick={() => setTool(key)}>
        <span className="material-symbols-outlined" aria-hidden="true">{icons[key]}</span><span>{tr(labels[key])}</span>
      </button>)}</nav>
      <div className="tools-content">
        {needsTarget && <label className="tools-target">
          <span className="tools-target-label">{tr('대상 일정')}</span>
          <select value={scheduleId ?? ''} onChange={e => setPicked(e.target.value ? Number(e.target.value) : null)}>
            <option value="">{tr('내 일정 선택')}</option>{schedules.map(s => <option key={s.id} value={s.id}>{s.date} · {s.title}</option>)}
          </select>
          <small>{tr('내 달력에서 보고 있는 달의 저장된 일정을 선택하세요. 받은 초대는 일정 선택 없이 확인할 수 있어요.')}</small>
        </label>}
        <section key={`${tool}:${scheduleId ?? '-'}`} className="tools-body" aria-label={tr(labels[tool])}>
          <Suspense fallback={<p role="status" className="tools-status">{tr('불러오는 중…')}</p>}><Panel scheduleId={scheduleId} onChanged={onChanged}/></Suspense>
        </section>
      </div>
    </div>,
    document.body
  )
}
