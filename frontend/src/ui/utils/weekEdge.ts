import type { MonthData, TeamMonth, TeamSchedule } from '../../types.ts'
import { addDays } from '../../dates.ts'

// 월 조회는 해당 월에 걸친 원본을 이미 포함해요. 주간에서 비는 앞/뒤 날짜만 보충합니다.
export function weekEdge(week: string[], month: string) {
  const dates = week.filter(d => !d.startsWith(month) && d >= '1900-01-01' && d <= '2999-12-31')
  return dates.length ? { month: dates[0].slice(0, 7), first: dates[0], last: dates[dates.length - 1] } : null
}

export function displayEdge(week: string[] | null, month: string, westOfSeoul: boolean) {
  if (!westOfSeoul) return week ? weekEdge(week, month) : null
  if (week) return weekEdge([...week, addDays(week[week.length - 1], 1)], month)
  const next = addDays(month + '-01', 31).slice(0, 7) + '-01'
  return weekEdge([next], month)
}

type Edge = NonNullable<ReturnType<typeof weekEdge>>
function lastOccupied(s: TeamSchedule) {
  if (s.endDate && s.endDate > s.date) return s.endTime === '00:00' ? addDays(s.endDate, -1) : s.endDate
  return !s.endDate && s.endTime && s.endTime !== '00:00' && s.endTime < s.startTime ? addDays(s.date, 1) : s.date
}

// 익명 카드는 ID가 모두 null이에요. 제목/시각으로 합치지 않고, 본래 조회 월을 점유한 원본만 제외해요.
function extraRows<T extends TeamSchedule>(rows: T[], month: string, edge: Edge) {
  return rows.filter(s => {
    const last = lastOccupied(s)
    return s.date <= edge.last && last >= edge.first && (s.date.slice(0,7) > month || last.slice(0,7) < month)
  })
}

export function withPersonalEdge(base: MonthData, adjacent: MonthData, edge: Edge) {
  if (adjacent.month !== edge.month || base.month === adjacent.month) return base
  const ids = new Set(base.schedules.map(s => s.id))
  const extra = extraRows(adjacent.schedules, base.month, edge).filter(s => !ids.has(s.id))
  const origins = new Set(extra.map(s => s.date))
  const known = new Set(base.dayLabels.map(d => d.date))
  return { ...base, schedules: [...base.schedules, ...extra], dayLabels: [...base.dayLabels, ...adjacent.dayLabels.filter(d =>
    !known.has(d.date) && ((d.date >= edge.first && d.date <= edge.last) || origins.has(d.date)))] }
}

export function withTeamEdge(base: TeamMonth, adjacent: TeamMonth, edge: Edge) {
  if (base.teamId !== adjacent.teamId || adjacent.month !== edge.month || base.month === adjacent.month) return base
  return { ...base, members: base.members.map(member => {
    const neighbor = adjacent.members.find(m => m.userId === member.userId)
    if (!neighbor) return member
    const ids = new Set(member.schedules.map(s => s.id))
    const extra = extraRows(neighbor.schedules, base.month, edge).filter(s => s.id === null || !ids.has(s.id))
    const origins = new Set(extra.filter(s => s.id !== null).map(s => s.date))
    const days = neighbor.dayLabels.filter(d => origins.has(d.date) && !member.dayLabels.some(v => v.date === d.date))
    const labels = neighbor.labels.filter(l => (days.some(d => d.labelId === l.id) || extra.some(s => s.labelId === l.id)) && !member.labels.some(v => v.id === l.id))
    return { ...member, schedules: [...member.schedules, ...extra], dayLabels: [...member.dayLabels, ...days], labels: [...member.labels, ...labels] }
  }) }
}
