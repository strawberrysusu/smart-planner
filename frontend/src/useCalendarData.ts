import { useEffect, useMemo, useRef, useState } from 'react'
import { applyUpdate, type MonthUpdate } from './calendarSync'
import { api, type ApiResult } from './api'
import { tr } from './i18n'
import { myTeamPath, rememberedTeam, rememberTeam, teamsIn } from './teamChoice'
import type { Meeting, MonthData, MyTeam, Team, TeamBrief, TeamMonth } from './types'
import { displayEdges, withPersonalEdge, withTeamEdge } from './ui/utils/weekEdge'

type CalendarScope = 'personal' | 'team'

type Options = {
  userId: number
  scope: CalendarScope
  month: string
  gridDates: string[] | null
  timeZone: string
  teamReloadKey: number
  reloadTeam: () => void
  onlineRetryKey: number
  showToast: (message: string) => void
  onTeamsChanged: () => void
}

type Baseline = { cursor: string; data: MonthData }

function watchMonth(month: string, cache: { current: Baseline | undefined },
  receive: (data: MonthData) => void, fail: (message: string) => void, poll = true) {
  let active = true
  let busy = false
  let delivered = false
  async function load(background: boolean) {
    if (busy || (background && document.hidden)) return
    busy = true
    const previous = cache.current?.data.month === month ? cache.current : undefined
    const cursor = previous?.cursor ?? 'start'
    const result = await api<MonthUpdate | MonthData>('GET',
      `/api/calendar?month=${month}&cursor=${encodeURIComponent(cursor)}`, undefined, { background })
    busy = false
    if (!active) return
    const update = result.data
    if (!result.ok || !update) {
      if (!background) fail(result.message)
      return
    }
    // Older servers return the original month even when a cursor is supplied.
    if (!('cursor' in update)) {
      cache.current = undefined
      receive(update)
      return
    }
    if (delivered && update.cursor === previous?.cursor) return
    delivered = true
    const data = applyUpdate(previous?.data, update)
    cache.current = { cursor: update.cursor, data }
    receive(data)
  }
  void load(false)
  if (!poll) return () => { active = false }
  const refresh = () => { void load(true) }
  const timer = window.setInterval(refresh, 30000)
  document.addEventListener('visibilitychange', refresh)
  return () => {
    active = false
    window.clearInterval(timer)
    document.removeEventListener('visibilitychange', refresh)
  }
}

// 팀원이 고친 일정도 새로고침 없이 보이도록 팀 달력도 같은 주기로 다시 읽는다. 바뀐 것이 없으면 알리지 않는다.
function watchTeamMonth(month: string, teamId: number, receive: (data: TeamMonth, background: boolean) => void,
  fail: (result: ApiResult<TeamMonth>, background: boolean) => void, start?: () => void) {
  let active = true
  let busy = false
  let shown = ''
  async function load(background: boolean) {
    if (busy || (background && document.hidden)) return
    busy = true
    if (!background) start?.()
    const result = await api<TeamMonth>('GET', `/api/teams/calendar?month=${month}&teamId=${teamId}`, undefined, { background })
    busy = false
    if (!active) return
    if (!result.ok || !result.data) {
      fail(result, background)
      return
    }
    const text = JSON.stringify(result.data)
    if (text === shown) return
    shown = text
    receive(result.data, background)
  }
  void load(false)
  const refresh = () => { void load(true) }
  const timer = window.setInterval(refresh, 30000)
  document.addEventListener('visibilitychange', refresh)
  return () => {
    active = false
    window.clearInterval(timer)
    document.removeEventListener('visibilitychange', refresh)
  }
}

