import { ScheduleDetails } from './ui/components/InspectorDrawer'
import { useCallback, useEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { ACCOUNT_CHANGED, api, getCurrentUserId, type ApiResult } from './api'
import { monthKey, todayKey } from './dates'
import { letterLimit } from './letters'
import { myTeamPath, rememberedTeam, rememberTeam, teamsIn } from './teamChoice'
import { pendingRequest, type PendingRequest } from './requestIds'
import type { Member, MemberMonth, MyTeam, Team, TeamBrief, TeamMonth } from './types'
import { TeamMenu } from './ui/components/TeamMenu'
import { MonthView } from './ui/components/MonthView'
import { memberFromUser, noLabelCategory } from './ui/data/calendarConfig'
import { labelOn, teamCategories, teamCategoryId, teamEvents } from './ui/data/serverEvents'
import { slicesForDay } from './ui/utils/eventDay'
import type { CalendarCategoryConfig, CalendarEvent, MemberConfig } from './ui/types/calendar'
import BackLink from './ui/components/BackLink'
import { confirmDialog } from './ui/confirmDialog'
import {
  calculateDaySpoons,
  formatSliceTime,
  formatEventSchedule,
  formatMonthDay,
  formatSignedSpoons,
  formatSpoonCount,
  getCalendarLabel,
  getEventColorClasses,
  getSpoonMeterTone,
  setCalendarConfig,
} from './ui/utils/calendarUtils'
import { tr } from './i18n'

function SharingNotice({ many = false }: { many?: boolean }) {
  if (many) {
    return (
      <>
        <p className="m-0">{tr('팀원은 내 날짜 라벨과 이 팀에 보여 주기로 고른 일정을 볼 수 있어요. 일정은 제목·날짜·시간·색상·주소·회의 링크가 보여요. 일정 메모는 공유를 켠 경우에만 보여요.')}</p>
        <p className="m-0">{tr('할 일 목록과 목표도 보여 줄 팀을 따로 골라요. 할 일 메모와 보관한 할 일은 공유되지 않아요.')}</p>
        <p className="m-0">
          <strong>{tr('전에 등록한 일정·할 일 목록·목표는 새 팀에 자동으로 보이지 않아요.')}</strong>{' '}
          {tr('팀에서 나가면 그 팀에만 보이던 것은 나만 보기로 바뀌어요.')}
        </p>
      </>
    )
  }
  return (
    <>
      <p className="m-0">{tr('팀원은 내 날짜 라벨과 팀 가입 전에 등록한 공개 일정도 볼 수 있어요. 공개 일정은 제목·날짜·시간·색상·주소·회의 링크가 보여요. 일정 메모는 공유를 켠 경우에만 보여요. "나만 보기" 일정은 팀 달력에 표시되지 않아요.')}</p>
      <p className="m-0">{tr('할 일 목록과 목표는 기본적으로 비공개예요. 할 일은 목록별로 공유할 수 있어요. 목표 공유를 켜면 목표 전체가 팀원에게 보여요. 할 일 메모와 보관한 할 일은 공유되지 않아요.')}</p>
      <p className="m-0">
        <strong>{tr('팀을 바꿔도 공유 설정은 유지돼요.')}</strong>{' '}
        {tr('공유 중인 목록과 목표를 새 팀에 보여 주고 싶지 않다면 가입 전에 공유를 꺼 주세요.')}
      </p>
    </>
  )
}

const BACK_AGAIN_MS = 2000

type LoadWhy = 'first' | 'changed' | 'focus'

type LoadFailure = { message: string; why: LoadWhy; reason: string }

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

function TeamPage({
  meId,
  showHolidays = true,
  dailyCapacity = 10,
  onAddEvent,
  onTeams,
  onBack,
}: {
  meId: number
  showHolidays?: boolean
  dailyCapacity?: number
  onAddEvent: (date: string) => void
  onTeams?: (teams: TeamBrief[]) => void
  onBack?: () => void
}) {
  const [team, setTeam] = useState<Team | null | undefined>(undefined)
  const [teams, setTeams] = useState<TeamBrief[]>([])
  const [adding, setAdding] = useState<'create' | 'join' | null>(null)
  const [switching, setSwitching] = useState(false)
  const [failure, setFailure] = useState<LoadFailure | null>(null)
  const [notice, setNotice] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [infoOpen, setInfoOpen] = useState(false)
  const [membersRevision, setMembersRevision] = useState(0)
  const teamSeq = useRef(0)

  // 서버가 돌려준 팀을 화면과 기억해 둔 팀에 함께 반영한다.
  // 일정 창도 같은 목록을 바로 써야 막 들어온 팀 대신 예전 팀에 일정이 보이지 않는다.
  const receive = useCallback((data: MyTeam) => {
    const all = teamsIn(data)
    setTeam(data.team)
    setTeams(all)
    onTeams?.(all)
    rememberTeam(meId, data.team?.id ?? null)
  }, [meId, onTeams])

  const fetchTeam = useCallback(async (why: LoadWhy, reason: string) => {
    const mine = ++teamSeq.current
    const result = await api<MyTeam>('GET', myTeamPath(rememberedTeam(meId)))
    if (mine !== teamSeq.current) {
      return
    }
    if (result.ok && result.data !== null) {
      const next = result.data.team
      receive(result.data)
      setFailure(null)
      if (why === 'changed') {
        setNotice(`${reason} ${next === null ? tr('지금은 들어가 있는 팀이 없어요.') : tr('지금 들어가 있는 팀({0})을 다시 불러왔어요.', next.name)}`)
      } else if (why === 'focus' && next !== null) {
        setNotice(tr('다른 화면에서 팀에 들어가 있어서 그 팀({0})을 불러왔어요.', next.name))
      }
    } else if (why !== 'focus') {
      setFailure({ message: result.message, why, reason })
    }
  }, [meId, receive])

  const reloadTeam = useCallback(
    (why: LoadWhy, reason: string) => {
      setTeam(undefined)
      setFailure(null)
      setNotice('')
      setError('')
      setSwitching(false)
      void fetchTeam(why, reason)
    },
    [fetchTeam],
  )

  const teamChanged = useCallback(
    (reason: string) => {
      reloadTeam('changed', reason)
    },
    [reloadTeam],
  )

  const applyTeam = useCallback((next: MyTeam) => {
    teamSeq.current += 1
    receive(next)
    setSwitching(false)
    setAdding(null)
    setFailure(null)
    setNotice('')
    setError('')
  }, [receive])

  // 새 팀의 정보가 올 때까지 보던 팀을 그대로 둔다. 연달아 누르면 마지막에 고른 팀만 남는다.
  async function switchTeam(id: number) {
    setError('')
    const mine = ++teamSeq.current
    if (id === team?.id) {
      setSwitching(false)
      return
    }
    setSwitching(true)
    const result = await api<MyTeam>('GET', myTeamPath(id))
    if (mine !== teamSeq.current) {
      return
    }
    setSwitching(false)
    if (!result.ok || result.data === null) {
      setNotice(tr('팀을 바꾸지 못했어요. {0}', result.message))
      return
    }
    applyTeam(result.data)
    if (result.data.team && result.data.team.id !== id) {
      setNotice(tr('들어가 있지 않은 팀이라 \'{0}\' 팀을 보여 드려요.', result.data.team.name))
    }
  }

  useEffect(() => {
    const seq = teamSeq
    const mine = ++seq.current
    async function load() {
      const result = await api<MyTeam>('GET', myTeamPath(rememberedTeam(meId)))
      if (mine !== seq.current) {
        return
      }
      if (result.ok && result.data !== null) {
        receive(result.data)
      } else {
        setFailure({ message: result.message, why: 'first', reason: '' })
      }
    }
    load()
    return () => {
      seq.current += 1
    }
  }, [meId, receive])

  useWhenBack(() => {
    if (failure !== null) {
      reloadTeam(failure.why, failure.reason)
    } else if (team === null) {
      void fetchTeam('focus', '')
    }
  }, team === null || failure !== null)

  const updateMembers = useCallback((members: Member[]) => {
    setTeam((prev) => (prev ? { ...prev, members } : prev))
  }, [])

  async function toggleInfo() {
    setInfoOpen(!infoOpen)
    setError('')
    if (infoOpen) {
      return
    }
    const mine = teamSeq.current
    const result = await api<MyTeam>('GET', myTeamPath(team?.id))
    if (mine !== teamSeq.current || !result.ok || result.data === null) {
      return
    }
    const next = result.data.team
    if (next === null || next.id !== team?.id) {
      teamChanged(tr('팀 정보가 바뀌었어요.'))
      return
    }
    if (next.members.map((m) => m.id).join() !== team.members.map((m) => m.id).join()) {
      setMembersRevision((n) => n + 1)
    }
    receive(result.data)
  }

  async function manage(path: string, body: { teamId: number; userId?: number }, message: string, confirmLabel: string) {
    // 확인 창이 떠 있는 동안 다른 탭에서 계정이 바뀌면 새 계정에 적용하지 않는다.
    const askedBy = getCurrentUserId()
    const confirmed = await confirmDialog({ message, confirmLabel, cancelLabel: tr('취소'), danger: true })
    if (!confirmed || getCurrentUserId() !== askedBy) {
      return
    }
    setBusy(true)
    setError('')
    const result = await api<MyTeam>('POST', path, body)
    setBusy(false)
    if (result.ok && result.data !== null) {
      applyTeam({ team: result.data.team, teams: result.data.teams ?? teams })
      if (body.userId !== undefined) {
        setMembersRevision((n) => n + 1)
      }
    } else if (result.status === 409 && result.code !== ACCOUNT_CHANGED) {
      teamChanged(tr('팀 정보가 바뀌었어요.'))
    } else {
      setError(result.message)
    }
  }

  async function leave({ id: teamId, name }: Team) {
    const others = teams.length > 1
    const askedBy = getCurrentUserId()
    const confirmed = await confirmDialog({
      message: others
        ? tr('\'{0}\' 팀에서 나갈까요? 마지막 한 명이 나가면 팀이 없어져요. 이 팀에만 보이던 일정·할 일 목록·목표는 나만 보기로 바뀌어요.', name)
        : tr('팀에서 나갈까요? 마지막 한 명이 나가면 팀이 없어져요.'),
      confirmLabel: tr('팀에서 나가기'),
      cancelLabel: tr('취소'),
      danger: true,
    })
    if (!confirmed || getCurrentUserId() !== askedBy) {
      return
    }
    setBusy(true)
    setError('')
    const result = await api<null>('POST', '/api/teams/leave', { teamId })
    setBusy(false)
    if (result.ok && others) {
      rememberTeam(meId, null)
      reloadTeam('first', '')
    } else if (result.ok) {
      applyTeam({ team: null })
    } else if (result.status === 409 && result.code !== ACCOUNT_CHANGED) {
      teamChanged(tr('팀 정보가 바뀌었어요.'))
    } else {
      setError(result.message)
    }
  }

  const noticeBox =
    notice === '' ? null : (
      <div className="account-banner" role="status">
        <p>{notice}</p>
        <button type="button" className="text-button" onClick={() => setNotice('')}>
          {tr('닫기')}
        </button>
      </div>
    )

  if (team === undefined) {
    return (
      <>
        <div className="page-head">
          <div className="page-head-stack">
            {onBack && <BackLink onClick={onBack} label={tr('돌아가기')} />}
            <h1>{tr('팀')}</h1>
          </div>
        </div>
        {failure === null ? (
          <p className="sub">{tr('불러오는 중...')}</p>
        ) : (
          <div className="account-banner">
            <p className="error" role="alert">
              {failure.why === 'changed' ? tr('팀 정보를 다시 받아 오지 못했어요. {0}', failure.message) : failure.message}
            </p>
            <button type="button" className="text-button" onClick={() => reloadTeam(failure.why, failure.reason)}>
              {tr('다시 시도')}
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
        <NoTeam onJoined={applyTeam} onTeamChanged={teamChanged} onBack={onBack} />
      </>
    )
  }

  if (adding !== null) {
    return <NoTeam key={adding} only={adding} onJoined={applyTeam} onTeamChanged={teamChanged} onBack={() => setAdding(null)} />
  }

  // 서버도 팀원 목록의 첫 번째 사람을 방장으로 본다
  const ownerId = team.members[0]?.id
  const isOwner = ownerId === meId

  const teamMenu = (
    <TeamMenu
      teams={teams.map((item) => (item.id === team.id ? { ...item, memberCount: team.members.length } : item))}
      currentId={team.id}
      disabled={busy}
      busy={switching}
      onSelect={(id) => { void switchTeam(id) }}
      button={<>
        <span className="material-symbols-outlined shrink-0 text-[14px]" aria-hidden="true">
          groups
        </span>
        <span className="truncate">{team.name}</span>
        <span className="material-symbols-outlined shrink-0 text-[18px]" aria-hidden="true">expand_more</span>
      </>}
      buttonClass={`inline-flex min-w-0 max-w-[220px] min-h-9 items-center gap-1 pl-2.5 pr-1.5 rounded-full bg-light-surface-container dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant font-label text-label-sm text-light-on-surface dark:text-dark-on-surface transition-colors hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high ${switching ? 'opacity-60' : ''}`}
      actions={[
        { icon: 'add', label: tr('새 팀 만들기'), onClick: () => setAdding('create') },
        { icon: 'group_add', label: tr('초대 코드로 들어가기'), onClick: () => setAdding('join') },
      ]}
    />
  )

  const teamInfo = (
      <section className="panel team-info" aria-labelledby="team-info-title">
        <button
          type="button"
          className="w-full flex items-center justify-between gap-3 text-left bg-transparent border-0 p-0 cursor-pointer text-light-on-surface dark:text-dark-on-surface"
          aria-expanded={infoOpen}
          data-team-info-toggle
          onClick={() => { void toggleInfo() }}
        >
          <h2 id="team-info-title" className="font-headline text-headline-md m-0">
            {team.name}
          </h2>
          <span className="inline-flex items-center gap-1 shrink-0 font-label text-label-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
            {infoOpen ? tr('접기##팀 설정') : tr('팀 설정')}
            <span
              className={`material-symbols-outlined text-[22px] transition-transform ${infoOpen ? 'rotate-180' : ''}`}
              aria-hidden="true"
            >
              expand_more
            </span>
          </span>
        </button>
        {infoOpen && (
        <div className="team-info-body flex flex-col gap-3 w-full">
        <div className="sub small flex flex-col gap-2">
          <SharingNotice many={teams.length > 1} />
        </div>
        <InviteCode key={team.inviteCode} code={team.inviteCode} />
        {isOwner && (
          <button
            type="button"
            className="btn-secondary self-start"
            disabled={busy}
            onClick={() => {
              void manage(
                '/api/teams/invite-code',
                { teamId: team.id },
                tr('초대 코드를 새로 만들까요? 지금 코드로는 더 들어올 수 없어요.'),
                tr('새 코드 만들기'),
              )
            }}
          >
            {tr('새 코드 만들기')}
          </button>
        )}
        <h3 className="font-title text-title-sm">{tr('팀원 {0}명', team.members.length)}</h3>
        <ul className="flex flex-wrap gap-1.5 m-0 p-0 list-none">
          {team.members.map((member) => (
            <li
              key={member.id}
              className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full bg-light-surface-container dark:bg-dark-surface-container font-body text-body-sm text-light-on-surface dark:text-dark-on-surface"
            >
              <span className="inline-flex items-center justify-center w-5 h-5 rounded-full bg-light-primary-soft dark:bg-dark-primary-soft text-light-primary dark:text-dark-primary font-label text-[0.625rem]">
                {member.nickname.slice(0, 1)}
              </span>
              {member.nickname}
              {member.id === ownerId && <span className="sub small">{tr('방장')}</span>}
              {isOwner && member.id !== meId && (
                <button
                  type="button"
                  className="text-button"
                  aria-label={tr('{0} 내보내기', member.nickname)}
                  disabled={busy}
                  onClick={() => {
                    void manage(
                      '/api/teams/members/remove',
                      { teamId: team.id, userId: member.id },
                      tr('{0}님을 팀에서 내보낼까요? 다시 못 들어오게 하려면 초대 코드도 새로 만들어 주세요.', member.nickname),
                      tr('내보내기'),
                    )
                  }}
                >
                  {tr('내보내기')}
                </button>
              )}
            </li>
          ))}
        </ul>
        <div className="pt-2 border-t border-light-outline-variant dark:border-dark-outline-variant">
          <button
            type="button"
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full border border-light-error/40 text-light-error dark:text-dark-error font-label text-label-sm hover:bg-light-error-container dark:hover:bg-dark-error-container transition-colors disabled:opacity-60"
            disabled={busy}
            onClick={() => { void leave(team) }}
          >
            <span className="material-symbols-outlined text-[15px]" aria-hidden="true">
              logout
            </span>
            {tr('팀에서 나가기')}
          </button>
        </div>
        </div>
        )}
        {error !== '' && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
      </section>
  )

  return (
    <>
      {noticeBox}
      <div className="page-head">
        <div className="page-head-stack">
          {onBack && <BackLink onClick={onBack} label={tr('돌아가기')} />}
          <h1>{tr('팀')}</h1>
        </div>
      </div>
      <TeamCalendar
        key={team.id}
        team={team}
        membersRevision={membersRevision}
        meId={meId}
        showHolidays={showHolidays}
        dailyCapacity={dailyCapacity}
        onMembers={updateMembers}
        onTeamChanged={teamChanged}
        infoSlot={teamInfo}
        menuSlot={teamMenu}
        many={teams.length > 1}
        onAddEvent={onAddEvent}
      />
    </>
  )
}

type NoTeamProps = {
  only?: 'create' | 'join' // 이미 팀이 있을 때 고른 칸 하나만 보여 준다
  onJoined: (result: MyTeam) => void
  onTeamChanged: (reason: string) => void
  onBack?: () => void
}

function NoTeam({ only, onJoined, onTeamChanged, onBack }: NoTeamProps) {
  const [name, setName] = useState('')
  const [code, setCode] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  // 버튼이 꺼지기 전에 연달아 눌러도 한 번만 보낸다.
  const lock = useRef(false)
  // 응답을 받지 못해 다시 눌러도 같은 팀이 두 번 만들어지지 않는다.
  const attempt = useRef<PendingRequest<{ name: string }> | null>(null)

  function handle(result: ApiResult<MyTeam>) {
    if (result.ok && result.data !== null) {
      onJoined(result.data)
    } else if (!only && result.status === 409 && result.code !== ACCOUNT_CHANGED) {
      onTeamChanged(result.message)
    } else {
      setError(result.message)
    }
  }

  async function create(event: { preventDefault: () => void }) {
    event.preventDefault()
    if (lock.current) return
    lock.current = true
    setBusy(true)
    setError('')
    attempt.current = pendingRequest(attempt.current, { name })
    const result = await api<MyTeam>('POST', '/api/teams', { name, requestId: attempt.current.requestId })
    lock.current = false
    setBusy(false)
    handle(result)
  }

  async function join(event: { preventDefault: () => void }) {
    event.preventDefault()
    if (lock.current) return
    lock.current = true
    setBusy(true)
    setError('')
    const result = await api<MyTeam>('POST', '/api/teams/join', { inviteCode: code })
    lock.current = false
    setBusy(false)
    handle(result)
  }

  return (
    <>
      <div className="page-head">
        <div className="page-head-stack">
          {onBack && <BackLink onClick={onBack} label={only ? tr('팀으로 돌아가기') : tr('돌아가기')} />}
          <h1>{only === 'create' ? tr('새 팀 만들기') : only === 'join' ? tr('초대 코드로 들어가기') : tr('팀')}</h1>
        </div>
      </div>
      <p className="sub">{tr('팀을 만들면 초대 코드가 생겨요. 코드를 받은 친구가 들어오면 서로의 달력을 같이 볼 수 있어요.')}</p>
      <div className="notice-box on-page flex flex-col gap-2">
        <SharingNotice many={only !== undefined} />
      </div>

      {error !== '' && (
        <p className="error" role="alert">
          {error}
        </p>
      )}

      <div className="team-forms">
        {only !== 'join' && <form className="panel" onSubmit={create} noValidate>
          <h2>{tr('새 팀 만들기')}</h2>
          <label>
            {tr('팀 이름 (20자 이하)')}
            <input type="text" value={name} {...letterLimit(name, 20, setName)} />
          </label>
          <button type="submit" className="btn-primary" disabled={busy}>
            {tr('만들기')}
          </button>
        </form>}

        {only !== 'create' && <form className="panel" onSubmit={join} noValidate>
          <h2>{tr('초대 코드로 들어가기')}</h2>
          <label>
            {tr('초대 코드 (6자리)')}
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
            {tr('들어가기')}
          </button>
        </form>}
      </div>
    </>
  )
}

function InviteCode({ code }: { code: string }) {
  const [copy, setCopy] = useState<'idle' | 'copied' | 'failed'>('idle')

  async function copyCode() {
    try {
      await navigator.clipboard.writeText(code)
      setCopy('copied')
    } catch {
      setCopy('failed')
    }
  }

  return (
    <>
      <div className="flex items-center gap-2 flex-wrap">
        <span className="sub small">{tr('초대 코드')}</span>
        <span className="font-mono text-title-lg tracking-[0.18em] text-light-on-surface dark:text-dark-on-surface">
          {code}
        </span>
        <button type="button" className="btn-secondary" onClick={copyCode}>
          {copy === 'copied' ? tr('복사했어요') : tr('복사')}
        </button>
      </div>
      {copy === 'failed' && (
        <p className="error small" role="alert">
          {tr('복사하지 못했어요. 코드를 직접 적어 주세요.')}
        </p>
      )}
    </>
  )
}

type TeamCalendarProps = {
  team: Team
  membersRevision: number
  showHolidays: boolean
  dailyCapacity: number
  meId: number
  onMembers: (members: Member[]) => void
  onTeamChanged: (reason: string) => void
  infoSlot: ReactNode
  menuSlot: ReactNode
  many: boolean
  onAddEvent: (date: string) => void
}

function TeamCalendar({
  team,
  membersRevision,
  meId,
  showHolidays,
  dailyCapacity,
  onMembers,
  onTeamChanged,
  infoSlot,
  menuSlot,
  many,
  onAddEvent,
}: TeamCalendarProps) {
  const [selected, setSelected] = useState(() => todayKey())
  const year = Number(selected.slice(0, 4))
  const month = Number(selected.slice(5, 7)) - 1
  const [data, setData] = useState<{ calendar: TeamMonth; revision: number } | null>(null)
  const [loadError, setLoadError] = useState('')
  const [reloadKey, setReloadKey] = useState(0)
  const [selectedEventId, setSelectedEventId] = useState<string | null>(null)
  const viewMonth = selected.slice(0, 7)

  useEffect(() => {
    let cancelled = false
    let busy = false
    let last = ''
    async function load(background = false) {
      if (busy || (background && document.hidden)) {
        return
      }
      busy = true
      if (!background) {
        setLoadError('')
      }
      const result = await api<TeamMonth>('GET', `/api/teams/calendar?month=${viewMonth}&teamId=${team.id}`, undefined, { background })
      busy = false
      if (cancelled) {
        return
      }
      if (result.ok && result.data !== null) {
        if (result.data.teamId !== team.id) {
          onTeamChanged(tr('팀 정보가 바뀌었어요.'))
          return
        }
        if (result.data.month !== viewMonth) {
          if (!background) {
            setLoadError(tr('서버 응답을 이해하지 못했습니다. 잠시 뒤 다시 시도해 주세요.'))
          }
          return
        }
        // 바뀐 것이 없으면 다시 그리지 않는다.
        const text = JSON.stringify(result.data)
        if (text === last) {
          return
        }
        last = text
        setLoadError('')
        setData({ calendar: result.data, revision: membersRevision })
        onMembers(result.data.members.map((m) => ({ id: m.userId, nickname: m.nickname })))
      } else if (result.status === 404) {
        onTeamChanged(tr('팀 정보가 바뀌었어요.'))
      } else if (!background) {
        setLoadError(result.message)
      }
    }
    load()
    // 탭이나 창으로 돌아왔을 때는 아래 useWhenBack이 다시 읽는다.
    const timer = window.setInterval(() => load(true), 30000)
    return () => {
      cancelled = true
      window.clearInterval(timer)
    }
  }, [viewMonth, team.id, reloadKey, membersRevision, onMembers, onTeamChanged])

  useWhenBack(() => setReloadKey((n) => n + 1), true)

  function showMonth(nextYear: number, nextMonth: number) {
    const key = monthKey(nextYear, nextMonth)
    if (key === viewMonth) {
      setReloadKey((n) => n + 1)
    }
    const now = todayKey()
    setSelected(now.startsWith(key) ? now : `${key}-01`)
    setSelectedEventId(null)
  }

  // 갱신 요청이 실패해도 내보낸 팀원의 일정을 다시 표시하지 않는다.
  const shown = data?.revision === membersRevision && data.calendar.month === viewMonth ? data.calendar : null

  function labelOnMember(member: MemberMonth, key: string) {
    return labelOn(member.labels, member.dayLabels, key, 'team')
  }

  const events = useMemo<CalendarEvent[]>(() => teamEvents(shown?.members ?? []), [shown])
  const categories = useMemo<CalendarCategoryConfig[]>(
    () => [...teamCategories(shown?.members ?? []), noLabelCategory()], [shown]
  )

  const members = useMemo<MemberConfig[]>(() => {
    if (shown === null) return []
    return shown.members.map((member, index) =>
      memberFromUser({ id: member.userId, nickname: member.nickname }, index, member.userId === meId)
    )
  }, [shown, meId])

  setCalendarConfig(categories, members)

  const dayEvents = slicesForDay(events, selected)
  const daySummary = calculateDaySpoons(events, selected, dailyCapacity)
  const dayTone = getSpoonMeterTone(daySummary, dailyCapacity)
  const netStress = Math.round((daySummary.drain - daySummary.recovery) * 10) / 10
  const spoonLabel =
    netStress < 0
      ? `-${formatSpoonCount(Math.abs(netStress))}`
      : `${formatSpoonCount(daySummary.netLoad)}/${dailyCapacity}`
  const selectedEvent = selectedEventId === null ? null : (events.find((ev) => ev.id === selectedEventId) ?? null)
  const selectedEventMember = selectedEvent ? members.find((m) => selectedEvent.members?.includes(m.id)) : undefined
  const sharedMembers = (shown?.members ?? []).filter(
    (member) => (member.taskLists?.length ?? 0) > 0 || (member.goals?.length ?? 0) > 0,
  )

  const moveMonth = (delta: number) => {
    const total = year * 12 + month + delta
    showMonth(Math.floor(total / 12), total % 12)
  }

  const goToday = () => {
    const now = todayKey()
    showMonth(Number(now.slice(0, 4)), Number(now.slice(5, 7)) - 1)
  }

  const dayPanel = (
    <div className="flex flex-col gap-gutter-md p-gutter-lg">
      {selectedEvent !== null ? (
        <>
          <button
            type="button"
            onClick={() => setSelectedEventId(null)}
            className="inline-flex items-center gap-1 self-start px-2.5 py-1 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high font-label text-label-sm transition-colors"
          >
            <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
              arrow_back
            </span>
            <span>{tr('돌아가기')}</span>
          </button>

          <div className="flex flex-col gap-1">
            <h3 className="font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface text-balance">
              {selectedEvent.title}
            </h3>
            <p className="font-mono text-mono-md text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
              {formatEventSchedule(selectedEvent)}
            </p>
            <ScheduleDetails event={selectedEvent} readOnly />
          </div>

          <div className="flex flex-wrap items-center gap-1.5">
            <span className={`inline-flex items-center gap-1 px-3 py-1 rounded-full font-label text-label-sm ${getEventColorClasses(selectedEvent).badge}`}>
              <span className="material-symbols-outlined text-[15px]" aria-hidden="true">
                {selectedEvent.icon}
              </span>
              <span>
                {selectedEvent.isAllDay ? tr('종일') : tr('{0} 점', formatSignedSpoons(selectedEvent.spoons))}
              </span>
            </span>
            {selectedEventMember && (
              <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full bg-light-surface-container dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant font-label text-label-sm text-light-on-surface dark:text-dark-on-surface">
                {selectedEventMember.name}
              </span>
            )}
            {selectedEvent.privateToMe && (
              <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high font-label text-label-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                <span className="material-symbols-outlined text-[14px]" aria-hidden="true">
                  lock
                </span>
                {selectedEvent.members?.[0] === String(meId) ? tr('나만 보기') : tr('비공개 일정')}
              </span>
            )}
          </div>

          <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
            {tr('내 일정을 고치거나 지우려면 내 달력에서 열어 주세요.')}
          </p>
        </>
      ) : (
        <>
          <div>
            <p className="font-label text-label-sm tracking-wider text-light-primary dark:text-dark-primary">
              {tr('선택한 날짜')}
            </p>
            <h3 className="font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface tabular-nums">
              {formatMonthDay(selected)}
            </h3>
          </div>

          <div className="px-3 py-2 rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant flex items-center justify-between gap-2">
            <span className={`font-label text-label-sm ${dayTone.textClass}`}>{dayTone.label}</span>
            <div className="flex items-center gap-2">
              <div className="w-16 h-1.5 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high overflow-hidden">
                <div
                  className={`h-full rounded-full transition-all duration-surface-enter ${dayTone.barGradientClass}`}
                  style={{ width: `${daySummary.percent}%` }}
                />
              </div>
              <span className={`font-mono text-mono-sm tabular-nums ${dayTone.textClass}`}>{spoonLabel}</span>
            </div>
          </div>

          <div className="flex flex-col gap-1.5">
            <span className="font-label text-label-sm tracking-wider text-light-on-surface-variant dark:text-dark-on-surface-variant">
              {tr('팀 날짜 라벨')}
            </span>
            <div className="flex flex-col gap-1">
              {shown?.members.map((member) => {
                const label = labelOnMember(member, selected)
                const category = label ? categories.find((c) => c.id === teamCategoryId(label)) : undefined
                const memberConfig = members.find((m) => m.id === String(member.userId))
                return (
                  <div
                    key={member.userId}
                    className="flex items-center justify-between gap-2 px-2.5 py-1.5 rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant"
                  >
                    <span className="flex items-center gap-2 min-w-0">
                      <span
                        className={`inline-flex items-center justify-center w-6 h-6 rounded-full font-label text-label-sm shrink-0 ${memberConfig?.badgeClass ?? ''}`}
                      >
                        {memberConfig?.avatarText}
                      </span>
                      <span className="font-body text-body-sm text-light-on-surface dark:text-dark-on-surface truncate">
                        {member.nickname}
                      </span>
                    </span>
                    {label && category ? (
                      <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-light-surface-container dark:bg-dark-surface-container-high font-label text-label-sm text-light-on-surface dark:text-dark-on-surface shrink-0">
                        <span className={`w-2 h-2 rounded-sm ${category.swatchClass}`} aria-hidden="true" />
                        {category.label}
                      </span>
                    ) : (
                      <span className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant shrink-0">
                        {tr('라벨 없음')}
                      </span>
                    )}
                  </div>
                )
              })}
            </div>
          </div>

          <div className="flex flex-col gap-1.5">
            <span className="font-label text-label-sm tracking-wider text-light-on-surface-variant dark:text-dark-on-surface-variant">
              {tr('일정')}
            </span>
            <p className="m-0 font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
              {many ? tr('팀 달력은 팀원 각자가 이 팀에 보여 주기로 고른 일정을 모아 보여 줘요.')
                : tr('팀 달력은 팀원 각자의 일정을 모아 보여 줘요. 내 달력에 일정을 넣으면 팀원에게도 함께 보여요.')}
            </p>
            {dayEvents.length === 0 ? (
              <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                {tr('{0}에는 예정된 일정이 없습니다.', formatMonthDay(selected))}
              </p>
            ) : (
              <div className="flex flex-col gap-2">
                {dayEvents.map((slice) => {
                  const ev = slice.event
                  const colorClasses = getEventColorClasses(ev)
                  const memberConfig = members.find((m) => ev.members?.includes(m.id))
                  return (
                    <button
                      key={ev.id}
                      type="button"
                      onClick={() => setSelectedEventId(ev.id)}
                      className="w-full text-left p-3 rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant hover:border-light-ink/40 dark:hover:border-dark-ink/40 transition-colors flex items-start justify-between gap-2"
                    >
                      <div className="flex flex-col gap-1 min-w-0">
                        <span className={`inline-flex self-start px-2 py-0.5 rounded-full font-label text-label-sm ${colorClasses.badge}`}>
                          {getCalendarLabel(ev)}
                        </span>
                        <p className="font-title text-title-sm text-light-on-surface dark:text-dark-on-surface truncate">
                          {ev.title}
                        </p>
                        <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                          {formatSliceTime(slice)}
                        </span>
                      </div>
                      {memberConfig && (
                        <span
                          title={memberConfig.name}
                          className={`inline-flex items-center justify-center w-6 h-6 rounded-full font-label text-label-sm shrink-0 mt-0.5 ${memberConfig.badgeClass}`}
                        >
                          {memberConfig.avatarText}
                        </span>
                      )}
                    </button>
                  )
                })}
              </div>
            )}
          </div>

          {sharedMembers.length > 0 && (
            <div className="flex flex-col gap-2">
              <span className="font-label text-label-sm tracking-wider text-light-on-surface-variant dark:text-dark-on-surface-variant">
                {tr('공유된 목록과 목표')}
              </span>
              {sharedMembers.map((member) => {
                const lists = member.taskLists ?? []
                const goals = member.goals ?? []
                return (
                  <div key={member.userId} className="flex flex-col gap-2">
                    <span className="font-label text-label-sm text-light-on-surface dark:text-dark-on-surface">
                      {member.nickname}
                    </span>
                    {lists.map((list) => (
                      <div
                        key={list.id}
                        className="rounded-md border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container p-2.5 flex flex-col gap-1.5"
                      >
                        <p className="m-0 font-title text-title-sm text-light-on-surface dark:text-dark-on-surface">
                          {list.title}
                        </p>
                        {list.tasks.length === 0 ? (
                          <p className="m-0 font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                            {tr('공유된 할 일이 없어요.')}
                          </p>
                        ) : (
                          <ul className="m-0 p-0 list-none flex flex-col gap-1">
                            {list.tasks.map((task, index) => (
                              <li key={`${list.id}-${index}`} className="flex items-start gap-1.5">
                                <span className="material-symbols-outlined text-[14px] leading-5 text-light-primary dark:text-dark-primary" aria-hidden="true">
                                  {task.completed ? 'check_circle' : 'radio_button_unchecked'}
                                </span>
                                <span className={`min-w-0 flex-1 font-body text-body-sm ${
                                  task.completed
                                    ? 'line-through text-light-on-surface-variant dark:text-dark-on-surface-variant'
                                    : 'text-light-on-surface dark:text-dark-on-surface'
                                }`}>
                                  {task.title}
                                </span>
                                {task.dueDate && (
                                  <span className="shrink-0 font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                                    {formatMonthDay(task.dueDate)}
                                  </span>
                                )}
                              </li>
                            ))}
                          </ul>
                        )}
                      </div>
                    ))}
                    {goals.length > 0 && (
                      <div className="rounded-md border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container p-2.5 flex flex-col gap-1.5">
                        <p className="m-0 font-title text-title-sm text-light-on-surface dark:text-dark-on-surface">
                          {tr('공유된 목표')}
                        </p>
                        <ul className="m-0 p-0 list-none flex flex-col gap-1">
                          {goals.map((goal) => (
                            <li key={goal.id} className="flex items-start gap-1.5">
                              <span className="material-symbols-outlined text-[14px] leading-5 text-light-tertiary dark:text-dark-tertiary" aria-hidden="true">
                                {goal.done ? 'check_circle' : 'radio_button_unchecked'}
                              </span>
                              <span className={`min-w-0 flex-1 font-body text-body-sm ${
                                goal.done
                                  ? 'line-through text-light-on-surface-variant dark:text-dark-on-surface-variant'
                                  : 'text-light-on-surface dark:text-dark-on-surface'
                              }`}>
                                {goal.title}
                              </span>
                            </li>
                          ))}
                        </ul>
                      </div>
                    )}
                  </div>
                )
              })}
            </div>
          )}
        </>
      )}
    </div>
  )

  return (
    <div className="flex flex-col gap-3 md:flex-1 md:min-h-0">
      <div className="flex flex-col gap-3 md:flex-row md:items-center md:justify-between md:flex-wrap md:pr-24">
        <div className="flex items-center gap-2 min-w-0">
          <h2 className="font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface tabular-nums whitespace-nowrap">
            {tr('{0}년 {1}월', year, month + 1)}
          </h2>
          {menuSlot}
        </div>
        <div className="flex items-center gap-1 whitespace-nowrap">
          <button
            type="button"
            onClick={() => onAddEvent(selected)}
            className="inline-flex items-center gap-1 px-3 min-h-[34px] rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-sm hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover transition-colors mr-1"
          >
            <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
              add
            </span>
            {tr('내 일정 추가')}
          </button>
          <button
            type="button"
            onClick={() => moveMonth(-1)}
            aria-label={tr('이전 달')}
            className="inline-flex items-center justify-center w-9 h-9 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high transition-colors"
          >
            <span className="material-symbols-outlined text-[20px]" aria-hidden="true">
              chevron_left
            </span>
          </button>
          <button
            type="button"
            onClick={goToday}
            className="inline-flex items-center justify-center px-3 min-h-[34px] rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-sm hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover transition-colors"
          >
            {tr('오늘')}
          </button>
          <button
            type="button"
            onClick={() => moveMonth(1)}
            aria-label={tr('다음 달')}
            className="inline-flex items-center justify-center w-9 h-9 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high transition-colors"
          >
            <span className="material-symbols-outlined text-[20px]" aria-hidden="true">
              chevron_right
            </span>
          </button>
        </div>
      </div>

      {loadError !== '' && (
        <div className="flex items-center justify-between gap-2 px-3 py-2 rounded-md bg-light-error-container dark:bg-dark-error-container text-light-on-error-container dark:text-dark-on-error-container font-label text-label-sm">
          <p className="m-0" role="alert">
            {loadError}
          </p>
          <button type="button" className="underline" onClick={() => setReloadKey((n) => n + 1)}>
            {tr('다시 시도')}
          </button>
        </div>
      )}
      {shown === null && loadError === '' && (
        <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">{tr('불러오는 중...')}</p>
      )}

      {shown !== null && (
        <div className="flex flex-col md:flex-row md:flex-1 md:min-h-0 rounded-lg border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container-lowest overflow-hidden">
          <div className="flex-1 min-w-0 flex flex-col min-h-[520px] md:min-h-0">
            <MonthView
              teamMembers={members}
              showHolidays={showHolidays}
              selectedDate={selected}
              onSelectDate={(iso) => {
                setSelected(iso)
                setSelectedEventId(null)
              }}
              events={events}
              dailyCapacity={dailyCapacity}
              selectedEventId={selectedEventId}
              onSelectEvent={(ev, visibleDate) => {
                if (visibleDate) setSelected(visibleDate)
                setSelectedEventId(ev.id)
              }}
              onCreateOnDate={(iso) => onAddEvent(iso)}
              onOpenScheduleForDate={setSelected}
              flushBottom
            />
          </div>

          <aside
            aria-label={tr('선택한 날짜 팀 일정')}
            className="hidden md:flex flex-col w-[280px] lg:w-[320px] shrink-0 border-l border-light-outline-variant dark:border-dark-outline-variant overflow-y-auto bg-light-surface-container-low dark:bg-dark-surface-container-low"
          >
            {dayPanel}
            <div className="mt-auto border-t border-light-outline-variant dark:border-dark-outline-variant p-3">{infoSlot}</div>
          </aside>

          <div className="md:hidden border-t border-light-outline-variant dark:border-dark-outline-variant">
            {dayPanel}
            {infoSlot}
          </div>
        </div>
      )}
    </div>
  )
}

export default TeamPage
