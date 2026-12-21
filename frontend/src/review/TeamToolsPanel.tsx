// 이 파일 한눈에 보기: TeamToolsPanel.tsx
// [무엇이 보이나요]
// 현재 달력의 "일정 도구 → 팀 약속·부재중"이에요. 팀을 만들고 가입하는 TeamPage 와 역할이 달라요.
// 여기서는 이미 같은 팀인 사람들과 공통 시간을 찾고 초대를 주고받아요. 일정 선택 없이 받은 초대도 볼 수 있어요.
//
// [예로 따라가기]
// 동료 둘을 고르고 날짜를 넣은 뒤 "공통 30분 빈 시간 찾기"를 누르면 findSlots 가 실행돼요.
// 선택한 회원 번호와 날짜를 서버의 CollabController 로 보내요. CollabService 는 나까지 넣어
// 오전 9시~오후 6시 사이 모두 빈 구간을 골라 줘요. 내 일정을 고른 경우에는 그 시간의 충돌도 확인할 수 있어요.
//
// [낯선 말]
// React 에서 컴포넌트는 화면 한 조각, props 는 바깥에서 받은 값, state 는 화면이 기억하는 값이에요.
// async 함수는 서버 응답을 기다렸다 이어서 일할 수 있어요. await 는 그 답을 기다릴 곳을 표시해요.

import { useEffect, useRef, useState } from 'react'
import { api, getCurrentUserId, isStale } from '../api'
import { seoulTodayNow } from '../koreaTime'
import './TeamToolsPanel.css'
import { tr } from '../i18n'

// TypeScript 의 type 은 값의 모양을 적어요. 일정 번호는 아직 고르지 않으면 null 이에요.
type Props = { scheduleId: number | null; onChanged: () => void }
type Member = { id: number; nickname: string }
// Reply 는 네 값 중 하나예요. 초대가 처음 왔을 때는 PENDING 이고 나머지 세 개가 답장 버튼이에요.
type Reply = 'PENDING' | 'ACCEPTED' | 'DECLINED' | 'TENTATIVE'
type Guest = { userId: number; nickname: string; reply: Reply }
// Owner 는 내가 보낸 초대 목록과 부재중 여부, Invitation 은 내가 받은 초대 한 건을 담아요.
type Owner = { away: boolean; guests: Guest[] }
type Invitation = { allDay?: boolean; id: number; host: string; date: string; start: string; endDate: string | null; end: string | null; reply: Reply }
// Check 는 겹침 여부와 부재중도 겹치는지를 구분해요. Slot 은 가능한 30분의 시작과 끝이에요.
type Check = { conflict: boolean; awayConflict: boolean }
type Slot = { start: string; end: string }
// 모든 요청에 공통으로 붙는 주소예요. labels 로 서버 응답의 영문을 한글로 바꿔 보여 줘요.
const route = '/api/calendar/collab'
const labels = { PENDING: '응답 전', ACCEPTED: '참석', DECLINED: '거절', TENTATIVE: '미정' }
const replies = ['ACCEPTED', 'DECLINED', 'TENTATIVE'] as const

// 회원 번호와 일정 번호를 합쳐 key 를 정해요. 둘 중 하나가 바뀌면 React 가 안쪽 Tools 를 새로 만들어요.
export function TeamToolsPanel(props: Props) {
  return <Tools key={`${getCurrentUserId()}:${props.scheduleId}`} {...props} />
}

