import { useEffect, useMemo, useRef, useState } from 'react'
import { applyUpdate, type MonthUpdate } from './calendarSync'
import { api } from './api'
import { tr } from './i18n'
import type { Meeting, MonthData, Team, TeamMonth } from './types'
import { displayEdges, withPersonalEdge, withTeamEdge } from './ui/utils/weekEdge'

type CalendarScope = 'personal' | 'team'

type Options = {
  scope: CalendarScope
  month: string
  gridDates: string[] | null
  timeZone: string
  teamReloadKey: number
  reloadTeam: () => void
  onlineRetryKey: number
  showToast: (message: string) => void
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

export function useCalendarData({
  scope, month, gridDates, timeZone, teamReloadKey, reloadTeam, onlineRetryKey, showToast,
}: Options) {
  const mainCache = useRef<Baseline | undefined>(undefined)
  const edgeCache = useRef<Record<string, { current: Baseline | undefined }>>({})
  const [personalMonth, setPersonal] = useState<MonthData | null>(null)
  const [shared, setTeamMonth] = useState<{ team: Team; data: TeamMonth }>()
  const [team, setTeam] = useState<Team | null | undefined>(undefined)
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
    let active = true
    const months = edges.map(edge => edge.month)
    async function loadEdges() {
      const results = await Promise.all(months.map(async (adjacentMonth) => [
        adjacentMonth, await api<TeamMonth>('GET', '/api/teams/calendar?month=' + adjacentMonth),
      ] as const))
      if (!active) return
      const shared: Record<string, TeamMonth> = {}
      let failure = ''
      for (const [adjacentMonth, result] of results) {
        if (result.ok && result.data) shared[adjacentMonth] = result.data
        else failure = result.message
      }
      if (failure) showToast(tr('인접한 달의 일정을 불러오지 못했어요. {0}', failure))
      setNeighbor({ key: edgeKey, shared })
    }
    void loadEdges()
    return () => { active = false }
  }, [scope, team, edges, edgeKey, reloadKey, onlineRetryKey, showToast])

  const teamRetryKey = useRef(onlineRetryKey)
  useEffect(() => {
    let cancelled = false
    const reconnected = teamRetryKey.current !== onlineRetryKey
    teamRetryKey.current = onlineRetryKey
    async function load() {
      const result = await api<{ team: Team | null }>('GET', '/api/teams/me')
      if (cancelled) return
      if (result.ok && result.data !== null) {
        setTeam(result.data.team)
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
  }, [teamReloadKey, onlineRetryKey])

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
    const currentTeam = team
    let cancelled = false
    async function load() {
      setLoadError('')
      const result = await api<TeamMonth>('GET', `/api/teams/calendar?month=${month}`)
      if (cancelled) return
      if (result.ok && result.data !== null) {
        setTeamMonth({ team: currentTeam, data: result.data })
      } else {
        setLoadError(result.message)
        if (result.status === 404) reloadTeam()
      }
    }
    void load()
    return () => {
      cancelled = true
    }
  }, [scope, month, reloadKey, team, onlineRetryKey, reloadTeam])

  const reload = () => setReloadKey((n) => n + 1)

  return {
    personalMonth, setPersonal, sharedMonth, team, personal, teamMonth, edges,
    loadError, setLoadError, reload, reloadKey, teamReloadKey,
  }
}
