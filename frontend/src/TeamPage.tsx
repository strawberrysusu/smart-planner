import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { ACCOUNT_CHANGED, api, type ApiResult } from './api'
import { addDays, continuedRange, endsNextDay, koreanDate, monthKey, schedulesOn, timeRange, todayKey } from './dates'
import { colorOf } from './labelColors'
import { letterLimit } from './letters'
import MonthGrid from './MonthGrid'
import MonthNav from './MonthNav'
import './TeamGrid.css'
import type { Member, MemberMonth, Team, TeamMonth } from './types'

// 한 칸에 보여 줄 팀원 라벨 수. 넘으면 "+2" 처럼 줄여 보여 준다
const MAX_TAGS = 3
const MAX_SUMMARIES = 2

// 팀에 들어가기 전에, 그리고 팀 화면에서 보여 주는 공유 안내
const SHARING_NOTICE =
  '팀에 들어가면 팀원이 내 라벨과 일정(제목·시간)을 볼 수 있어요. 팀에 들어가기 전에 넣은 일정도 보여요. ' +
  '보여 주고 싶지 않은 일정은 내 캘린더에서 "나만 보기"를 고르면, 팀원에게는 "비공개 일정"과 시간만 보여요.'

// 이 탭으로 돌아올 때 visibilitychange 와 focus 가 거의 같이 오는 경우가 많다. 이 시간 안에 온 두 번째 신호는 건너뛴다
const BACK_AGAIN_MS = 2000

// 내 팀을 받아 오는 까닭. first = 처음 열 때, changed = 다른 화면에서 팀이 바뀐 것을 알았을 때,
// focus = 팀이 없는 화면을 보다가 이 탭으로 돌아왔을 때 (그사이 다른 탭이나 휴대폰에서 팀에 들어갔을 수 있다)
type LoadWhy = 'first' | 'changed' | 'focus'

// 내 팀을 받아 오지 못했을 때: 보여 줄 까닭(message)과 "다시 시도"가 다시 할 일(why, reason)
type LoadFailure = { message: string; why: LoadWhy; reason: string }

// 이 탭으로 돌아오면(다른 탭을 보다 돌아옴 = visibilitychange, 다른 창을 쓰다 이 창을 누름 = focus) onBack 을 부른다.
// enabled 가 false 인 동안에는 듣지 않는다. onBack 은 그릴 때마다 새로 만들어져도 되도록 가장 최근 것을 ref 에 담아 둔다
function useWhenBack(onBack: () => void, enabled: boolean) {
  const latest = useRef(onBack)
  useEffect(() => {
    latest.current = onBack
  })
  useEffect(() => {
    if (!enabled) {
      return
    }
    let last = 0
    function handle() {
      if (document.visibilityState !== 'visible') {
        return
      }
      const now = Date.now()
      if (now - last < BACK_AGAIN_MS) {
        return
      }
      last = now
      latest.current()
    }
    document.addEventListener('visibilitychange', handle)
    window.addEventListener('focus', handle)
    return () => {
      document.removeEventListener('visibilitychange', handle)
      window.removeEventListener('focus', handle)
    }
  }, [enabled])
}