// 실제 내용을 그리는 화면 조각이에요. { scheduleId, onChanged }는 받은 두 값을 꺼내 쓰는 문법이에요.
function Tools({ scheduleId, onChanged }: Props) {
  // useState 는 값과 바꿀 함수를 함께 줘요. 앞의 두 목록에는 팀원과 받은 초대, 다음 두 값에는 더 보기 여부를 담아요.
  const [members, setMembers] = useState<Member[]>([])
  const [inbox, setInbox] = useState<Invitation[]>([])
  const [moreMembers, setMoreMembers] = useState(false)
  const [moreInbox, setMoreInbox] = useState(false)
  // 내 일정 정보, 내가 고른 동료들의 번호, 공통 시간을 찾을 날짜를 기억해요. 첫 날짜는 서울 기준 오늘이에요.
  const [owner, setOwner] = useState<Owner | null>(null)
  const [selected, setSelected] = useState<number[]>([])
  const [date, setDate] = useState(seoulTodayNow)
  // slots 가 null 이면 아직 결과가 없고 빈 배열 [] 이면 조회했지만 빈 시간이 없어요.
  const [slots, setSlots] = useState<Slot[] | null>(null)
  const [check, setCheck] = useState<Check | null>(null)
  // 첫 조회 중인 loading 과 버튼으로 요청을 처리하는 busy 를 구분해요.
  const [busy, setBusy] = useState(false)
  const [loading, setLoading] = useState(true)
  const [message, setMessage] = useState('')
  // useRef 는 다시 그리는 순간을 기다리지 않고 읽고 쓸 수 있어요. 화면이 열려 있는지와 연속 클릭을 막는 데 써요.
  const live = useRef(true)
  const locked = useRef(false)
  const ownPath = `${route}/schedules/${scheduleId}`
  // 선택한 일정이 달라지면 useEffect 가 다시 실행돼요. 이전 요청이 현재 화면을 덮지 않게 valid 를 따로 둬요.
  useEffect(() => {
    let valid = true; live.current = true
    // Promise.all 로 팀원과 받은 초대를 함께 요청해요. 내 일정이 선택됐으면 초대 현황도 읽어요.
    Promise.all([api<Member[]>('GET', `${route}/members`), api<Invitation[]>('GET', `${route}/inbox`),
      scheduleId === null ? null : api<Owner>('GET', ownPath)]).then(([m, i, o]) => {
        if (!valid) return
        // 세 결과를 m, i, o 순으로 받아요. ?? [] 는 자료가 비어 있으면 빈 목록을 쓰겠다는 표현이에요.
        // 한 번에 최대 30건이라 30건이 꽉 차면 더 있을 수 있어 더 보기 버튼을 열어요.
        if (m.ok) { setMembers(m.data ?? []); setMoreMembers(m.data?.length === 30) }
        if (i.ok) { setInbox(i.data ?? []); setMoreInbox(i.data?.length === 30) }
        if (o?.ok) setOwner(o.data)
        // 실패한 응답 중 첫 번째 안내를 보여 줘요. 성공한 목록들은 그대로 쓸 수 있어요.
        setMessage([m,i,o].find(r => r && !r.ok)?.message ?? '')
        setLoading(false)
      })
    // 창을 닫거나 대상을 바꾸면 정리 함수가 현재 작업 표시를 꺼요. 늦게 도착한 답이 남지 않게 해요.
    return () => { valid = false; live.current = false }
  }, [scheduleId, ownPath])

  // run 은 여러 버튼이 함께 써요. work 에는 초대 보내기처럼 나중에 끝날 일을 받아요.
  async function run(work: () => Promise<void>) {
    if (locked.current) return
    locked.current = true; setBusy(true); setMessage('')
    // finally 는 성공과 실패 모두에서 실행돼 다음 버튼을 누를 수 있게 해요.
    try { await work() } finally { locked.current = false; if (live.current) setBusy(false) }
  }

  // more 는 한 장 더 읽어요. 팀원은 작은 번호부터라 마지막보다 큰 번호(after)를 요청해요.
  async function more(kind: 'members' | 'inbox') {
    if (kind === 'members') {
      const r = await api<Member[]>('GET', `${route}/members?after=${members[members.length-1].id}`)
      if (!live.current) return
      // ... 로 기존 배열과 새 배열을 차례로 펼쳐 이어 붙여요. 실패하면 기존 목록을 지우지 않아요.
      if (r.ok && r.data) { setMembers([...members,...r.data]); setMoreMembers(r.data.length === 30) } else setMessage(r.message)
    } else {
      // 초대는 최신 번호부터 보여 줘서 마지막보다 작은 번호(before)를 요청해요.
      const r = await api<Invitation[]>('GET', `${route}/inbox?before=${inbox[inbox.length-1].id}`)
      if (!live.current) return
      if (r.ok && r.data) { setInbox([...inbox,...r.data]); setMoreInbox(r.data.length === 30) } else setMessage(r.message)
    }
  }

  // toggle 은 이미 체크한 사람은 filter 로 빼고, 처음 선택한 사람은 끝에 넣어요.
  // 사람이 달라지면 예전 시간과 충돌 결과는 더 이상 맞지 않아 지워요.
  function toggle(id: number) {
    setSelected(selected.includes(id) ? selected.filter(n => n !== id) : [...selected,id]); setCheck(null); setSlots(null); setMessage('')
  }

  // respond 는 받은 초대 번호로 답을 보내요. 일정 번호와 초대 번호는 서로 다르니 주의해요.
  async function respond(invite: Invitation, reply: Reply) {
    const seen = { date: invite.date, start: invite.start, endDate: invite.endDate, end: invite.end, allDay: invite.allDay }
    const r = await api('PUT', `${route}/inbox/${invite.id}`, { reply, seen })
    if (!live.current) return
    if (!r.ok) {
      // 시간이 바뀌었거나 취소된 초대는 새 목록을 보여 준다.
      if (isStale(r, [404, 409])) {
        const latest = await api<Invitation[]>('GET', `${route}/inbox`)
        if (!live.current) return
        if (latest.ok) { setInbox(latest.data ?? []); setMoreInbox(latest.data?.length === 30) }
      }
      setMessage(r.message); return
    }
    setInbox(inbox.map(i => i.id === invite.id ? {...i,reply} : i)); setSlots(null); setCheck(null); setMessage(tr('‘{0}’로 답장했어요.', tr(labels[reply]))); onChanged()
  }

  async function cancelInvite(guest: Guest) {
    if (!owner) return
    const r = await api('DELETE', `${ownPath}/invites/${guest.userId}`)
    if (!live.current) return
    if (!r.ok) { setMessage(r.message); return }
    setOwner({...owner,guests:owner.guests.filter(g => g.userId !== guest.userId)}); setCheck(null); setSlots(null)
    setMessage(tr('{0}님의 초대를 취소했어요.', guest.nickname)); onChanged()
  }

  // markAway 는 내 일정의 부재중 표시를 반대로 바꿔요. ! 는 참과 거짓을 뒤집어요.
  async function markAway() {
    if (!owner) return
    const r = await api('PUT', `${ownPath}/away`, { enabled: !owner.away })
    if (!live.current) return
    // 서버에서 실패하면 화면 상태를 먼저 바꾸지 않고 안내만 보여 줘요. 성공하면 새 상태를 반영해요.
    if (!r.ok) { setMessage(r.message); return }
    setOwner({...owner,away:!owner.away}); setMessage(owner.away ? tr('부재중 표시를 해제했어요.') : tr('부재중으로 표시했어요.')); onChanged()
  }

  // findSlots 는 고른 날짜와 팀원 목록을 보내 가능한 구간을 받아요. 내 번호는 서버가 붙여요.
  async function findSlots() {
    setSlots(null)
    const r = await api<Slot[]>('POST', `${route}/slots`, {memberIds:selected,date})
    if (!live.current) return
    if (r.ok) setSlots(r.data ?? []); else setMessage(r.message)
  }

  // inspect 는 이미 저장한 내 일정과 다른 일정이 겹치는지 확인해요. 경고만 보여 주고 초대를 보내지는 않아요.
  async function inspect() {
    const r = await api<Check>('POST', `${ownPath}/check`, {memberIds:selected})
    if (!live.current) return null
    // 결과를 화면에 보관하고 호출한 곳에도 돌려줘요. 실패한 경우 null 을 돌려줘 초대를 멈춰요.
    if (r.ok && r.data) { setCheck(r.data); return r.data }
    setCheck(null); setMessage(r.message); return null
  }

  // invite 는 전송 직전에 다시 검사해요. 방금 사이 새 충돌이 생겼거나 부재중 여부가 달라졌다면
  // 먼저 바뀐 경고를 보여 주고 멈춰요. 같은 충돌을 확인한 뒤 다시 누르면 전송할 수 있어요.
  async function invite() {
    const current = await inspect()
    if (!current || !live.current || (current.conflict && (!check?.conflict || current.awayConflict !== check.awayConflict))) return
    // 실제 초대를 보내는 요청이에요. 선택한 회원들의 번호를 서버에 보내요.
    const r = await api('POST', `${ownPath}/invites`, {memberIds:selected})
    if (!live.current) return
    if (!r.ok) { setMessage(r.message); return }
    // 성공 뒤 보낸 초대 목록을 다시 읽어요. 이 조회만 실패해도 이미 초대는 전송됐으니 구분해 알리고 선택을 비워요.
    const o = await api<Owner>('GET',ownPath)
    if (!live.current) return
    if (o.ok) setOwner(o.data)
    setSelected([]); setCheck(null); setSlots(null); setMessage(o.ok ? tr('선택한 팀원에게 초대를 보냈어요.') : tr('초대를 보냈어요. {0}', o.message)); onChanged()
  }
  return <section className="collab-tools tools-panel" aria-label={tr('팀 일정 도구')}>
    {loading && <p role="status" className="tools-status">{tr('팀 정보를 불러오는 중…')}</p>}
    {!loading && <fieldset disabled={busy} className="tools-card">
      <legend>{tr('받은 초대')}</legend>
      {inbox.length === 0 && <p className="tools-empty">{tr('받은 일정 초대가 없어요.')}</p>}
      {inbox.map(i => <article className="collab-invite" key={i.id}>
        <div className="collab-invite-head"><strong>{tr('{0}님의 일정 초대', i.host)}</strong>
          <span className="collab-when">{i.date} {i.allDay
            ? <>{i.endDate && i.endDate !== i.date && `~ ${i.endDate} `}{tr('종일')}</>
            : <>{i.start.slice(0,5)} ~ {i.endDate ?? (i.end && i.end < i.start ? tr('다음 날') : '')} {i.end?.slice(0,5) ?? tr('종료 미정')}</>}</span></div>
        <p className="tools-hint">{tr('내 응답: {0}', tr(labels[i.reply]))}</p>
        <div className="collab-actions">{replies.map(s => <button key={s} type="button" aria-pressed={s === i.reply} disabled={s === i.reply} onClick={() => run(() => respond(i,s))}>{tr(labels[s])}</button>)}</div>
      </article>)}
      {moreInbox && <button type="button" className="tools-secondary" onClick={() => run(() => more('inbox'))}>{tr('이전 초대 더 보기')}</button>}
    </fieldset>}
    {owner && <fieldset disabled={busy} className="tools-card"><legend>{tr('내 일정의 부재중 표시')}</legend>
      <label className="tools-chip"><input type="checkbox" checked={owner.away} onChange={() => run(markAway)} />{tr(' 부재중')}</label>
      <p className="tools-hint">{tr('충돌 경고에는 제목이나 사유가 나오지 않아요. 기존 팀 캘린더의 공개 설정은 바뀌지 않아요.')}</p>
      {owner.guests.length > 0 && <><strong className="tools-section-label">{tr('보낸 초대')}</strong><ul className="collab-guests">{owner.guests.map(g => <li key={g.userId}><span>{g.nickname}</span><span>{tr(labels[g.reply])}</span><button type="button" className="tools-secondary" aria-label={tr('{0}님 초대 취소', g.nickname)} onClick={() => run(() => cancelInvite(g))}>{tr('초대 취소')}</button></li>)}</ul></>}
    </fieldset>}
    {!loading && <fieldset disabled={busy} className="tools-card"><legend>{tr('팀원과 시간 맞추기')}</legend>
      {!members.length && <p className="tools-empty">{tr('선택할 다른 팀원이 없어요. 팀에 등록된 팀원만 선택할 수 있어요.')}</p>}
      {!!members.length && <><p className="tools-hint">{tr('나와 함께할 팀원을 최대 12명 선택하세요.')}</p><div className="tools-chips">{members.map(m => <label key={m.id} className="tools-chip"><input type="checkbox" checked={selected.includes(m.id)} disabled={!selected.includes(m.id) && selected.length>=12} onChange={() => toggle(m.id)} /> {m.nickname}</label>)}</div></>}
      {moreMembers && <button type="button" className="tools-secondary" onClick={() => run(() => more('members'))}>{tr('팀원 더 보기')}</button>}
      {!!members.length && <>
        <div className="tools-row">
          <label>{tr('찾을 날짜 ')}<input type="date" value={date} onChange={e => {setDate(e.target.value);setSlots(null)}} /></label>
          <button type="button" className="tools-primary" disabled={!selected.length || !date} onClick={() => run(findSlots)}>{tr('공통 30분 빈 시간 찾기')}</button>
        </div>
        <p className="tools-hint">{tr('한국 시간 09:00~18:00 기준. 종료 미정 일정은 1시간, 부재중이면 그날 남은 시간까지 제외해요.')}</p>
        {slots && <div aria-live="polite" className="tools-panel">{slots.length ? <><strong className="tools-section-label">{tr('{0} 가능한 시간', date)}</strong><ul className="collab-slots">{slots.map(s => <li key={s.start}>{s.start.slice(11,16)}~{s.end.slice(11,16)}</li>)}</ul></> : tr('모두 비어 있는 30분이 없어요.')}</div>}
        {owner ? <><div className="collab-actions"><button type="button" disabled={!selected.length} onClick={() => run(async()=>{await inspect()})}>{tr('이 일정 충돌 확인')}</button><button type="button" disabled={!selected.length} onClick={() => run(invite)}>{check?.conflict ? tr('충돌을 확인하고 초대 보내기') : tr('선택한 팀원 초대')}</button></div>
          {check && <p role="status" className="tools-status">{check.awayConflict ? tr('선택한 시간에 부재중 일정이 겹쳐요.') : check.conflict ? tr('다른 일정과 시간이 겹쳐요.') : tr('겹치는 일정이 없어요.')}</p>}</> : <p className="tools-hint">{tr('내 일정을 선택하면 팀원을 초대할 수 있어요.')}</p>}
      </>}
    </fieldset>}
    {message && <p role="status" className="tools-status">{message}</p>}
  </section>
}
