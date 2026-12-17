import { useEffect, useMemo, useState } from 'react'
import { api } from './api'
import { tr } from './i18n'
import type { MonthData, Team, TeamMonth } from './types'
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

export function useCalendarData({
  scope, month, gridDates, timeZone, teamReloadKey, reloadTeam, onlineRetryKey, showToast,
}: Options) {
  const [personalMonth, setPersonal] = useState<MonthData | null>(null)
  const [sharedMonth, setTeamMonth] = useState<TeamMonth | null>(null)
  const [team, setTeam] = useState<Team | null | undefined>(undefined)
  const [loadError, setLoadError] = useState('')
  const [reloadKey, setReloadKey] = useState(0)
  const [neighbor, setNeighbor] = useState<{ key: string; mine?: MonthData; shared?: TeamMonth }>()

  const edge = useMemo(() => displayEdge(gridDates, month,
    timeZone !== 'Asia/Seoul' && timeZone !== 'Asia/Tokyo'), [gridDates, month, timeZone])
  const adjacentMonth = edge?.month
  const edgeKey = [scope, team?.id, month, adjacentMonth, reloadKey, teamReloadKey, onlineRetryKey].join(':')
  const personal = useMemo(() => {
    if (personalMonth?.month !== month) return null
    return edge && neighbor?.key === edgeKey && neighbor.mine
      ? withPersonalEdge(personalMonth, neighbor.mine, edge) : personalMonth
  }, [personalMonth, month, neighbor, edge, edgeKey])
  const teamMonth = useMemo(() => {
    if (sharedMonth?.month !== month || sharedMonth.teamId !== team?.id) return null
    return edge && neighbor?.key === edgeKey && neighbor.shared
      ? withTeamEdge(sharedMonth, neighbor.shared, edge) : sharedMonth
  }, [sharedMonth, month, team, neighbor, edge, edgeKey])

  useEffect(() => {
    let active = true
    if (!adjacentMonth || (scope === 'team' && !team)) return
    async function loadEdge() {
      const result = scope === 'personal'
        ? await api<MonthData>('GET', '/api/calendar?month=' + adjacentMonth)
        : await api<TeamMonth>('GET', '/api/teams/calendar?month=' + adjacentMonth)
      if (!active) return
      if (!result.ok || !result.data) {
        setNeighbor(undefined)
        showToast(tr('인접한 달의 일정을 불러오지 못했어요. {0}', result.message))
        return
      }
      const data = result.data
      setNeighbor('teamId' in data ? { key: edgeKey, shared: data } : { key: edgeKey, mine: data })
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
    let cancelled = false
    async function load() {
      setLoadError('')
      const result = await api<MonthData>('GET', `/api/calendar?month=${month}`)
      if (cancelled) return
      if (result.ok && result.data !== null) {
        setPersonal(result.data)
      } else {
        setLoadError(result.message)
      }
    }
    void load()
    return () => {
      cancelled = true
    }
  }, [scope, month, reloadKey, onlineRetryKey])

  useEffect(() => {
    if (scope !== 'team' || !team) return
    let cancelled = false
    async function load() {
      setLoadError('')
      const result = await api<TeamMonth>('GET', `/api/teams/calendar?month=${month}`)
      if (cancelled) return
      if (result.ok && result.data !== null) {
        setTeamMonth(result.data)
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
    personalMonth, sharedMonth, team, personal, teamMonth, edge, adjacentMonth,
    loadError, setLoadError, reload, reloadKey, teamReloadKey,
  }
}