// 팀 화면. 팀이 없으면 만들기·들어가기, 있으면 초대 코드와 팀 캘린더.
// meId = 로그인한 회원 번호 (팀 캘린더에서 내 일정을 알아보려고 쓴다)
function TeamPage({ meId }: { meId: number }) {
  // 내 팀. undefined = 확인 중이거나 확인하지 못함, null = 팀 없음
  const [team, setTeam] = useState<Team | null | undefined>(undefined)
  // 내 팀을 받아 오지 못했을 때의 까닭 (null = 실패 아님). 이때는 "다시 시도" 버튼을 같이 보여 준다 (독립 리뷰 C9)
  const [failure, setFailure] = useState<LoadFailure | null>(null)
  // 다른 화면에서 팀이 바뀐 것을 알았을 때의 안내. "닫기"를 누르거나, 팀을 만들거나 들어가거나 나가면 지운다 (독립 리뷰 C6)
  const [notice, setNotice] = useState('')
  // 나가기가 실패했을 때의 안내 (팀 칸 안에 보인다)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  // 팀을 바꾸는 일(받아 오기, 만들기, 들어가기, 나가기)을 할 때마다 1 늘리는 번호.
  // 받아 오기의 답이 늦게 와도, 그사이 일어난 나가기·들어가기의 결과를 예전 답으로 덮지 않는다 (독립 리뷰 C6)
  const teamSeq = useRef(0)

  // 내 팀을 서버에서 받아 와서 보여 준다. why = 받는 까닭 (위의 LoadWhy), reason = changed 일 때 안내 앞에 붙일 까닭.
  // 받는 동안의 화면은 부르는 쪽이 정한다 (다시 받을 때는 아래 reloadTeam 이 "불러오는 중..."으로 바꾼 뒤 부른다,
  // 팀이 없는 화면에서 탭으로 돌아왔을 때는 보던 화면을 그대로 둔 채 부른다)
  const fetchTeam = useCallback(async (why: LoadWhy, reason: string) => {
    const mine = ++teamSeq.current
    const result = await api<{ team: Team | null }>('GET', '/api/teams/me')
    if (mine !== teamSeq.current) {
      // 그사이 다른 일이 팀을 바꿨거나 화면이 사라졌다. 이 답은 낡았으므로 쓰지 않는다
      return
    }
    if (result.ok && result.data !== null) {
      const next = result.data.team
      setTeam(next)
      setFailure(null)
      if (why === 'changed') {
        // 안내는 다시 받아 온 결과를 보고 만든다 (받기 전에 "다시 불러왔어요"라고 미리 말하지 않는다)
        setNotice(`${reason} ${next === null ? '지금은 들어가 있는 팀이 없어요.' : `지금 들어가 있는 팀(${next.name})을 다시 불러왔어요.`}`)
      } else if (why === 'focus' && next !== null) {
        setNotice(`다른 화면에서 팀에 들어가 있어서 그 팀(${next.name})을 불러왔어요.`)
      }
    } else if (why !== 'focus') {
      setFailure({ message: result.message, why, reason })
    }
    // focus 때 받지 못했으면 보던 화면(팀 없음)을 그대로 둔다. 다음에 돌아올 때 다시 묻는다
  }, [])

  // 낡은 팀 화면을 내리고 "불러오는 중..."을 보여 준 뒤 다시 받아 온다 (다른 화면에서 팀이 바뀜, "다시 시도").
  // 예전에는 다시 받기가 실패하면 낡은 팀 이름 아래에 "불러오는 중..."과 "다시 불러왔어요"가 함께 남았다 (독립 리뷰 C6)
  const reloadTeam = useCallback(
    (why: LoadWhy, reason: string) => {
      setTeam(undefined)
      setFailure(null)
      setNotice('')
      setError('')
      void fetchTeam(why, reason)
    },
    [fetchTeam],
  )

  // 다른 화면에서 팀이 바뀐 것을 알았을 때 (팀 캘린더가 다른 팀의 달력이나 404 를 받음, 나가기·만들기·들어가기가 409): 다시 받아 온다
  const teamChanged = useCallback(
    (reason: string) => {
      reloadTeam('changed', reason)
    },
    [reloadTeam],
  )

  // 만들기·들어가기·나가기가 성공했을 때: 서버가 돌려준 팀(나가기면 null)을 그대로 보여 주고 예전 안내는 지운다.
  // 그 전에 보낸 받아 오기의 답이 늦게 와도 이 결과를 덮지 못하게 번호를 올린다
  const applyTeam = useCallback((next: Team | null) => {
    teamSeq.current += 1
    setTeam(next)
    setFailure(null)
    setNotice('')
    setError('')
  }, [])

  // 처음 열 때 내 팀을 받아 온다 (fetchTeam 의 first 와 같은 일). 화면이 사라지면 번호를 올려서 늦게 온 답을 버린다
  useEffect(() => {
    const seq = teamSeq
    const mine = ++seq.current
    async function load() {
      const result = await api<{ team: Team | null }>('GET', '/api/teams/me')
      if (mine !== seq.current) {
        return
      }
      if (result.ok && result.data !== null) {
        setTeam(result.data.team)
      } else {
        setFailure({ message: result.message, why: 'first', reason: '' })
      }
    }
    load()
    return () => {
      seq.current += 1
    }
  }, [])

  // 팀이 없는 화면이나 불러오기에 실패한 화면을 보다가 이 탭으로 돌아오면 내 팀을 다시 물어본다.
  // 그사이 다른 탭이나 휴대폰에서 팀에 들어갔거나, 끊겼던 연결이 돌아왔을 수 있다 (독립 리뷰 C8·C9).
  // 팀이 있을 때는 팀 캘린더가 돌아올 때마다 달력을 다시 받아 오고, 그 답으로 팀이 바뀐 것도 알아챈다
  useWhenBack(() => {
    if (failure !== null) {
      reloadTeam(failure.why, failure.reason)
    } else if (team === null) {
      void fetchTeam('focus', '')
    }
  }, team === null || failure !== null)

  // 팀 캘린더가 받아 온 팀원 목록으로 내 팀의 팀원 목록을 바꾼다.
  // useCallback 으로 감싸서 TeamPage 를 다시 그려도 같은 함수가 넘어가게 한다 (그래야 팀 캘린더가 쓸데없이 다시 받아 오지 않는다)
  const updateMembers = useCallback((members: Member[]) => {
    setTeam((prev) => (prev ? { ...prev, members } : prev))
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
      applyTeam(null)
    } else if (result.status === 409 && result.code !== ACCOUNT_CHANGED) {
      // 다른 화면에서 이미 팀을 나갔거나 다른 팀에 들어갔다
      teamChanged('팀 정보가 바뀌었어요.')
    } else {
      setError(result.message)
    }
  }

  // 다른 화면에서 팀이 바뀌었을 때의 안내 띠 (모양은 App 의 계정 안내 띠 .account-banner 를 같이 쓴다)
  const noticeBox =
    notice === '' ? null : (
      <div className="account-banner" role="status">
        <p>{notice}</p>
        <button type="button" className="text-button" onClick={() => setNotice('')}>
          닫기
        </button>
      </div>
    )

  if (team === undefined) {
    // 받아 오는 중이거나 받지 못했다. 받지 못했으면 까닭과 "다시 시도"를 보여 준다 (예전에는 오류 한 줄만 남고 누를 것이 없었다)
    return (
      <>
        <div className="page-head">
          <h1>팀</h1>
        </div>
        {failure === null ? (
          <p className="sub">불러오는 중...</p>
        ) : (
          <div className="account-banner">
            <p className="error" role="alert">
              {failure.why === 'changed' ? `팀 정보를 다시 받아 오지 못했어요. ${failure.message}` : failure.message}
            </p>
            <button type="button" className="text-button" onClick={() => reloadTeam(failure.why, failure.reason)}>
              다시 시도
            </button>
          </div>
        )}
      </>
    )
  }

  if (team === null) {
    return (
      <>
        {noticeBox}
        <NoTeam onJoined={applyTeam} onTeamChanged={teamChanged} />
      </>
    )
  }

  return (
    <>
      {noticeBox}
      {/* key: 다른 팀이 되면 팀 캘린더를 새로 만든다 (예전 팀의 달력이 새 팀 이름 아래에 남지 않게) */}
      <TeamCalendar key={team.id} team={team} meId={meId} onMembers={updateMembers} onTeamChanged={teamChanged} />

      <section className="panel team-info" aria-labelledby="team-info-title">
        <h2 id="team-info-title">{team.name}</h2>
        <p className="sub small">
          팀원은 내 라벨과 일정(제목·시간)을 볼 수 있어요. 숨기고 싶은 일정은 내 캘린더에서 "나만 보기"로 바꿔 주세요.
        </p>
        {/* key: 초대 코드가 바뀌면(다른 팀) 이 칸을 새로 만들어서, 예전 팀 코드를 복사했다는 "복사했어요"가 남지 않게 한다 (독립 리뷰 C7) */}
        <InviteCode key={team.inviteCode} code={team.inviteCode} />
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
  onJoined: (team: Team) => void
  onTeamChanged: (reason: string) => void // 다른 화면에서 이미 팀에 들어간 것을 알았을 때
}

function NoTeam({ onJoined, onTeamChanged }: NoTeamProps) {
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
            <input type="text" value={name} {...letterLimit(name, 20, setName)} />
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

// 초대 코드와 복사 버튼.
// TeamPage 가 key 로 초대 코드를 주므로, 코드가 바뀌면(다른 팀) 이 칸이 새로 만들어져서 "복사했어요"가 남지 않는다
function InviteCode({ code }: { code: string }) {
  // 복사 결과. idle = 아직 안 누름, copied = 복사함, failed = 브라우저가 복사를 막음
  const [copy, setCopy] = useState<'idle' | 'copied' | 'failed'>('idle')

  async function copyCode() {
    try {
      await navigator.clipboard.writeText(code)
      setCopy('copied')
    } catch {
      // 브라우저가 클립보드를 막았거나(권한), https 가 아닌 주소라 복사 기능이 없을 때. 예전에는 아무 말도 없었다 (독립 리뷰 C7)
      setCopy('failed')
    }
  }

  return (
    <>
      <div className="invite">
        <span className="sub small">초대 코드</span>
        <span className="invite-code">{code}</span>
        <button type="button" className="btn-secondary" onClick={copyCode}>
          {copy === 'copied' ? '복사했어요' : '복사'}
        </button>
      </div>
      {copy === 'failed' && (
        <p className="error small" role="alert">
          복사하지 못했어요. 코드를 직접 적어 주세요.
        </p>
      )}
    </>
  )
}

// 팀 캘린더: 날짜 칸마다 팀원들의 라벨, 고른 날짜의 팀원별 라벨과 일정
type TeamCalendarProps = {
  team: Team
  meId: number // 로그인한 회원 번호
  onMembers: (members: Member[]) => void // 받아 온 팀원 목록을 알려 준다
  onTeamChanged: (reason: string) => void // 서버가 다른 팀의 달력이나 404 를 줬을 때 (다른 화면에서 팀이 바뀜)
}

function TeamCalendar({ team, meId, onMembers, onTeamChanged }: TeamCalendarProps) {
  const today = todayKey()
  const [year, setYear] = useState(() => Number(today.slice(0, 4)))
  const [month, setMonth] = useState(() => Number(today.slice(5, 7)) - 1)
  const [selected, setSelected] = useState(today)
  const [data, setData] = useState<TeamMonth | null>(null)
  const [loadError, setLoadError] = useState('')
  // 같은 달을 다시 받아 오고 싶을 때 1 늘린다 ("다시 시도", 이 탭으로 돌아옴, 보고 있는 달에서 "오늘")
  const [reloadKey, setReloadKey] = useState(0)
  // 지금 보고 있는 달 ("2026-12")
  const viewMonth = monthKey(year, month)

  // 보고 있는 달이 바뀌거나 다시 받아 오기를 부탁받으면 팀 캘린더를 받아 온다.
  // 같은 달을 다시 받는 동안에는 보던 달력을 그대로 두고(깜빡이지 않게), 답이 오면 바꾼다
  useEffect(() => {
    let cancelled = false
    async function load() {
      setLoadError('')
      const result = await api<TeamMonth>('GET', `/api/teams/calendar?month=${viewMonth}`)
      if (cancelled) {
        return
      }
      if (result.ok && result.data !== null) {
        // 서버는 지금 내 팀의 달력을 준다. 그 팀이 이 화면이 보여 주던 팀과 다르면 (다른 화면에서 팀을 바꿈)
        // 다른 팀의 달력을 이 팀 이름 아래에 그리지 않고, 내 팀을 다시 받아 온다
        if (result.data.teamId !== team.id) {
          onTeamChanged('팀 정보가 바뀌었어요.')
          return
        }
        setData(result.data)
        onMembers(result.data.members.map((m) => ({ id: m.userId, nickname: m.nickname })))
      } else if (result.status === 404) {
        // 404 = 지금은 팀이 없다 (다른 화면에서 팀을 나갔거나, 마지막 사람이 나가 팀이 지워짐)
        onTeamChanged('팀 정보가 바뀌었어요.')
      } else {
        setLoadError(result.message)
      }
    }
    load()
    return () => {
      cancelled = true
    }
    // onMembers, onTeamChanged 는 TeamPage 가 useCallback 으로 한 번만 만들어 넘기므로, 여기에 넣어도 달이나 팀이 바뀔 때만 다시 받아 온다
  }, [viewMonth, team.id, reloadKey, onMembers, onTeamChanged])

  // 다른 탭이나 창을 보다가 이 탭으로 돌아오면 보고 있는 달을 다시 받아 온다.
  // 그사이 팀원이 일정을 넣거나 라벨을 바꿨을 수 있다. 예전에는 메뉴를 옮기거나 새로고침해야만 보였다 (독립 리뷰 C8)
  useWhenBack(() => setReloadKey((n) => n + 1), true)

  function showMonth(nextYear: number, nextMonth: number) {
    const key = monthKey(nextYear, nextMonth)
    if (key === viewMonth) {
      // 이미 보고 있는 달에서 "오늘"을 누르면 그 달을 다시 받아 온다 (달이 그대로면 위의 불러오기가 저절로 다시 돌지 않는다)
      setReloadKey((n) => n + 1)
    } else {
      setYear(nextYear)
      setMonth(nextMonth)
    }
    // 누른 순간의 한국 날짜로 다시 계산한다. 화면을 켜 둔 채 자정을 넘기면 위의 today 는 어제 날짜일 수 있다 (Codex 3차)
    const now = todayKey()
    setSelected(now.startsWith(key) ? now : `${key}-01`)
  }

  // 보고 있는 달의 답만 그린다 (다른 달로 넘긴 직후에는 예전 달의 답이 남아 있다)
  const shown = data !== null && data.month === viewMonth ? data : null

  const detail = useRef<HTMLElement>(null)
  const summaries = useMemo(() => {
    const days = new Map<string, { member: MemberMonth; count: number }[]>()
    for (const member of shown?.members ?? []) {
      const counts = new Map<string, number>()
      function countDay(day: string) {
        counts.set(day, (counts.get(day) ?? 0) + 1)
      }
      for (const schedule of member.schedules) {
        countDay(schedule.date)
        if (endsNextDay(schedule)) countDay(addDays(schedule.date, 1))
      }
      for (const [day, count] of counts) {
        const rows = days.get(day) ?? []
        rows.push({ member, count })
        days.set(day, rows)
      }
    }
    return days
  }, [shown])

  function selectDay(key: string) {
    setSelected(key)
    requestAnimationFrame(() => {
      const panel = detail.current
      if (!panel) return
      panel.scrollTop = 0
      panel.focus({ preventScroll: true })
      panel.scrollIntoView({ block: window.matchMedia('(min-width: 1024px)').matches ? 'nearest' : 'start' })
    })
  }

  // 한 팀원의 그 날짜 라벨 (없으면 undefined)
  function labelOn(member: MemberMonth, key: string) {
    const dayLabel = member.dayLabels.find((d) => d.date === key)
    return dayLabel ? member.labels.find((l) => l.id === dayLabel.labelId) : undefined
  }

  return (
    <>
      <MonthNav year={year} month={month} onChange={showMonth} title={team.name} />

      {/* 받아 오지 못했으면 까닭과 "다시 시도". 같은 달을 다시 받다가 실패한 것이면 보던 달력은 아래에 그대로 둔다 (독립 리뷰 C9) */}
      {loadError !== '' && (
        <div className="account-banner">
          <p className="error" role="alert">
            {loadError}
          </p>
          <button type="button" className="text-button" onClick={() => setReloadKey((n) => n + 1)}>
            다시 시도
          </button>
        </div>
      )}
      {shown === null && loadError === '' && <p className="sub">불러오는 중...</p>}

      {shown !== null && (
        <div className="calendar-layout team-grid">
          <section aria-label="팀 달력">
            <MonthGrid
              year={year}
              month={month}
              selected={selected}
              today={today}
              onSelect={selectDay}
              describe={(key) => {
                const names = shown.members
                  .map((member) => {
                    const label = labelOn(member, key)
                    return label ? `${member.nickname} ${label.name}` : null
                  })
                  .filter((text) => text !== null)
                const counts = summaries.get(key)?.map(({ member, count }) => `${member.nickname}: ${count}개 일정`) ?? []
                return [koreanDate(key), ...names, ...counts].join(', ')
              }}
              renderCell={(key) => {
                const tags = shown.members
                  .map((member) => ({ member, label: labelOn(member, key) }))
                  .filter((item) => item.label !== undefined)
                const rows = summaries.get(key) ?? []
                return (
                  <>
                    {rows.slice(0, MAX_SUMMARIES).map(({ member, count }) => (
                      <span key={member.userId} className="team-count" title={`${member.nickname}: ${count}개 일정`}>
                        <span className="team-count-name">{member.nickname}</span>: {count}<span className="team-count-unit">개 일정</span>
                      </span>
                    ))}
                    {rows.length > MAX_SUMMARIES && <span className="more">+{rows.length - MAX_SUMMARIES}명</span>}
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
                  </>
                )
              }}
            />
          </section>

          <section ref={detail} tabIndex={-1} className="panel day-panel" aria-labelledby="team-day-title">
            <h2 id="team-day-title">{koreanDate(selected)}</h2>
            <ul className="team-day">
              {shown.members.map((member) => {
                const label = labelOn(member, selected)
                const color = label ? colorOf(label.color) : null
                // 고른 날짜에 보이는 일정. 전날 밤에 시작해 이날 새벽까지 이어지는 일정이 먼저 "(전날부터) ~ 07:00"으로 나온다 (독립 리뷰 E6)
                const schedules = schedulesOn(member.schedules, selected)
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
                        {schedules.map(({ schedule: s, continued }, i) => (
                          <li key={`${continued ? 'c' : 'o'}-${s.id ?? `hidden-${i}`}`} className={continued ? 'continued' : undefined}>
                            <span className="time">{s.allDay ? '종일' : continued ? continuedRange(s) : timeRange(s)}</span>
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
