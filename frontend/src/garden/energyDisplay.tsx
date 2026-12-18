import type { DaySpoonSummary } from '../ui/types/calendar'
import { getSpoonMeterTone } from '../ui/utils/calendarUtils'
import type { Range } from './garden'
import { BalanceMeter } from './BalanceMeter'

export type EnergyFor = (date: string) => {
  range: Range
  load: number
  limit: number
}

export function energyDisplay(summary: DaySpoonSummary, capacity: number, energy?: ReturnType<EnergyFor>) {
  const limit = energy?.limit ?? capacity
  const load = energy?.load ?? summary.netLoad
  const net = energy?.load ?? Math.round((summary.drain - summary.recovery) * 10) / 10
  const tone = getSpoonMeterTone(
    energy ? { ...summary, netLoad: load, isRestOnly: false } : summary,
    limit,
    energy?.range,
  )
  const bar = energy ? (
    <BalanceMeter small {...energy} />
  ) : (
    <div className={`h-full rounded-full ${tone.barGradientClass}`} style={{ width: summary.percent + '%' }} />
  )
  return { limit, load, net, tone, bar }
}
