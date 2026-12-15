import { useEffect, useRef, useState } from 'react'
import { api } from '../api'
import { pendingRequest, type PendingRequest } from '../requestIds'
import { tr, weekdayLabel } from '../i18n'

type Props = { scheduleId: number | null; onChanged: () => void }
type Frequency = 'DAILY' | 'WEEKLY' | 'MONTHLY'
type Scope = 'THIS' | 'FOLLOWING' | 'ALL'
type View = { schedule: { title: string; date: string; startTime: string }; version: string; frequency: Frequency | null;
  until: string | null; weekdays: string; count: number; following: number; originalDate: string }
const freqNames = { DAILY: '매일', WEEKLY: '매주', MONTHLY: '매월' }
const scopeNames = { THIS: '이번만', FOLLOWING: '이번부터', ALL: '전체' }
const weekdays = [1, 2, 3, 4, 5, 6, 7]
const field = 'rounded-lg border border-outline-variant bg-surface px-2 py-1.5 text-sm'
const action = 'rounded-lg bg-primary px-3 py-2 text-sm font-semibold text-on-primary disabled:opacity-50'

export function RepeatPanel({ scheduleId, onChanged }: Props) {
  return <section aria-label={tr('반복 일정 도구')} className="space-y-3 rounded-xl border border-outline-variant p-4">
    <h3 className="font-bold">{tr('반복 일정')}</h3>
    {scheduleId === null ? <p>{tr('반복할 내 일정이나 변경할 회차를 먼저 선택하세요.')}</p> :
      <Editor key={scheduleId} id={scheduleId} onChanged={onChanged} />}
  </section>
}

