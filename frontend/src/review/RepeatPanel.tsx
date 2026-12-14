// 이 파일 한눈에 보기: RepeatPanel.tsx
// [화면에서 찾아보기]
// 현재 달력의 "일정 도구 → 반복 일정"이에요. CalendarTools 에서 내 일정을 고르면
// 서버에서 반복 여부를 읽고 "새 반복 설정" 또는 "반복 회차 관리" 중 하나를 보여 줘요.
//
// [예로 따라가기]
// 12월 1일 원본을 3일까지 매일 반복하면 원본까지 세 건이에요. 2일 것을 골라 "이번부터"를 누르면
// 두 건을 바꿔요. 날짜를 한 번 옮겼더라도 순서는 처음 만든 회차 기준이에요.
// 화면에서 조건을 고르고 send 를 누르면 RepeatController 와 RepeatService 가 날짜를 확인하고 장부에 써요.

// useState 는 화면에서 기억할 값, useRef 는 즉시 읽고 바꿀 보관 칸, useEffect 는 화면을 그린 뒤 할 일을 맡아요.
import { useEffect, useRef, useState } from 'react'
import { api } from '../api'
import { pendingRequest, type PendingRequest } from '../requestIds'
import { tr, weekdayLabel } from '../i18n'

// type 으로 입력의 모양을 적어요. onChanged 는 바깥에 변경을 알리는 함수예요.
type Props = { scheduleId: number | null; onChanged: () => void }
// | 로 가능한 값들을 나열해요. 주기는 매일·매주·매월, 범위는 이번만·이번부터·전체예요.
type Frequency = 'DAILY' | 'WEEKLY' | 'MONTHLY'
type Scope = 'THIS' | 'FOLLOWING' | 'ALL'
// View 는 서버에서 읽은 내용이에요. version 은 편집 중 다른 창에서 일정이 바뀌었는지 알아보는 값이에요.
type View = { schedule: { title: string; date: string; startTime: string }; version: string; frequency: Frequency | null;
  until: string | null; weekdays: string; count: number; following: number; originalDate: string }
// 서버에서 쓰는 영문 값과 화면의 한글 문구를 연결해요. 배열은 0부터 세고 서버의 월요일은 1부터 세요.
const freqNames = { DAILY: '매일', WEEKLY: '매주', MONTHLY: '매월' }
const scopeNames = { THIS: '이번만', FOLLOWING: '이번부터', ALL: '전체' }
// 서버는 요일을 1(월)~7(일)로 적어요. weekdayLabel은 일요일이 0번이라 7로 나눈 나머지를 넣어요.
const weekdays = [1, 2, 3, 4, 5, 6, 7]
// 반복해서 쓸 모양 이름들을 글자 하나로 묶어 뒀어요. 입력 칸과 주요 버튼에 각각 붙여요.
const field = 'rounded-lg border border-outline-variant bg-surface px-2 py-1.5 text-sm'
const action = 'rounded-lg bg-primary px-3 py-2 text-sm font-semibold text-on-primary disabled:opacity-50'

// RepeatPanel 은 도구의 바깥 화면이에요. 번호가 없으면 안내만, 있으면 Editor 를 그려요.
// key 가 일정 번호라 대상을 바꾸면 이전 일정에 쓰던 날짜와 제목이 새 화면에 남지 않아요.
export function RepeatPanel({ scheduleId, onChanged }: Props) {
  return <section aria-label={tr('반복 일정 도구')} className="space-y-3 rounded-xl border border-outline-variant p-4">
    <h3 className="font-bold">{tr('반복 일정')}</h3>
    {scheduleId === null ? <p>{tr('반복할 내 일정이나 변경할 회차를 먼저 선택하세요.')}</p> :
      <Editor key={scheduleId} id={scheduleId} onChanged={onChanged} />}
  </section>
}

