import React from 'react'
import { useCalendarClock } from './useSeoulClock'
import type { DaySpoonSummary } from '../types/calendar'
import { formatMonthDay, formatSpoonCount, getSpoonMeterTone } from '../utils/calendarUtils'
import { RoulettePicture } from './RoulettePicture'
import { tr } from '../../i18n'

interface BottomCapacityDockProps {
  selectedDate: string
  summary: DaySpoonSummary
  dailyCapacity: number
  compact?: boolean
  onQuickAddRecovery: () => void
}

export function BottomCapacityDock({ selectedDate, summary, dailyCapacity, compact, onQuickAddRecovery }: BottomCapacityDockProps): React.ReactElement {
  const { date } = useCalendarClock()
  const day = formatMonthDay(selectedDate)
  const tone = getSpoonMeterTone(summary, dailyCapacity)
  const net = Math.round((summary.drain - summary.recovery) * 10) / 10
  return (
    <div className="flex flex-1 items-center justify-center gap-3 min-w-0 text-label-md">
      <span className="hidden md:inline">{date === selectedDate ? tr('오늘 · {0}', day) : day}</span>
      <span className={`font-mono tabular-nums ${tone.textClass} ${compact ? 'hidden md:inline' : ''}`} title={tone.label}>
        {net < 0 && '-'}{formatSpoonCount(Math.abs(net))} / {dailyCapacity}{tr(' 스푼')}
      </span>
      <button type="button" onClick={onQuickAddRecovery} aria-label={tr('회복 미션')} title={tr('회복 미션')}
        className="pointer-events-auto inline-flex items-center justify-center gap-1 rounded-full px-3 h-9 max-md:h-12 bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft hover:brightness-95">
        <RoulettePicture className="size-[18px] shrink-0" />
        <span className={compact ? 'hidden md:inline' : 'hidden sm:inline'}>{tr('회복 미션')}</span>
      </button>
    </div>
  )
}
