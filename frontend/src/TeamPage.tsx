import { useCallback, useEffect, useState } from 'react'
import { ACCOUNT_CHANGED, api, type ApiResult } from './api'
import { koreanDate, monthKey, timeRange, todayKey } from './dates'
import { colorOf } from './labelColors'
import MonthGrid from './MonthGrid'
import MonthNav from './MonthNav'
import type { Member, MemberMonth, Team, TeamMonth } from './types'

// 한 칸에 보여 줄 팀원 라벨 수. 넘으면 "+2" 처럼 줄여 보여 준다
const MAX_TAGS = 3

// 팀에 들어가기 전에, 그리고 팀 화면에서 보여 주는 공유 안내
const SHARING_NOTICE =
  '팀에 들어가면 팀원이 내 라벨과 일정(제목·시간)을 볼 수 있어요. 팀에 들어가기 전에 넣은 일정도 보여요. ' +
  '보여 주고 싶지 않은 일정은 내 캘린더에서 "나만 보기"를 고르면, 팀원에게는 "비공개 일정"과 시간만 보여요.'

// 팀 화면. 팀이 없으면 만들기·들어가기, 있으면 초대 코드와 팀 캘린더.
// meId = 로그인한 회원 번호 (팀 캘린더에서 내 일정을 알아보려고 쓴다)
function TeamPage({ meId }: { meId: number }) {
  // 내 팀. undefined = 확인 중, null = 팀 없음
  const [team, setTeam] = useState<Team | null | undefined>(undefined)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  // 팀이 처음 뜰 때 내 팀을 확인한다
  useEffect(() => {
    let cancelled = false
    async function load() {
      const result = await api<{ team: Team | null }>('GET', '/api/teams/me')
      if (cancelled) {
        return
      }
      if (result.ok && result.data !== null) {
        setTeam(result.data.team)
      } else {
        setError(result.message)
      }
    }
    load()
    return () => {
      cancelled = true
    }
  }, [])

  // 팀 캘린더가 받아 온 팀원 목록으로 내 팀의 팀원 목록을 바꾼다.
  // useCallback 으로 감싸서 TeamPage 를 다시 그려도 같은 함수가 넘어가게 한다 (그래야 팀 캘린더가 쓸데없이 다시 받아 오지 않는다)
  const updateMembers = useCallback((members: Member[]) => {
    setTeam((prev) => (prev ? { ...prev, members } : prev))
  }, [])

  // 다른 탭(화면)에서 팀이 바뀐 것을 알았을 때: 안내를 남기고 내 팀을 서버에서 다시 받아 온다
  const teamChanged = useCallback(async (message: string) => {
    setError(message)
    const result = await api<{ team: Team | null }>('GET', '/api/teams/me')
    if (result.ok && result.data !== null) {
      setTeam(result.data.team)
    }
  }, [])

  async function leave(teamId: number) {
    if (!window.confirm('팀에서 나갈까요? 마지막 한 명이 나가면 팀이 없어져요.')) {
      return
    }
    setBusy(true)
    setError('')
    // 지금 화면이 보여 주는 팀의 번호를 같이 보낸다. 서버는 지금 내 팀과 다르면 아무것도 하지 않고 409 로 답한다
    const result = await api<null>('POST', '/api/teams/leave', { teamId })
    setBusy(false)
    if (result.ok) {
      setTeam(null)
    } else if (result.status === 409 && result.code !== ACCOUNT_CHANGED) {
      // 다른 화면에서 이미 팀을 나갔거나 다른 팀에 들어갔다
      await teamChanged(result.message)
    } else {
      setError(result.message)
    }
  }

  if (team === undefined) {
    return error !== '' ? (
      <p className="error" role="alert">
        {error}
      </p>
    ) : (
      <p className="sub">불러오는 중...</p>
    )
  }

  if (team === null) {
    // error = 다른 화면에서 팀이 바뀌어 "팀 없음"으로 돌아왔을 때의 안내
    return <NoTeam notice={error} onJoined={setTeam} onTeamChanged={teamChanged} />
  }

  return (
    <>
      {/* 팀 캘린더를 받아 올 때마다 팀원 목록도 그 답으로 새로 맞춘다 (그사이 누가 들어오거나 나갔을 수 있다) */}
      <TeamCalendar team={team} meId={meId} onMembers={updateMembers} onTeamChanged={teamChanged} />

      <section className="panel team-info" aria-labelledby="team-info-title">
        <h2 id="team-info-title">{team.name}</h2>
        <p className="sub small">
          팀원은 내 라벨과 일정(제목·시간)을 볼 수 있어요. 숨기고 싶은 일정은 내 캘린더에서 "나만 보기"로 바꿔 주세요.
        </p>
        <InviteCode code={team.inviteCode} />
        <h3>팀원 {team.members.length}명</h3>
        <ul className="member-list">
          {team.members.map((member) => (
            <li key={member.id}>{member.nickname}</li>
          ))}
        </ul>
        {error !== '' && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
        <button type="button" className="text-button danger" disabled={busy} onClick={() => leave(team.id)}>
          팀에서 나가기
        </button>
      </section>
    </>
  )
}

// 팀이 없을 때: 팀 만들기와 초대 코드로 들어가기
type NoTeamProps = {
  notice: string // 위에 보여 줄 안내 (없으면 빈 글자)
  onJoined: (team: Team) => void
  onTeamChanged: (message: string) => void // 다른 화면에서 이미 팀에 들어간 것을 알았을 때
}

function NoTeam({ notice, onJoined, onTeamChanged }: NoTeamProps) {
  const [name, setName] = useState('')
  const [code, setCode] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  // 만들기·들어가기의 답을 처리한다. 409(이미 팀에 있음)는 다른 화면에서 팀에 들어간 경우라 내 팀을 다시 받아 온다
  function handle(result: ApiResult<{ team: Team }>) {
    if (result.ok && result.data !== null) {
      onJoined(result.data.team)
    } else if (result.status === 409 && result.code !== ACCOUNT_CHANGED) {
      onTeamChanged(result.message)
    } else {
      setError(result.message)
    }
  }

  async function create(event: { preventDefault: () => void }) {
    event.preventDefault()
    setBusy(true)
    setError('')
    const result = await api<{ team: Team }>('POST', '/api/teams', { name })
    setBusy(false)
    handle(result)
  }

  async function join(event: { preventDefault: () => void }) {
    event.preventDefault()
    setBusy(true)
    setError('')
    const result = await api<{ team: Team }>('POST', '/api/teams/join', { inviteCode: code })
    setBusy(false)
    handle(result)
  }

  return (
    <>
      <div className="page-head">
        <h1>팀</h1>
      </div>
      <p className="sub">팀을 만들면 초대 코드가 생겨요. 코드를 받은 친구가 들어오면 서로의 달력을 같이 볼 수 있어요.</p>
      {/* 들어가기 전에 무엇이 보이는지 분명히 알려 준다 (지난 일정도 보인다) */}
      <p className="notice-box on-page">{SHARING_NOTICE}</p>
      {notice !== '' && (
        <p className="error" role="alert">
          {notice}
        </p>
      )}

      {error !== '' && (
        <p className="error" role="alert">
          {error}
        </p>
      )}

      <div className="team-forms">
        <form className="panel" onSubmit={create} noValidate>
          <h2>새 팀 만들기</h2>
          <label>
            팀 이름 (20자 이하)
            <input type="text" value={name} maxLength={20} onChange={(event) => setName(event.target.value)} />
          </label>
          <button type="submit" className="btn-primary" disabled={busy}>
            만들기
          </button>
        </form>

        <form className="panel" onSubmit={join} noValidate>
          <h2>초대 코드로 들어가기</h2>
          <label>
            초대 코드 (6자리)
            <input
              type="text"
              value={code}
              maxLength={10}
              autoCapitalize="characters"
              autoComplete="off"
              onChange={(event) => setCode(event.target.value)}
            />
          </label>
          <button type="submit" className="btn-primary" disabled={busy}>
            들어가기
          </button>
        </form>
      </div>
    </>
  )
}

// 초대 코드와 복사 버튼
function InviteCode({ code }: { code: string }) {
  const [copied, setCopied] = useState(false)

  async function copy() {
    try {
      await navigator.clipboard.writeText(code)
      setCopied(true)
    } catch {
      setCopied(false)
    }
  }

  return (
    <div className="invite">
      <span className="sub small">초대 코드</span>
      <span className="invite-code">{code}</span>
      <button type="button" className="btn-secondary" onClick={copy}>
        {copied ? '복사했어요' : '복사'}
      </button>
    </div>
  )
}

// 팀 캘린더: 날짜 칸마다 팀원들의 라벨, 고른 날짜의 팀원별 라벨과 일정
type TeamCalendarProps = {
  team: Team
  meId: number // 로그인한 회원 번호
  onMembers: (members: Member[]) => void // 받아 온 팀원 목록을 알려 준다
  onTeamChanged: (message: string) => void // 서버가 다른 팀의 달력을 줬을 때 (다른 화면에서 팀이 바뀜)
}

function TeamCalendar({ team, meId, onMembers, onTeamChanged }: TeamCalendarProps) {
  const today = todayKey()
  const [year, setYear] = useState(() => Number(today.slice(0, 4)))
  const [month, setMonth] = useState(() => Number(today.slice(5, 7)) - 1)
  const [selected, setSelected] = useState(today)
  const [data, setData] = useState<TeamMonth | null>(null)
  const [loadError, setLoadError] = useState('')

  // 보고 있는 달이 바뀌면 팀 캘린더를 다시 받아 온다
  useEffect(() => {
    let cancelled = false
    async function load() {
      setData(null)
      setLoadError('')
      const result = await api<TeamMonth>('GET', `/api/teams/calendar?month=${monthKey(year, month)}`)
      if (cancelled) {
        return
      }
      if (result.ok && result.data !== null) {
        // 서버는 지금 내 팀의 달력을 준다. 그 팀이 이 화면이 보여 주던 팀과 다르면 (다른 화면에서 팀을 바꿈)
        // 다른 팀의 달력을 이 팀 이름 아래에 그리지 않고, 내 팀을 다시 받아 온다
        if (result.data.teamId !== team.id) {
          onTeamChanged('팀 정보가 바뀌었습니다. 지금 들어가 있는 팀을 다시 불러왔어요.')
          return
        }
        setData(result.data)
        onMembers(result.data.members.map((m) => ({ id: m.userId, nickname: m.nickname })))
      } else if (result.status === 404) {
        // 404 = 지금은 팀이 없다 (다른 화면에서 팀을 나갔거나, 마지막 사람이 나가 팀이 지워짐)
        onTeamChanged('팀 정보가 바뀌었습니다. 지금은 들어가 있는 팀이 없어요.')
      } else {
        setLoadError(result.message)
      }
    }
    load()
    return () => {
      cancelled = true
    }
    // onMembers, onTeamChanged 는 TeamPage 가 useCallback 으로 한 번만 만들어 넘기므로, 여기에 넣어도 달이나 팀이 바뀔 때만 다시 받아 온다
  }, [year, month, team.id, onMembers, onTeamChanged])

  function showMonth(nextYear: number, nextMonth: number) {
    setYear(nextYear)
    setMonth(nextMonth)
    const key = monthKey(nextYear, nextMonth)
    setSelected(today.startsWith(key) ? today : `${key}-01`)
  }

  // 한 팀원의 그 날짜 라벨 (없으면 undefined)
  function labelOn(member: MemberMonth, key: string) {
    const dayLabel = member.dayLabels.find((d) => d.date === key)
    return dayLabel ? member.labels.find((l) => l.id === dayLabel.labelId) : undefined
  }

  return (
    <>
      <MonthNav year={year} month={month} onChange={showMonth} title={team.name} />

      {loadError !== '' && (
        <p className="error" role="alert">
          {loadError}
        </p>
      )}
      {data === null && loadError === '' && <p className="sub">불러오는 중...</p>}

      {data !== null && (
        <div className="calendar-layout">
          <section aria-label="팀 달력">
            <MonthGrid
              year={year}
              month={month}
              selected={selected}
              today={today}
              onSelect={setSelected}
              describe={(key) => {
                const names = data.members
                  .map((member) => {
                    const label = labelOn(member, key)
                    return label ? `${member.nickname} ${label.name}` : null
                  })
                  .filter((text) => text !== null)
                return `${koreanDate(key)}${names.length > 0 ? `, ${names.join(', ')}` : ''}`
              }}
              renderCell={(key) => {
                const tags = data.members
                  .map((member) => ({ member, label: labelOn(member, key) }))
                  .filter((item) => item.label !== undefined)
                const hasSchedule = data.members.some((member) => member.schedules.some((s) => s.date === key))
                return (
                  <>
                    {tags.slice(0, MAX_TAGS).map(({ member, label }) => {
                      const color = colorOf(label!.color)
                      return (
                        <span
                          key={member.userId}
                          className="tag small"
                          style={{ background: color.bg, color: color.fg }}
                          title={`${member.nickname}: ${label!.name}`}
                        >
                          {/* 넓은 화면에서만 닉네임 앞 두 글자를 같이 보여 준다 (좁은 휴대폰 칸에서는 라벨만) */}
                          <span className="tag-who">{member.nickname.slice(0, 2)} </span>
                          {label!.name}
                        </span>
                      )
                    })}
                    {tags.length > MAX_TAGS && <span className="more">+{tags.length - MAX_TAGS}</span>}
                    {hasSchedule && <span className="dot" aria-hidden="true"></span>}
                  </>
                )
              }}
            />
          </section>

          <section className="panel day-panel" aria-labelledby="team-day-title">
            <h2 id="team-day-title">{koreanDate(selected)}</h2>
            <ul className="team-day">
              {data.members.map((member) => {
                const label = labelOn(member, selected)
                const color = label ? colorOf(label.color) : null
                const schedules = member.schedules.filter((s) => s.date === selected)
                return (
                  <li key={member.userId}>
                    <div className="team-day-head">
                      <span className="member-name">{member.nickname}</span>
                      {label && color ? (
                        <span className="tag inline" style={{ background: color.bg, color: color.fg }}>
                          {label.name}
                        </span>
                      ) : (
                        <span className="sub small">라벨 없음</span>
                      )}
                    </div>
                    {schedules.length > 0 && (
                      <ul className="schedule-list compact">
                        {/* 남의 "나만 보기" 일정은 번호(id)가 오지 않아서 순서로 구분한다 */}
                        {schedules.map((s, i) => (
                          <li key={s.id ?? `hidden-${i}`}>
                            <span className="time">{timeRange(s)}</span>
                            <span className={s.privateToMe && member.userId !== meId ? 'schedule-title hidden-title' : 'schedule-title'}>
                              {s.title}
                              {/* 내 "나만 보기" 일정: 나에게는 제목이 보이지만 팀원에게는 가려져 있다는 표시 */}
                              {s.privateToMe && member.userId === meId && (
                                <span className="remind">나만 보기 (팀원에게는 비공개 일정)</span>
                              )}
                            </span>
                          </li>
                        ))}
                      </ul>
                    )}
                  </li>
                )
              })}
            </ul>
          </section>
        </div>
      )}
    </>
  )
}

export default TeamPage