function Editor({id, onChanged}: {id: number; onChanged: () => void}) {
  const url = `/api/calendar/repeat/${id}`
  const [view,setView] = useState<View | null>(null)
  const [reload,setReload] = useState(0)
  const [freq,setFreq] = useState<Frequency>('DAILY')
  const [until,setUntil] = useState('')
  const [days,setDays] = useState<number[]>([])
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
  async function send(kind: 'CREATE'|'UPDATE'|'DELETE') {
    if (!view || sending.current) return
    sending.current = true; setBusy(true); setErr(''); setMessage('')
    const body: Record<string,unknown> = kind === 'CREATE' ? {version:view.version,frequency:freq,until,weekdays:freq==='WEEKLY' ? days : []} :
      {version:view.version,scope,action:kind,...(kind==='UPDATE' ? {title:title||null,date:date||null,startTime:time||null} : {})}
    pending.current = pendingRequest(pending.current,body)
    try {
      const result = await api<{affected:number}>(kind==='CREATE'?'POST':'PUT',url,{...body,requestId:pending.current.requestId})
      if (!result.ok || !result.data) { setErr(result.message || tr('요청을 완료하지 못했습니다.')); return }
      pending.current = null; setConfirm(false); setTitle(''); setDate(''); setTime(''); setScope('THIS')
      setMessage(kind==='DELETE' ? tr('{0}회 삭제했습니다.', result.data.affected) : kind==='CREATE' ? tr('{0}회 반복 적용했습니다.', result.data.affected) : tr('{0}회 변경했습니다.', result.data.affected))
      if (kind==='DELETE') { setDeleted(true); setView(null) } else refresh()
      onChanged()
    } finally { sending.current=false; setBusy(false) }
  }

  const count = !view ? 0 : scope==='THIS' ? 1 : scope==='ALL' ? view.count : view.following
  return <div className="space-y-3 text-sm">
    {err && <p role="alert">{err}</p>}{message && <p role="status">{message}</p>}
    {!deleted && !view && !err && <p role="status">{tr('일정 확인 중…')}</p>}
    {!deleted && <button type="button" className="underline" disabled={busy} onClick={refresh}>{tr('다시 불러오기')}</button>}
    {view && <><p><strong>{view.schedule.title}</strong> · {view.schedule.date} {view.schedule.startTime}</p>
      {!view.frequency ? <fieldset disabled={busy} className="space-y-2"><legend>{tr('새 반복 설정')}</legend>
        <div className="flex flex-wrap items-center gap-2"><label>{tr('주기 ')}<select className={field} value={freq} onChange={e=>setFreq(e.target.value as Frequency)}>
          {Object.entries(freqNames).map(([v,n])=><option key={v} value={v}>{tr(n)}</option>)}</select></label>
        <label>{tr('반복 종료일 ')}<input className={field} type="date" value={until} onChange={e=>setUntil(e.target.value)}/></label></div>
        {freq==='WEEKLY' && <fieldset className="flex flex-wrap gap-2"><legend>{tr('반복할 요일')}</legend>{weekdays.map(day=><label key={day}><input type="checkbox" checked={days.includes(day)}
          onChange={e=>setDays(e.target.checked ? [...days,day].sort((a,b)=>a-b) : days.filter(n=>n!==day))}/> {weekdayLabel(day % 7)}</label>)}</fieldset>}
        <p>{tr('원본 포함 최대 100회, 366일 이내입니다. 원본은 그대로 두며 매월 해당 날짜가 없는 달은 건너뜁니다.')}</p>
        <p>{tr('기간·기본 알림·공개 범위·상세 정보와 색상을 복사합니다. 추가 알림과 참석자 초대는 각 회차에서 따로 설정하세요.')}</p>
        <button type="button" className={action} disabled={!until || (freq==='WEEKLY' && !days.length)} onClick={()=>void send('CREATE')}>{tr('반복 적용')}</button>
      </fieldset> : <fieldset disabled={busy} className="space-y-3"><legend>{tr('반복 회차 관리')}</legend>
        <p>{tr('{0} {1} · 최초 종료일 {2} · 남은 일정 {3}건', tr(freqNames[view.frequency]), view.weekdays && view.weekdays.split(',').map(n=>weekdayLabel(Number(n) % 7)).join('·'), view.until, view.count)}</p>
        <p>{tr('각 회차는 개별 일정으로 저장됩니다. 주기·요일·종료일 자체를 다시 계산하거나 자동 연장하지 않습니다.')}</p>
        <label>{tr('적용 범위 ')}<select className={field} value={scope} onChange={e=>{ setScope(e.target.value as Scope); setConfirm(false) }}>
          {Object.keys(scopeNames).map(v=><option key={v} value={v}>{v==='THIS' ? tr('이 일정만') : v==='FOLLOWING' ? tr('이 일정과 이후 모든 일정') : tr('반복 전체')}</option>)}</select></label>
        <p>{tr('{0}: {1}건에 적용합니다. ‘이번부터’는 이동 전 회차 순서({2})를 따릅니다.', tr(scopeNames[scope]), count, view.originalDate)}</p>
        <div className="flex flex-wrap gap-2"><label>{tr('새 제목 ')}<input className={field} value={title} placeholder={tr('기존 제목 유지')} onChange={e=>setTitle(e.target.value)} /></label>
          <label>{tr('선택 회차의 새 날짜 ')}<input type="date" className={field} value={date} onChange={e=>setDate(e.target.value)} /></label>
          <label>{tr('새 시작 시각 ')}<input type="time" className={field} value={time} onChange={e=>setTime(e.target.value)} /></label></div>
        <p>{tr('빈 항목은 그대로 둡니다. 날짜는 같은 일수만큼 옮기고, 시작 시각을 바꿔도 각 일정의 길이는 유지합니다.')}</p>
        <div className="flex flex-wrap gap-3"><button className={action} type="button" disabled={confirm || (!title.trim()&&!date&&!time)} onClick={()=>void send('UPDATE')}>{tr('선택 범위 변경')}</button>
          {!confirm ? <button type="button" className="underline" onClick={()=>setConfirm(true)}>{tr('선택 범위 삭제')}</button> : <>
          <button type="button" className="font-bold text-red-700" onClick={()=>void send('DELETE')}>{tr('{0} {1}건 삭제 확인', tr(scopeNames[scope]), count)}</button>
          <button type="button" onClick={()=>setConfirm(false)}>{tr('취소')}</button></>}</div>
      </fieldset>}
    </>}
  </div>
}
