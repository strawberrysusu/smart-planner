// 이 파일 한눈에 보기: BottomCapacityDock.tsx
// 달력 아래에서 선택한 날의 부담을 스푼 단위로 보여 주고 산책을 추가할 수 있는 부분이에요.
// 예를 들어 하루 기준량이 10이고 5를 소모하고 2를 회복할 계획이라면 3 / 10과 30% 막대가 나와요.
// 합계는 PlannerApp.tsx가 ../utils/calendarUtils.ts의 calculateDaySpoons로 계산해 넘겨줘요.
// 이 파일은 그 숫자에 어울리는 색·문구·버튼을 골라요. 별도의 일정 저장 요청은 부모에게 맡겨요.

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
        {net < 0 && '-'}{formatSpoonCount(Math.abs(net))} / {dailyCapacity}{tr(' 이슬')}
      </span>
      <button type="button" onClick={onQuickAddRecovery} aria-label={tr('회복 미션')} title={tr('회복 미션')}
        className="pointer-events-auto inline-flex items-center justify-center gap-1 rounded-full px-3 h-9 max-md:h-12 bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft hover:brightness-95">
        <RoulettePicture className="size-[18px] shrink-0" />
        <span className={compact ? 'hidden md:inline' : 'hidden sm:inline'}>{tr('회복 미션')}</span>
      </button>
    </div>
  )
}