// Editor 는 선택한 일정 하나의 설정과 변경을 담당해요. id=42 라면 /api/calendar/repeat/42 를 사용해요.
function Editor({id, onChanged}: {id: number; onChanged: () => void}) {
  const url = `/api/calendar/repeat/${id}`
  // view 는 서버에서 확인한 값이에요. reload 가 바뀌면 같은 일정도 다시 읽어요.
  const [view,setView] = useState<View | null>(null)
  const [reload,setReload] = useState(0)
  // 아직 반복이 없을 때 새로 정할 주기, 종료일, 요일들이에요. 시작값은 매일, 종료일 미입력, 요일 선택 없음이에요.
  const [freq,setFreq] = useState<Frequency>('DAILY')
  const [until,setUntil] = useState('')
  const [days,setDays] = useState<number[]>([])
  // 이미 반복된 일정에서는 바꿀 범위와 새 제목·날짜·시각을 기억해요. 기본 범위는 한 건이에요.
  const [scope,setScope] = useState<Scope>('THIS')
  const [title,setTitle] = useState(''), [date,setDate] = useState(''), [time,setTime] = useState('')
  // 삭제 확인 중, 저장 중, 삭제 완료를 구분해 실수로 대상을 또 바꾸거나 지우지 않도록 해요.
  const [confirm,setConfirm] = useState(false), [busy,setBusy] = useState(false), [deleted,setDeleted] = useState(false)
  const [message,setMessage] = useState(''), [err,setErr] = useState('')
  // pending 은 결과를 아직 확인하지 못한 주문과 그 번호예요. sending 은 연속 클릭을 바로 막는 표시예요.
  const pending = useRef<PendingRequest<Record<string,unknown>> | null>(null)
  const sending = useRef(false)
  // 일정 주소가 바뀌거나 다시 불러오기를 누르면 서버에서 현재 상태를 읽어요.
  useEffect(() => {
    let current = true
    api<View>('GET',url,undefined,{background:true}).then(result => {
      // current 는 이 조회가 아직 유효한지예요. 다른 화면으로 넘어간 뒤 돌아온 옛 응답은 사용하지 않아요.
      if (!current) return
      setView(result.ok ? result.data : null); setErr(result.ok ? '' : result.message)
    })
    return () => { current = false }
  },[url,reload])

  // 다시 읽을 때는 삭제 확인을 해제해요. 바뀐 내용과 회차 수를 보고 새로 결정해야 해요.
  function refresh() { setConfirm(false); setView(null); setErr(''); setReload(x=>x+1) }
  // send 는 새 반복 적용, 기존 회차 수정, 삭제 세 가지 버튼이 함께 써요.
  async function send(kind: 'CREATE'|'UPDATE'|'DELETE') {
    // 서버 상태를 읽기 전이거나 다른 요청을 보내는 중이면 여기서 끝내요.
    if (!view || sending.current) return
    sending.current = true; setBusy(true); setErr(''); setMessage('')
    // 생성은 주기와 종료일을 보내고, 요일은 매주일 때만 넣어요. 예를 들어 월·목이면 [1,4]예요.
    const body: Record<string,unknown> = kind === 'CREATE' ? {version:view.version,frequency:freq,until,weekdays:freq==='WEEKLY' ? days : []} :
      // 변경은 범위와 작업을 넣어요. ... 는 다른 상자의 항목을 펼쳐 넣는 문법이에요.
      // 수정일 때만 새 값을 담고 빈 칸은 null 로 보내 기존 값을 유지해요. 삭제에는 변경 내용을 안 넣어요.
      {version:view.version,scope,action:kind,...(kind==='UPDATE' ? {title:title||null,date:date||null,startTime:time||null} : {})}
    // 같은 내용으로 재시도하면 이전 번호를 써요. 저장은 됐지만 답을 못 받은 경우 두 번 처리되지 않게 도와줘요.
    pending.current = pendingRequest(pending.current,body)
    try {
      // await 로 응답을 기다려요. 반복을 새로 설정할 때는 POST, 회차를 수정·삭제할 때는 PUT 을 써요.
      const result = await api<{affected:number}>(kind==='CREATE'?'POST':'PUT',url,{...body,requestId:pending.current.requestId})
      // 실패하면 입력을 지우지 않고 이유를 표시해요. 성공했을 때만 요청 기록과 입력 칸을 초기화해요.
      if (!result.ok || !result.data) { setErr(result.message || tr('요청을 완료하지 못했습니다.')); return }
      pending.current = null; setConfirm(false); setTitle(''); setDate(''); setTime(''); setScope('THIS')
      // affected 는 실제로 처리한 수예요. 삭제 후엔 대상이 사라져 편집을 닫고, 나머지는 다시 조회해요.
      setMessage(kind==='DELETE' ? tr('{0}회 삭제했습니다.', result.data.affected) : kind==='CREATE' ? tr('{0}회 반복 적용했습니다.', result.data.affected) : tr('{0}회 변경했습니다.', result.data.affected))
      if (kind==='DELETE') { setDeleted(true); setView(null) } else refresh()
      onChanged()
    // finally 는 성공하든 중간에 실패해 돌아가든 실행돼요. 다음 시도를 할 수 있도록 바쁜 표시를 풀어요.
    } finally { sending.current=false; setBusy(false) }
  }

  // 버튼에 표시할 예상 건수예요. 이번만은 1, 전체는 count, 이번부터는 선택 회차를 포함한 following 이에요.
  const count = !view ? 0 : scope==='THIS' ? 1 : scope==='ALL' ? view.count : view.following
  // 아래 JSX 는 값에 맞춰 화면을 만드는 문법이에요. view.frequency 가 비면 새 설정을 보여 줘요.
  // onChange 는 사용자가 값을 바꿀 때 실행돼요. 매주 선택지는 i+1 로 서버의 요일 번호에 맞춰요.
  // 기존 반복에서는 적용 범위가 바뀌면 삭제 확인을 취소해요. 처음 삭제를 누르면 확인 화면만 열리고
  // 범위와 건수가 적힌 두 번째 버튼을 눌러야 send('DELETE') 가 실행돼요.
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
          {Object.entries(scopeNames).map(([v,n])=><option key={v} value={v}>{v==='THIS' ? tr('이 일정만') : v==='FOLLOWING' ? tr('이 일정과 이후 일정 모두') : tr(n)}</option>)}</select></label>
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
