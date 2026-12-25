import { useEffect, useRef, useState } from 'react'
import { api, getCurrentUserId, isStale } from '../api'
import { seoulTodayNow } from '../koreaTime'
import './TeamToolsPanel.css'
import { tr } from '../i18n'
import type { TeamBrief } from '../types'

type Props = { scheduleId: number | null; onChanged: () => void; teams?: TeamBrief[]; teamId?: number }
type Member = { id: number; nickname: string }
type Reply = 'PENDING' | 'ACCEPTED' | 'DECLINED' | 'TENTATIVE'
type Guest = { userId: number; nickname: string; reply: Reply }
type Owner = { away: boolean; guests: Guest[] }
type Invitation = { allDay?: boolean; id: number; host: string; date: string; start: string; endDate: string | null; end: string | null; reply: Reply }
type Check = { conflict: boolean; awayConflict: boolean }
type Slot = { start: string; end: string }
const route = '/api/calendar/collab'
const labels = { PENDING: '응답 전', ACCEPTED: '참석', DECLINED: '거절', TENTATIVE: '미정' }
const replies = ['ACCEPTED', 'DECLINED', 'TENTATIVE'] as const

export function TeamToolsPanel(props: Props) {
  const [picked, setPicked] = useState<number>()
  const { teams = [] } = props
  const teamId = teams.some(team => team.id === picked) ? picked : props.teamId
  // 팀을 바꾸면 고른 팀원과 결과가 다른 팀 것과 섞이지 않게 처음부터 다시 만든다.
  return <Tools key={`${getCurrentUserId()}:${props.scheduleId}:${teamId}`} {...props} teamId={teamId} onPickTeam={setPicked} />
}

function Tools({ scheduleId, onChanged, teams = [], teamId, onPickTeam }: Props & { onPickTeam: (id: number) => void }) {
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
  const teamBody = teamId === undefined ? {} : { teamId }
  useEffect(() => {
    let valid = true; live.current = true
    Promise.all([api<Member[]>('GET', `${route}/members${teamId === undefined ? '' : `?teamId=${teamId}`}`), api<Invitation[]>('GET', `${route}/inbox`),
      scheduleId === null ? null : api<Owner>('GET', ownPath)]).then(([m, i, o]) => {
        if (!valid) return
        if (m.ok) { setMembers(m.data ?? []); setMoreMembers(m.data?.length === 30) }
        if (i.ok) { setInbox(i.data ?? []); setMoreInbox(i.data?.length === 30) }
        if (o?.ok) setOwner(o.data)
        setMessage([m,i,o].find(r => r && !r.ok)?.message ?? '')
        setLoading(false)
      })
    return () => { valid = false; live.current = false }
  }, [scheduleId, ownPath, teamId])

  async function run(work: () => Promise<void>) {
    if (locked.current) return
    locked.current = true; setBusy(true); setMessage('')
    try { await work() } finally { locked.current = false; if (live.current) setBusy(false) }
  }

  async function more(kind: 'members' | 'inbox') {
    if (kind === 'members') {
      const r = await api<Member[]>('GET', `${route}/members?after=${members[members.length-1].id}${teamId === undefined ? '' : `&teamId=${teamId}`}`)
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
    setInbox(inbox.map(i => i.id === invite.id ? {...i,reply} : i)); setSlots(null); setCheck(null); setMessage(tr('‘{0}’ 답장을 보냈어요.', tr(labels[reply]))); onChanged()
  }

  async function cancelInvite(guest: Guest) {
    if (!owner) return
    const r = await api('DELETE', `${ownPath}/invites/${guest.userId}`)
    if (!live.current) return
    if (!r.ok) { setMessage(r.message); return }
    setOwner({...owner,guests:owner.guests.filter(g => g.userId !== guest.userId)}); setCheck(null); setSlots(null)
    setMessage(tr('{0}님의 초대를 취소했어요.', guest.nickname)); onChanged()
  }

  async function markAway() {
    if (!owner) return
    const r = await api('PUT', `${ownPath}/away`, { enabled: !owner.away })
    if (!live.current) return
    if (!r.ok) { setMessage(r.message); return }
    setOwner({...owner,away:!owner.away}); setMessage(owner.away ? tr('부재중 표시를 해제했어요.') : tr('부재중으로 표시했어요.')); onChanged()
  }

  async function findSlots() {
    setSlots(null)
    const r = await api<Slot[]>('POST', `${route}/slots`, {memberIds:selected,date,...teamBody})
    if (!live.current) return
    if (r.ok) setSlots(r.data ?? []); else setMessage(r.message)
  }

  async function inspect() {
    const r = await api<Check>('POST', `${ownPath}/check`, {memberIds:selected,...teamBody})
    if (!live.current) return null
    if (r.ok && r.data) { setCheck(r.data); return r.data }
    setCheck(null); setMessage(r.message); return null
  }

  async function invite() {
    const current = await inspect()
    if (!current || !live.current || (current.conflict && (!check?.conflict || current.awayConflict !== check.awayConflict))) return
    const r = await api('POST', `${ownPath}/invites`, {memberIds:selected,...teamBody})
    if (!live.current) return
    if (!r.ok) { setMessage(r.message); return }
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
      <p className="tools-hint">{tr('충돌 경고에는 제목이나 사유가 나오지 않아요. 기존 팀 캘린더의 공개 설정은 바뀌지 않아요.')} {tr('나만 보기 일정은 부재중으로 표시해도 팀원의 빈 시간 찾기와 충돌 확인에 반영되지 않아요.')}</p>
      {owner.guests.length > 0 && <><strong className="tools-section-label">{tr('보낸 초대')}</strong><ul className="collab-guests">{owner.guests.map(g => <li key={g.userId}><span>{g.nickname}</span><span>{tr(labels[g.reply])}</span><button type="button" className="tools-secondary" aria-label={tr('{0}님 초대 취소', g.nickname)} onClick={() => run(() => cancelInvite(g))}>{tr('초대 취소')}</button></li>)}</ul></>}
    </fieldset>}
    {!loading && <fieldset disabled={busy} className="tools-card"><legend>{tr('팀원과 시간 맞추기')}</legend>
      {teams.length > 1 && <div className="tools-row"><label>{tr('함께할 팀')}<select value={teamId} onChange={e => onPickTeam(Number(e.target.value))}>
        {teams.map(team => <option key={team.id} value={team.id}>{team.name}</option>)}
      </select></label></div>}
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
