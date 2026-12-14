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

// import 는 필요한 도구를 다른 파일에서 받아 와요. import type 은 일정의 칸과 자료 종류만 확인할 때 써요.
import { lazy, Suspense, useEffect, useRef, useState } from 'react'
import type { Schedule } from '../types'
import './calendarTools.css'
import { tr } from '../i18n'

// lazy 는 해당 탭을 처음 그릴 때 코드를 불러와요. 예를 들어 휴지통을 열기 전에는 TrashPanel 을 미리 받을 필요가 없어요.
// .then 안에서 받은 모듈의 화면 조각을 React 가 찾는 default 라는 이름에 맞춰 줘요.
const panels = {
  repeat: lazy(() => import('./RepeatPanel').then(m => ({ default: m.RepeatPanel }))),
  reminders: lazy(() => import('./RemindersPanel').then(m => ({ default: m.RemindersPanel }))),
  team: lazy(() => import('./TeamToolsPanel').then(m => ({ default: m.TeamToolsPanel }))),
  trash: lazy(() => import('./TrashPanel').then(m => ({ default: m.TrashPanel }))),
  files: lazy(() => import('./IcsPanel').then(m => ({ default: m.IcsPanel }))),
}
// 내부에서 쓰는 짧은 이름을 실제 버튼의 한글 문구와 짝지어요.
const labels = { repeat: '반복 일정', reminders: '추가 알림', team: '팀 약속·부재중', trash: '휴지통', files: '일정 파일' }
// keyof typeof panels 는 위 표의 키 다섯 개만 허용해요. 잘못 적으면 TypeScript 가 알려 줘요.
type Tool = keyof typeof panels
// initialId 는 처음 고른 일정 번호, schedules 는 내 일정 목록이에요. () => void 는 값을 받지 않고 일을 하는 함수예요.
export function CalendarTools({ initialId, schedules, onClose, onChanged }: {
  initialId: number | null; schedules: Schedule[]; onClose: () => void; onChanged: () => void
}) {
  // useRef 는 실제 대화상자 요소를 기억해요. useState 는 현재 값과 그것을 바꿀 함수를 한 쌍으로 줘요.
  const dialog = useRef<HTMLDialogElement>(null)
  // 일정 번호가 있으면 반복 탭, 없으면 팀 약속 탭으로 열어요. 탭과 선택한 일정은 별도로 기억해요.
  const [tool, setTool] = useState<Tool>(initialId ? 'repeat' : 'team')
  const [picked, setPicked] = useState<number | null>(initialId)
  // 새 목록에 선택한 일정이 남아 있는지 some 으로 확인해요. 삭제 등으로 사라졌다면 null(선택 없음)로 넘겨요.
  const scheduleId = schedules.some(s => s.id === picked) ? picked : null
  // useEffect 로 화면에 붙은 뒤 창을 열고, 사라질 때 반환한 함수가 닫아요. ?. 는 요소가 있을 때만 실행해요.
  useEffect(() => { const el = dialog.current; el?.showModal(); return () => el?.close() }, [])
  // 선택한 도구의 이름으로 실제 컴포넌트를 찾고 아래 <Panel> 자리에 그려요.
  const Panel = panels[tool]
  // 아래는 HTML 모양으로 화면을 적는 JSX 예요. map 으로 버튼을 만들고 누르면 setTool 이 탭을 바꿔요.
  // 휴지통은 대상 일정 없이 열어요. 다른 탭은 선택값이 글자로 들어오므로 Number 로 숫자 번호로 바꿔요.
  // 도구나 일정 번호가 달라지면 section 의 key 도 달라져 이전 입력이 새 대상에 남지 않아요.
  // Suspense 는 화면 조각을 받는 동안 "불러오는 중…"을 대신 보여 줘요.
  return <dialog ref={dialog} aria-labelledby="calendar-tools-title" className="calendar-tools" onCancel={onClose}>
    <header><div><p className="tools-kicker">{tr('스마트 플래너')}</p><h2 id="calendar-tools-title">{tr('일정 도구')}</h2></div><button type="button" onClick={onClose} aria-label={tr('일정 도구 닫기')}>{tr('닫기')}</button></header>
    <nav aria-label={tr('일정 도구 선택')}>{(Object.keys(labels) as Tool[]).map(key => <button key={key} type="button" aria-pressed={tool === key} onClick={() => setTool(key)}>{tr(labels[key])}</button>)}</nav>
    {(tool === 'repeat' || tool === 'reminders' || tool === 'team' || tool === 'files') && <label className="tools-target">{tr('대상 일정')}<select value={scheduleId ?? ''} onChange={e => setPicked(e.target.value ? Number(e.target.value) : null)}><option value="">{tr('내 일정 선택')}</option>{schedules.map(s => <option key={s.id} value={s.id}>{s.date} · {s.title}</option>)}</select><small>{tr('내 달력에서 보고 있는 달의 저장된 일정을 선택하세요. 받은 초대는 일정 선택 없이 확인할 수 있어요.')}</small></label>}
    <section key={`${tool}:${scheduleId ?? '-'}`} className="tools-body" aria-label={tr(labels[tool])}><Suspense fallback={<p role="status">{tr('불러오는 중…')}</p>}><Panel scheduleId={scheduleId} onChanged={onChanged}/></Suspense></section>
  </dialog>
}
