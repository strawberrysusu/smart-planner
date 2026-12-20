import { useEffect, useMemo, useRef, useState } from 'react'
import { applyUpdate, type MonthUpdate } from './calendarSync'
import { api } from './api'
import { tr } from './i18n'
import type { Meeting, MonthData, Team, TeamMonth } from './types'
import { displayEdge, withPersonalEdge, withTeamEdge } from './ui/utils/weekEdge'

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
  receive: (data: MonthData) => void, fail: (message: string) => void) {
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
  const edgeCache = useRef<Baseline | undefined>(undefined)
  const [personalMonth, setPersonal] = useState<MonthData | null>(null)
  const [shared, setTeamMonth] = useState<{ team: Team; data: TeamMonth }>()
  const [team, setTeam] = useState<Team | null | undefined>(undefined)
  // 같은 팀에서 구성원이 바뀌면 새 조회가 실패해도 이전 달력과 집계를 다시 쓰지 않는다.
  const sharedMonth = team && shared?.team === team ? shared.data : null
  const [loadError, setLoadError] = useState('')
  const [reloadKey, setReloadKey] = useState(0)
  const [neighbor, setNeighbor] = useState<{ key: string; mine?: MonthData; shared?: TeamMonth }>()

  const edge = useMemo(() => displayEdge(gridDates, month,
    timeZone !== 'Asia/Seoul' && timeZone !== 'Asia/Tokyo'), [gridDates, month, timeZone])
  const adjacentMonth = edge?.month
  const edgeKey = [scope, team?.id, month, adjacentMonth, reloadKey, teamReloadKey, onlineRetryKey].join(':')
  const [accepted, setAccepted] = useState<{ team: Team; month: string; rows: Meeting[] }>()
  const personal = useMemo(() => {
    if (personalMonth?.month !== month) return null
    const mine = edge && neighbor?.key === edgeKey && neighbor.mine
      ? withPersonalEdge(personalMonth, neighbor.mine, edge) : personalMonth
    return team && accepted?.team === team && accepted.month === month && accepted.rows.length ? { ...mine, meetings: accepted.rows } : mine
  }, [personalMonth, month, neighbor, edge, edgeKey, accepted, team])

  // 수락한 모임. 초대 취소나 시간 변경이 반영되도록 달력과 같은 주기로 다시 읽는다.
  useEffect(() => {
    if (scope !== 'personal' || !team) return
    const currentTeam = team
    let active = true
    let busy = false
    async function load() {
      if (busy || document.hidden) return
      busy = true
      const result = await api<Meeting[]>('GET', `/api/calendar/collab/meetings?month=${month}`, undefined, { background: true })
      busy = false
      if (active && result.ok && Array.isArray(result.data)) setAccepted({ team: currentTeam, month, rows: result.data })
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
  }, [scope, team, month, reloadKey, onlineRetryKey])
  const teamMonth = useMemo(() => {
    if (sharedMonth?.month !== month || sharedMonth.teamId !== team?.id) return null
    return edge && neighbor?.key === edgeKey && neighbor.shared
      ? withTeamEdge(sharedMonth, neighbor.shared, edge) : sharedMonth
  }, [sharedMonth, month, team, neighbor, edge, edgeKey])

  useEffect(() => {
    let active = true
    if (!adjacentMonth || (scope === 'team' && !team)) return
    if (scope === 'personal') {
      return watchMonth(adjacentMonth, edgeCache, mine => setNeighbor({ key: edgeKey, mine }),
        message => showToast(tr('인접한 달의 일정을 불러오지 못했어요. {0}', message)))
    }
    async function loadEdge() {
      const result = await api<TeamMonth>('GET', '/api/teams/calendar?month=' + adjacentMonth)
      if (!active) return
      if (!result.ok || !result.data) {
        setNeighbor(undefined)
        showToast(tr('인접한 달의 일정을 불러오지 못했어요. {0}', result.message))
        return
      }
      const data = result.data
      setNeighbor({ key: edgeKey, shared: data })
    }
    void loadEdge()
    return () => { active = false }
  }, [scope, team, adjacentMonth, edgeKey, showToast])

  useEffect(() => {
    let cancelled = false
    async function load() {
      const result = await api<{ team: Team | null }>('GET', '/api/teams/me')
      if (cancelled) return
      if (result.ok && result.data !== null) {
        setTeam(result.data.team)
      } else {
        setTeam(null)
      }
    }
    void load()
    return () => {
      cancelled = true
    }
  }, [teamReloadKey, onlineRetryKey])

  useEffect(() => {
    if (scope !== 'personal') return
    return watchMonth(month, mainCache, data => {
      setPersonal(data)
      setLoadError('')
    }, setLoadError)
  }, [scope, month, reloadKey, onlineRetryKey])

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
    personalMonth, setPersonal, sharedMonth, team, personal, teamMonth, edge, adjacentMonth,
    loadError, setLoadError, reload, reloadKey, teamReloadKey,
  }
}
