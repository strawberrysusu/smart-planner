import { useEffect, useRef, useState } from 'react'
import { api, getCurrentUserId } from '../api'
import { seoulTodayNow } from '../koreaTime'
import './TeamToolsPanel.css'

type Props = { scheduleId: number | null; onChanged: () => void }
type Member = { id: number; nickname: string }
type Reply = 'PENDING' | 'ACCEPTED' | 'DECLINED' | 'TENTATIVE'
type Guest = { userId: number; nickname: string; reply: Reply }
type Owner = { away: boolean; guests: Guest[] }
type Invitation = { id: number; host: string; date: string; start: string; endDate: string | null; end: string | null; reply: Reply }
type Check = { conflict: boolean; awayConflict: boolean }
type Slot = { start: string; end: string }
const route = '/api/calendar/collab'
const labels = { PENDING: '응답 전', ACCEPTED: '참석', DECLINED: '거절', TENTATIVE: '미정' }
const replies = ['ACCEPTED', 'DECLINED', 'TENTATIVE'] as const

export function TeamToolsPanel(props: Props) {
  // A different schedule/account must never inherit a previous selection or conflict result.
  return <Tools key={`${getCurrentUserId()}:${props.scheduleId}`} {...props} />
}

function Tools({ scheduleId, onChanged }: Props) {
  const [members, setMembers] = useState<Member[]>([])
  const [inbox, setInbox] = useState<Invitation[]>([])
  const [moreMembers, setMoreMembers] = useState(false)
  const [moreInbox, setMoreInbox] = useState(false)
  const [owner, setOwner] = useState<Owner | null>(null)
  const [selected, setSelected] = useState<number[]>([])
  const [date, setDate] = useState(seoulTodayNow)
  const [slots, setSlots] = useState<Slot[] | null>(null)
  const [check, setCheck] = useState<Check | null>(null)
  const [busy, setBusy] = useState(false)
  const [loading, setLoading] = useState(true)
  const [message, setMessage] = useState('')
  const live = useRef(true)
  const locked = useRef(false)
  const ownPath = `${route}/schedules/${scheduleId}`
  useEffect(() => {
    let valid = true; live.current = true
    Promise.all([api<Member[]>('GET', `${route}/members`), api<Invitation[]>('GET', `${route}/inbox`),
      scheduleId === null ? null : api<Owner>('GET', ownPath)]).then(([m, i, o]) => {
        if (!valid) return
        if (m.ok) { setMembers(m.data ?? []); setMoreMembers(m.data?.length === 30) }
        if (i.ok) { setInbox(i.data ?? []); setMoreInbox(i.data?.length === 30) }
        if (o?.ok) setOwner(o.data)
        setMessage([m,i,o].find(r => r && !r.ok)?.message ?? '')
        setLoading(false)
      })
    return () => { valid = false; live.current = false }
  }, [scheduleId, ownPath])
  async function run(work: () => Promise<void>) {
    if (locked.current) return
    locked.current = true; setBusy(true); setMessage('')
    try { await work() } finally { locked.current = false; if (live.current) setBusy(false) }
  }
  async function more(kind: 'members' | 'inbox') {
    if (kind === 'members') {
      const r = await api<Member[]>('GET', `${route}/members?after=${members[members.length-1].id}`)
      if (!live.current) return
      if (r.ok && r.data) { setMembers([...members,...r.data]); setMoreMembers(r.data.length === 30) } else setMessage(r.message)
    } else {
      const r = await api<Invitation[]>('GET', `${route}/inbox?before=${inbox[inbox.length-1].id}`)
      if (!live.current) return
      if (r.ok && r.data) { setInbox([...inbox,...r.data]); setMoreInbox(r.data.length === 30) } else setMessage(r.message)
    }
  }
  function toggle(id: number) {
    setSelected(selected.includes(id) ? selected.filter(n => n !== id) : [...selected,id]); setCheck(null); setSlots(null); setMessage('')
  }
  async function respond(invite: Invitation, reply: Reply) {
    const r = await api('PUT', `${route}/inbox/${invite.id}`, { reply })
    if (!live.current) return
    if (!r.ok) { setMessage(r.message); return }
    setInbox(inbox.map(i => i.id === invite.id ? {...i,reply} : i)); setSlots(null); setCheck(null); setMessage(`‘${labels[reply]}’로 답장했어요.`); onChanged()
  }
  async function markAway() {
    if (!owner) return
    const r = await api('PUT', `${ownPath}/away`, { enabled: !owner.away })
    if (!live.current) return
    if (!r.ok) { setMessage(r.message); return }
    setOwner({...owner,away:!owner.away}); setMessage(owner.away ? '부재중 표시를 해제했어요.' : '부재중으로 표시했어요.'); onChanged()
  }
  async function findSlots() {
    setSlots(null)
    const r = await api<Slot[]>('POST', `${route}/slots`, {memberIds:selected,date})
    if (!live.current) return
    if (r.ok) setSlots(r.data ?? []); else setMessage(r.message)
  }
  async function inspect() {
    const r = await api<Check>('POST', `${ownPath}/check`, {memberIds:selected})
    if (!live.current) return null
    if (r.ok && r.data) { setCheck(r.data); return r.data }
    setCheck(null); setMessage(r.message); return null
  }
  async function invite() {
    // Re-check before writing. A new conflict must be shown, not silently confirmed.
    const current = await inspect()
    if (!current || !live.current || (current.conflict && (!check?.conflict || current.awayConflict !== check.awayConflict))) return
    const r = await api('POST', `${ownPath}/invites`, {memberIds:selected})
    if (!live.current) return
    if (!r.ok) { setMessage(r.message); return }
    const o = await api<Owner>('GET',ownPath)
    if (!live.current) return
    if (o.ok) setOwner(o.data)
    setSelected([]); setCheck(null); setSlots(null); setMessage(o.ok ? '선택한 팀원에게 초대를 보냈어요.' : `초대를 보냈어요. ${o.message}`); onChanged()
  }
  return <section className="collab-tools" aria-label="팀 일정 도구">
    <h3>팀 일정 도구</h3>
    {loading && <p role="status">팀 정보를 불러오는 중…</p>}
    {!loading && <fieldset disabled={busy}>
      <legend>받은 초대</legend>
      {inbox.length === 0 && <p>받은 일정 초대가 없어요.</p>}
      {inbox.map(i => <article key={i.id}><strong>{i.host}님의 일정 초대</strong>
        <p>{i.date} {i.start.slice(0,5)} ~ {i.endDate ?? (i.end && i.end < i.start ? '다음 날' : '')} {i.end?.slice(0,5) ?? '종료 미정'}</p>
        <p>내 응답: {labels[i.reply]}</p><div className="collab-actions">{replies.map(s => <button key={s} type="button" aria-pressed={s === i.reply} disabled={s === i.reply} onClick={() => run(() => respond(i,s))}>{labels[s]}</button>)}</div>
      </article>)}
      {moreInbox && <button type="button" onClick={() => run(() => more('inbox'))}>이전 초대 더 보기</button>}
    </fieldset>}
    {owner && <fieldset disabled={busy}><legend>내 일정의 부재중 표시</legend>
      <label><input type="checkbox" checked={owner.away} onChange={() => run(markAway)} /> 부재중</label>
      <p>충돌 경고에는 제목이나 사유가 나오지 않아요. 기존 팀 캘린더의 공개 설정은 바뀌지 않아요.</p>
      {owner.guests.length > 0 && <><strong>보낸 초대</strong><ul>{owner.guests.map(g => <li key={g.userId}>{g.nickname}: {labels[g.reply]}</li>)}</ul></>}
    </fieldset>}
    {!loading && <fieldset disabled={busy}><legend>팀원과 시간 맞추기</legend>
      {!members.length && <p>선택할 다른 팀원이 없어요. 팀에 등록된 팀원만 선택할 수 있어요.</p>}
      {!!members.length && <><p>나와 함께할 팀원을 최대 12명 선택하세요.</p><div className="collab-actions">{members.map(m => <label key={m.id}><input type="checkbox" checked={selected.includes(m.id)} disabled={!selected.includes(m.id) && selected.length>=12} onChange={() => toggle(m.id)} /> {m.nickname}</label>)}</div></>}
      {moreMembers && <button type="button" onClick={() => run(() => more('members'))}>팀원 더 보기</button>}
      {!!members.length && <><label>찾을 날짜 <input type="date" value={date} onChange={e => {setDate(e.target.value);setSlots(null)}} /></label>
        <button type="button" disabled={!selected.length || !date} onClick={() => run(findSlots)}>공통 30분 빈 시간 찾기</button>
        <p>한국 시간 09:00~18:00 기준. 종료 미정 일정은 그날 남은 시간까지 제외해요.</p>
        {slots && <div aria-live="polite">{slots.length ? <><strong>{date} 가능한 시간</strong><ul className="collab-slots">{slots.map(s => <li key={s.start}>{s.start.slice(11,16)}~{s.end.slice(11,16)}</li>)}</ul></> : '모두 비어 있는 30분이 없어요.'}</div>}
        {owner ? <><div className="collab-actions"><button type="button" disabled={!selected.length} onClick={() => run(async()=>{await inspect()})}>이 일정 충돌 확인</button><button type="button" disabled={!selected.length} onClick={() => run(invite)}>{check?.conflict ? '충돌을 확인하고 초대 보내기' : '선택한 팀원 초대'}</button></div>
          {check && <p role="status">{check.awayConflict ? '선택한 시간에 부재중 일정이 겹쳐요.' : check.conflict ? '다른 일정과 시간이 겹쳐요.' : '겹치는 일정이 없어요.'}</p>}</> : <p>내 일정을 선택하면 팀원을 초대할 수 있어요.</p>}
      </>}
    </fieldset>}
    {message && <p role="status">{message}</p>}
  </section>
}
