import React from 'react'
import { useCalendarClock } from './useSeoulClock'
import { MossPicture } from './MossPicture'
import { StorePicture } from './StorePicture'
import type { DaySpoonSummary } from '../types/calendar'
import { formatMonthDay, formatSpoonCount, getSpoonMeterTone } from '../utils/calendarUtils'
import { tr } from '../../i18n'

interface BottomCapacityDockProps {
  selectedDate: string
  summary: DaySpoonSummary
  dailyCapacity: number
  compact?: boolean
  onQuickAddRecovery: () => void
  onOpenPanel: (panel: 'kokedama' | 'shop') => void // 양 끝의 이끼풀과 상점 바로가기
}

// 이끼풀과 상점 바로가기. 좁은 화면에서는 그림만 보여요.
const shortcut =
  'shrink-0 inline-flex items-center justify-center gap-1.5 min-w-10 h-10 max-md:h-12 px-2 sm:px-3 rounded-full bg-light-surface-container dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface whitespace-nowrap hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-highest transition-colors'

export function BottomCapacityDock({ selectedDate, summary, dailyCapacity, compact, onQuickAddRecovery, onOpenPanel }: BottomCapacityDockProps): React.ReactElement {
  const { date } = useCalendarClock()
  const day = formatMonthDay(selectedDate)
  const tone = getSpoonMeterTone(summary, dailyCapacity)
  const net = Math.round((summary.drain - summary.recovery) * 10) / 10
  return (
    <div className="flex flex-1 items-center justify-between gap-2 min-w-0 text-label-md">
      <button type="button" aria-label={tr('이끼풀')} title={tr('이끼풀')} onClick={() => onOpenPanel('kokedama')} className={shortcut}>
        <MossPicture className="size-7" />
        <span className="hidden lg:inline">{tr('이끼풀')}</span>
      </button>
      <div className="flex flex-1 items-center justify-center gap-3 min-w-0">
        <span className="hidden md:inline">{date === selectedDate ? tr('오늘 · {0}', day) : day}</span>
        <span className={`font-mono tabular-nums ${tone.textClass} ${compact ? 'hidden md:inline' : ''}`} title={tone.label}>
          {net < 0 && '-'}{formatSpoonCount(Math.abs(net))} / {dailyCapacity}{tr(' 스푼')}
        </span>
        <button type="button" onClick={onQuickAddRecovery} aria-label={tr('회복 룰렛')} title={tr('회복 룰렛')}
          className="inline-flex items-center justify-center gap-1 rounded-full px-3 h-9 max-md:h-12 bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft hover:brightness-95">
          <span className="material-symbols-outlined" aria-hidden="true">casino</span>
          <span className={compact ? 'hidden md:inline' : 'hidden sm:inline'}>{tr('회복 룰렛')}</span>
        </button>
      </div>
      <button type="button" aria-label={tr('상점')} title={tr('상점')} onClick={() => onOpenPanel('shop')} className={shortcut}>
        <StorePicture className="size-6" />
        <span className="hidden lg:inline">{tr('상점')}</span>
      </button>
    </div>
  )
}
