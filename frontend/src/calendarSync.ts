import type { DayLabel, Label, MonthData, Schedule } from './types.ts'

type Changes<T, K> = { upserts: T[]; deleted: K[]; order?: K[] | null }
export type MonthUpdate = {
  month: string
  cursor: string
  reset: boolean
  labels: Changes<Label, number>
  dayLabels: Changes<DayLabel, string>
  schedules: Changes<Schedule, number>
}

function merge<T, K>(rows: T[], changes: Changes<T, K>, key: (row: T) => K): T[] {
  if (!changes.order && !changes.deleted.length && !changes.upserts.length) return rows
  const map = new Map(rows.map(row => [key(row), row]))
  for (const id of changes.deleted) map.delete(id)
  for (const row of changes.upserts) map.set(key(row), row)
  return changes.order ? changes.order.map(id => map.get(id)!) : [...map.values()]
}

export function applyUpdate(previous: MonthData | undefined, update: MonthUpdate): MonthData {
  const base = update.reset ? undefined : previous
  return {
    month: update.month,
    labels: merge(base?.labels ?? [], update.labels, row => row.id),
    dayLabels: merge(base?.dayLabels ?? [], update.dayLabels, row => row.date),
    schedules: merge(base?.schedules ?? [], update.schedules, row => row.id),
  }
}
