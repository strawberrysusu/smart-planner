import { TimeSelect } from '../ui/components/TimeSelect'
import { useEffect, useRef, useState } from 'react'
import { api } from '../api'
import { pendingRequest, type PendingRequest } from '../requestIds'
import { tr, weekdayLabel } from '../i18n'
import { addDays } from '../dates'
import { previewRepeat, repeatSpan, type Frequency, type RepeatDraft } from '../ui/utils/repeatDraft'

type Props = { scheduleId: number | null; onChanged: () => void; onNotice?: (text: string) => void; noEvents?: boolean }
type Scope = 'THIS' | 'FOLLOWING' | 'ALL'
type View = { schedule: { title: string; date: string; startTime: string; allDay?: boolean }; version: string; frequency: Frequency | null;
  until: string | null; weekdays: string; count: number; following: number; originalDate: string;
  interval?: number; monthDay?: number | null; dates?: string[] }
const freqNames: Record<Frequency, string> = { DAILY: '매일', WEEKLY: '매주', MONTHLY: '매월', YEARLY: '매년', CUSTOM: '직접 날짜 선택' }
const scopeNames = { THIS: '이번만', FOLLOWING: '이번부터', ALL: '전체' }
const weekdays = [1, 2, 3, 4, 5, 6, 7]

export function RepeatPanel({ scheduleId, onChanged, onNotice, noEvents }: Props) {
  return <section aria-label={tr('반복 일정 도구')} className="tools-panel">
    {scheduleId === null ? <p className="tools-empty">{noEvents ? tr('지금 보고 있는 달에 내 일정이 없어요. 먼저 새 일정을 추가해 주세요.') : tr('반복할 내 일정이나 변경할 회차를 먼저 선택하세요.')}</p> :
      <Editor key={scheduleId} id={scheduleId} onChanged={onChanged} onNotice={onNotice} />}
  </section>
}