export function useCalendarData({
  userId, scope, month, gridDates, timeZone, teamReloadKey, reloadTeam, onlineRetryKey, showToast, onTeamsChanged,
}: Options) {
  const mainCache = useRef<Baseline | undefined>(undefined)
  const edgeCache = useRef<Record<string, { current: Baseline | undefined }>>({})
  const [personalMonth, setPersonal] = useState<MonthData | null>(null)
  const [shared, setTeamMonth] = useState<{ team: Team; data: TeamMonth }>()
  const [team, setTeam] = useState<Team | null | undefined>(undefined)
  const [teams, setTeams] = useState<TeamBrief[]>()
  // 고른 팀의 정보가 도착할 때까지는 보던 팀을 그대로 보여 준다. 이름과 일정이 서로 다른 팀으로 섞이지 않는다.
  const picking = useRef<number | null>(null)
  const [pickKey, setPickKey] = useState(0)
  const [switching, setSwitching] = useState(false)
  const knownTeams = useRef<string | null>(null)
  // 같은 팀에서 구성원이 바뀌면 새 조회가 실패해도 이전 달력과 집계를 다시 쓰지 않는다.
  const sharedMonth = team && shared?.team === team ? shared.data : null
  const [loadError, setLoadError] = useState('')
  const [reloadKey, setReloadKey] = useState(0)
  const [neighbor, setNeighbor] = useState<{
    key: string
    mine?: Record<string, MonthData>
    shared?: Record<string, TeamMonth>
  }>()

  const edges = useMemo(() => displayEdges(gridDates, month,
    timeZone !== 'Asia/Seoul' && timeZone !== 'Asia/Tokyo'), [gridDates, month, timeZone])
  const adjacentKey = edges.map(edge => edge.month).join(',')
  // 저장할 때마다 앞뒤 달 칸이 비었다 차지 않도록, 다시 받는 동안에도 같은 화면의 자료는 계속 보여 준다.
  // 팀 구성이 바뀌면 빠진 사람의 일정이 남지 않게 버린다.
  const edgeKey = [scope, month, adjacentKey, ...(scope === 'team' ? [team?.id, teamReloadKey] : [])].join(':')
  const [accepted, setAccepted] = useState<{ team: Team; month: string; rows: Meeting[] }>()
  const personal = useMemo(() => {
    if (personalMonth?.month !== month) return null
    let mine = personalMonth
    if (neighbor?.key === edgeKey && neighbor.mine) {
      for (const edge of edges) {
        const adjacent = neighbor.mine[edge.month]
        if (adjacent) mine = withPersonalEdge(mine, adjacent, edge)
      }
    }
    return team && accepted?.team === team && accepted.month === month && accepted.rows.length ? { ...mine, meetings: accepted.rows } : mine
  }, [personalMonth, month, neighbor, edges, edgeKey, accepted, team])

  // 수락한 모임. 초대 취소나 시간 변경이 반영되도록 달력과 같은 주기로 다시 읽는다.
  useEffect(() => {
    if (scope !== 'personal' || !team) return
    const currentTeam = team
    let active = true
    let busy = false
    async function load() {
      if (busy || document.hidden) return
      busy = true
      const results = await Promise.all([month, ...adjacentKey.split(',').filter(Boolean)].map(shown =>
        api<Meeting[]>('GET', `/api/calendar/collab/meetings?month=${shown}`, undefined, { background: true })))
      busy = false
      if (!active || !results[0].ok || !Array.isArray(results[0].data)) return
      const rows = new Map(results.flatMap(result => result.ok && Array.isArray(result.data) ? result.data : []).map(row => [row.id, row]))
      setAccepted({ team: currentTeam, month, rows: [...rows.values()] })
    }
    void load()
    const refresh = () => { void load() }
    const timer = window.setInterval(refresh, 30000)
    document.addEventListener('visibilitychange', refresh)
    return () => {
      active = false
      window.clearInterval(timer)
      document.removeEventListener('visibilitychange', refresh)
    }
  }, [scope, team, month, adjacentKey, reloadKey, onlineRetryKey])
  const teamMonth = useMemo(() => {
    if (sharedMonth?.month !== month || sharedMonth.teamId !== team?.id) return null
    let merged = sharedMonth
    if (neighbor?.key === edgeKey && neighbor.shared) {
      for (const edge of edges) {
        const adjacent = neighbor.shared[edge.month]
        if (adjacent) merged = withTeamEdge(merged, adjacent, edge)
      }
    }
    return merged
  }, [sharedMonth, month, team, neighbor, edges, edgeKey])

  useEffect(() => {
    if (scope !== 'personal' || edges.length === 0) return
    let active = true
    const months = edges.map(edge => edge.month)
    const cleanups = months.map((adjacentMonth) => {
      const cache = edgeCache.current[adjacentMonth] ?? { current: undefined }
      edgeCache.current[adjacentMonth] = cache
      return watchMonth(adjacentMonth, cache, mine => {
        if (!active) return
        setNeighbor(prev => prev?.key === edgeKey
          ? { ...prev, mine: { ...prev.mine, [adjacentMonth]: mine } }
          : { key: edgeKey, mine: { [adjacentMonth]: mine } })
      }, message => showToast(tr('인접한 달의 일정을 불러오지 못했어요. {0}', message)))
    })
    return () => {
      active = false
      cleanups.forEach(cleanup => cleanup())
    }
  }, [scope, edges, edgeKey, reloadKey, onlineRetryKey, showToast])

  useEffect(() => {
    if (scope !== 'team' || !team || edges.length === 0) return
    const cleanups = edges.map(({ month: adjacentMonth }) => watchTeamMonth(adjacentMonth, team.id, data => {
      setNeighbor(prev => prev?.key === edgeKey
        ? { ...prev, shared: { ...prev.shared, [adjacentMonth]: data } }
        : { key: edgeKey, shared: { [adjacentMonth]: data } })
    }, (result, background) => {
      // 팀에서 빠졌다는 404는 이달 달력 요청이 팀을 다시 읽어 알린다.
      if (!background && result.status !== 404) showToast(tr('인접한 달의 일정을 불러오지 못했어요. {0}', result.message))
    }))
    return () => cleanups.forEach(cleanup => cleanup())
  }, [scope, team, edges, edgeKey, reloadKey, onlineRetryKey, showToast])

  // 내가 팀을 드나들지 않았는데 팀을 다시 읽을 때 늘린다. 다시 연결됐을 때처럼 통신에 실패해도 보던 팀을 비우지 않는다.
  const [refreshKey, setRefreshKey] = useState(0)
  const retryKey = onlineRetryKey + refreshKey
  const teamRetryKey = useRef(retryKey)
  useEffect(() => {
    let cancelled = false
    const reconnected = teamRetryKey.current !== retryKey
    teamRetryKey.current = retryKey
    async function load() {
      const wanted = picking.current ?? rememberedTeam(userId)
      const result = await api<MyTeam>('GET', myTeamPath(wanted))
      if (cancelled) return
      const picked = picking.current !== null
      picking.current = null
      setSwitching(false)
      if (result.ok && result.data !== null) {
        const next = result.data.team
        const all = teamsIn(result.data)
        // 다시 읽은 팀이 그대로면 보던 팀을 유지한다. 새 팀으로 바꾸면 달력을 비웠다가 한 번 더 읽는다.
        setTeam(prev => reconnected && prev && JSON.stringify(prev) === JSON.stringify(next) ? prev : next)
        setTeams(all)
        rememberTeam(userId, next?.id ?? null)
        if (next && wanted !== null && next.id !== wanted) showToast(tr('들어가 있지 않은 팀이라 \'{0}\' 팀을 보여 드려요.', next.name))
        const ids = all.map(item => item.id).sort((a, b) => a - b).join()
        if (knownTeams.current !== null && knownTeams.current !== ids) {
          // 팀에 들어가거나 나가면 일정과 할 일 목록이 보이는 팀도 서버에서 바뀐다.
          setReloadKey(n => n + 1)
          onTeamsChanged()
        }
        knownTeams.current = ids
      } else if (picked) {
        showToast(tr('팀을 바꾸지 못했어요. {0}', result.message))
      } else {
        // 다시 연결된 직후의 통신 실패는 팀이 없다는 뜻이 아니다. 비우면 쓰던 팀 메모까지 사라진다.
        const unreachable = result.status === 0 || result.status >= 500
        setTeam(prev => reconnected && unreachable && prev ? prev : null)
      }
    }
    void load()
    return () => {
      cancelled = true
    }
  }, [userId, teamReloadKey, retryKey, pickKey, showToast, onTeamsChanged])

  const selectTeam = (id: number) => {
    if (!team || id === (picking.current ?? team.id)) return
    picking.current = id === team.id ? null : id
    setSwitching(picking.current !== null)
    setPickKey(n => n + 1)
  }

  useEffect(() => {
    // 팀 응답에는 공유된 라벨만 있다. 새 일정에 쓸 내 라벨과 날짜별 기본값은 해당 월에 한 번만 읽는다.
    if (scope === 'team') {
      return watchMonth(month, mainCache, setPersonal,
        () => showToast(tr('라벨을 확인하지 못했어요. 새로고침한 뒤 다시 확인해 주세요.')), false)
    }
    return watchMonth(month, mainCache, data => {
      setPersonal(data)
      setLoadError('')
    }, setLoadError)
  }, [scope, month, reloadKey, onlineRetryKey, showToast])

  useEffect(() => {
    if (scope !== 'team' || !team) return
    return watchTeamMonth(month, team.id, (data, background) => {
      setTeamMonth({ team, data })
      setLoadError('')
      // 새 팀원의 일정은 팀원 목록에 없으면 걸러진다. 뒤에서 읽었을 때만 팀을 다시 읽어 되풀이되지 않게 한다.
      if (background && data.members.map(member => member.userId).join() !== team.members.map(member => member.id).join()) setRefreshKey(n => n + 1)
    }, (result, background) => {
      if (!background) setLoadError(result.message)
      if (result.status === 404) reloadTeam()
    }, () => setLoadError(''))
  }, [scope, month, reloadKey, team, onlineRetryKey, reloadTeam])

  // 다른 기기에서 새 팀에 들어갔으면 일정에 모르는 팀 번호가 온다. 팀 목록을 한 번 다시 읽는다.
  const askedTeams = useRef('')
  useEffect(() => {
    if (!teams || !personalMonth?.schedules) return
    const strange = [...new Set(personalMonth.schedules.flatMap(schedule => schedule.teamIds ?? []))]
      .filter(id => !teams.some(item => item.id === id)).sort((a, b) => a - b).join()
    if (strange && askedTeams.current !== strange) reloadTeam()
    askedTeams.current = strange
  }, [teams, personalMonth, reloadTeam])

  const reload = () => setReloadKey((n) => n + 1)
  const refreshTeam = () => setRefreshKey((n) => n + 1)

  return {
    personalMonth, setPersonal, sharedMonth, team, teams, selectTeam, switching, personal, teamMonth, edges,
    loadError, setLoadError, reload, refreshTeam, reloadKey, teamReloadKey,
  }
}