function Editor({id, onChanged, onNotice}: {id: number; onChanged: () => void; onNotice?: (text: string) => void}) {
  const url = `/api/calendar/repeat/${id}`
  const [view,setView] = useState<View | null>(null)
  const [reload,setReload] = useState(0)
  const [freq,setFreq] = useState<Frequency>('DAILY')
  const [until,setUntil] = useState('')
  const [days,setDays] = useState<number[]>([])
  const [interval,setInterval] = useState('1')
  const [monthDay,setMonthDay] = useState<number | null>(null)
  const [endMode,setEndMode] = useState<'UNTIL' | 'COUNT'>('UNTIL')
  const [repeatCount,setRepeatCount] = useState('3')
  const [customDates,setCustomDates] = useState<string[]>([])
  const [dateInput,setDateInput] = useState('')
  const [scope,setScope] = useState<Scope>('THIS')
  const [title,setTitle] = useState(''), [date,setDate] = useState(''), [time,setTime] = useState('')
  const [confirm,setConfirm] = useState(false), [busy,setBusy] = useState(false), [deleted,setDeleted] = useState(false)
  const [message,setMessage] = useState(''), [err,setErr] = useState('')
  const pending = useRef<PendingRequest<Record<string,unknown>> | null>(null)
  const sending = useRef(false)
  useEffect(() => {
    let current = true
    api<View>('GET',url,undefined,{background:true}).then(result => {
      if (!current) return
      setView(result.ok ? result.data : null); setErr(result.ok ? '' : result.message)
    })
    return () => { current = false }
  },[url,reload])

  function refresh() { setConfirm(false); setView(null); setErr(''); setReload(x=>x+1) }
  const startDate = view?.schedule.date ?? ''
  const span = repeatSpan(startDate, freq)
  const startDayOfMonth = Number(startDate.slice(-2)) || 1
  const effectiveMonthDay = monthDay ?? startDayOfMonth
  const intervalNumber = Number(interval)
  const draft: RepeatDraft | undefined = view && !view.frequency ? (freq === 'CUSTOM'
    ? { frequency: 'CUSTOM', dates: [...customDates].sort() }
    : { frequency: freq, weekdays: freq === 'WEEKLY' ? days : [],
        ...(intervalNumber !== 1 ? { interval: intervalNumber } : {}),
        ...(freq === 'MONTHLY' ? { monthDay: effectiveMonthDay } : {}),
        ...(endMode === 'COUNT' ? { count: Number(repeatCount) } : { until }) }) : undefined
  const preview = draft ? previewRepeat(startDate, startDate, draft) : null
  function createBody() {
    if (!view) return {}
    return {
      version: view.version, frequency: freq,
      weekdays: freq === 'WEEKLY' ? days : [],
      ...(freq === 'CUSTOM' ? { dates: [...customDates].sort() } : {
        ...(endMode === 'COUNT' ? { count: Number(repeatCount) } : { until }),
        ...(intervalNumber !== 1 ? { interval: intervalNumber } : {}),
        ...(freq === 'MONTHLY' && effectiveMonthDay !== startDayOfMonth ? { monthDay: effectiveMonthDay } : {}),
      }),
    }
  }
  async function send(kind: 'CREATE'|'UPDATE'|'DELETE') {
    if (!view || sending.current) return
    sending.current = true; setBusy(true); setErr(''); setMessage('')
    const body: Record<string,unknown> = kind === 'CREATE' ? createBody() :
      {version:view.version,scope,action:kind,...(kind==='UPDATE' ? {title:title||null,date:date||null,startTime:time||null} : {})}
    pending.current = pendingRequest(pending.current,body)
    try {
      const result = await api<{affected:number}>(kind==='CREATE'?'POST':'PUT',url,{...body,requestId:pending.current.requestId})
      if (!result.ok || !result.data) { setErr(result.message || tr('요청을 완료하지 못했습니다.')); return }
      pending.current = null; setConfirm(false); setTitle(''); setDate(''); setTime(''); setScope('THIS')
      if (kind==='DELETE' && onNotice) onNotice(tr('{0}회 삭제했습니다.', result.data.affected))
      else setMessage(kind==='DELETE' ? tr('{0}회 삭제했습니다.', result.data.affected) : kind==='CREATE' ? tr('{0}회 반복 적용했습니다.', result.data.affected) : tr('{0}회 변경했습니다.', result.data.affected))
      if (kind==='DELETE') { setDeleted(true); setView(null) } else refresh()
      onChanged()
    } finally { sending.current=false; setBusy(false) }
  }

  const count = !view ? 0 : scope==='THIS' ? 1 : scope==='ALL' ? view.count : view.following
  return <div className="tools-panel">
    {err && <p role="alert">{err}</p>}
    {message && <p role="status" className="tools-status">{message}</p>}
    {!deleted && !view && !err && <p role="status" className="tools-status">{tr('일정 확인 중…')}</p>}
    {view && <>
      <div className="tools-summary"><strong>{view.schedule.title}</strong><span>{view.schedule.date} {view.schedule.allDay ? tr('종일') : view.schedule.startTime}</span></div>
      {!view.frequency ? <fieldset disabled={busy} className="tools-group">
        <legend>{tr('새 반복 설정')}</legend>
        <div className="tools-row">
          <label>{tr('주기 ')}<select value={freq} onChange={e=>{ setFreq(e.target.value as Frequency); setErr('') }}>
            {Object.entries(freqNames).map(([v,n])=><option key={v} value={v}>{tr(n)}</option>)}</select></label>
          {freq !== 'CUSTOM' && <label>{tr('반복 간격 ')}<input type="number" min={1} max={100} value={interval}
            onChange={e=>setInterval(e.target.value)} /></label>}
          {freq !== 'CUSTOM' && <label>{tr('반복 종료 ')}<select value={endMode} onChange={e=>setEndMode(e.target.value as 'UNTIL' | 'COUNT')}>
            <option value="UNTIL">{tr('종료일 지정')}</option>
            <option value="COUNT">{tr('횟수 지정')}</option>
          </select></label>}
          {freq !== 'CUSTOM' && endMode === 'UNTIL' && <label>{tr('반복 종료일 ')}<input type="date" value={until}
            min={startDate ? addDays(startDate, 1) : undefined} max={startDate ? addDays(startDate, span) : undefined}
            onChange={e=>setUntil(e.target.value)}/></label>}
          {freq !== 'CUSTOM' && endMode === 'COUNT' && <label>{tr('반복 횟수 (원본 포함) ')}<input type="number" min={2} max={100}
            value={repeatCount} onChange={e=>setRepeatCount(e.target.value)} /></label>}
          {freq === 'MONTHLY' && <label>{tr('매월 날짜 ')}<select value={effectiveMonthDay} onChange={e=>setMonthDay(Number(e.target.value))}>
            {Array.from({ length: 31 }, (_, index) => index + 1).map(day => <option key={day} value={day}>{tr('{0}일', day)}</option>)}
          </select></label>}
        </div>
        {freq==='WEEKLY' && <fieldset className="tools-group"><legend>{tr('반복할 요일')}</legend><div className="tools-chips">{weekdays.map(day=><label key={day} className="tools-chip"><input type="checkbox" checked={days.includes(day)}
          onChange={e=>setDays(e.target.checked ? [...days,day].sort((a,b)=>a-b) : days.filter(n=>n!==day))}/> {weekdayLabel(day % 7)}</label>)}</div></fieldset>}
        {freq === 'CUSTOM' && <fieldset className="tools-group"><legend>{tr('직접 날짜 선택')}</legend>
          <p className="tools-hint">{tr('시작일({0})은 항상 포함됩니다. 반복할 날짜를 하나씩 추가하세요.', startDate)}</p>
          <div className="tools-row">
            <label>{tr('추가할 날짜 ')}<input type="date" value={dateInput}
              min={startDate ? addDays(startDate, 1) : undefined} max={startDate ? addDays(startDate, 365) : undefined}
              onChange={e=>setDateInput(e.target.value)} /></label>
            <div className="tools-actions"><button type="button" className="tools-secondary" disabled={!dateInput || customDates.includes(dateInput)}
              onClick={()=>{ setCustomDates(prev=>[...new Set([...prev, dateInput])].sort()); setDateInput('') }}>{tr('날짜 추가')}</button></div>
          </div>
          {customDates.length > 0 && <div className="tools-chips">{customDates.map(day =>
            <button key={day} type="button" className="tools-chip" aria-label={tr('날짜 제거: {0}', day)}
              onClick={()=>setCustomDates(prev=>prev.filter(value=>value!==day))}>{day} ×</button>)}</div>}
          <p className="tools-hint">{tr('최대 100회, 시작일 포함 366일 이내에서 선택할 수 있어요.')}</p>
        </fieldset>}
        {preview?.error && <p className="tools-hint">{preview.error}</p>}
        {preview && !preview.error && <p className="tools-hint">{tr('첫 일정 포함 총 {0}회', preview.count)}</p>}
        <p className="tools-hint">{tr('원본 포함 최대 100회, 시작일 다음 날부터 {0}일 이내입니다. 원본은 그대로 두며 매월 해당 날짜가 없는 달은 건너뜁니다.', span)}</p>
        <p className="tools-hint">{tr('기간·기본 알림·추가 알림·부재중 표시·공개 범위·상세 정보와 색상을 복사합니다. 참석자 초대는 각 회차에서 따로 설정하세요.')}</p>
        <div className="tools-actions"><button type="button" className="tools-primary" disabled={busy || !preview || Boolean(preview.error)} onClick={()=>void send('CREATE')}>{tr('반복 적용')}</button></div>
      </fieldset> : <fieldset disabled={busy} className="tools-group">
        <legend>{tr('반복 회차 관리')}</legend>
        <p className="tools-summary">{tr('{0} {1} · 최초 종료일 {2} · 남은 일정 {3}건', tr(freqNames[view.frequency]), view.weekdays && view.weekdays.split(',').map(n=>weekdayLabel(Number(n) % 7)).join('·'), view.until, view.count)}</p>
        <p className="tools-hint">{tr('각 회차는 개별 일정으로 저장됩니다. 주기·요일·종료일 자체를 다시 계산하거나 자동 연장하지 않습니다.')}</p>
        <label>{tr('적용 범위 ')}<select value={scope} onChange={e=>{ setScope(e.target.value as Scope); setConfirm(false) }}>
          {Object.keys(scopeNames).map(v=><option key={v} value={v}>{v==='THIS' ? tr('이 일정만') : v==='FOLLOWING' ? tr('이 일정과 이후 모든 일정') : tr('반복 전체')}</option>)}</select></label>
        <p className="tools-hint">{tr('{0}: {1}건에 적용합니다. ‘이번부터’는 이동 전 회차 순서({2})를 따릅니다.', tr(scopeNames[scope]), count, view.originalDate)}</p>
        <div className="tools-row">
          <label>{tr('새 제목 ')}<input value={title} placeholder={tr('기존 제목 유지')} onChange={e=>setTitle(e.target.value)} /></label>
          <label>{tr('선택 회차의 새 날짜 ')}<input type="date" value={date} onChange={e=>setDate(e.target.value)} /></label>
          <label>{tr('새 시작 시각 ')}<TimeSelect label={tr('새 시작 시각 ')} value={time} onChange={setTime} empty={view.schedule.startTime} /></label>
        </div>
        <p className="tools-hint">{tr('빈 항목은 그대로 둡니다. 날짜는 같은 일수만큼 옮기고, 시작 시각을 바꿔도 각 일정의 길이는 유지합니다.')}</p>
        <div className="tools-actions">
          <button className="tools-primary" type="button" disabled={confirm || (!title.trim()&&!date&&!time)} onClick={()=>void send('UPDATE')}>{tr('선택 범위 변경')}</button>
          {!confirm ? <button type="button" className="tools-link" onClick={()=>setConfirm(true)}>{tr('선택 범위 삭제')}</button> : <>
            <button type="button" className="tools-danger" onClick={()=>void send('DELETE')}>{tr('{0} {1}건 삭제 확인', tr(scopeNames[scope]), count)}</button>
            <button type="button" className="tools-secondary" onClick={()=>setConfirm(false)}>{tr('취소')}</button>
          </>}
        </div>
      </fieldset>}
    </>}
    {!deleted && <div className="tools-actions"><button type="button" className="tools-link" disabled={busy} onClick={refresh}>{tr('다시 불러오기')}</button></div>}
  </div>
}
