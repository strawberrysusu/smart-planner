import { healthLabel, type KokedamaHealth } from '../../kokedamaHealth'
import React from 'react'
import { tr } from '../../i18n'
import type { DaySpoonSummary } from '../types/calendar'
import { KokedamaMossIcon } from './KokedamaMossIcon'

interface KokedamaTopButtonProps {
  health?: KokedamaHealth
  summary: DaySpoonSummary
  dailyCapacity: number
  onClick: () => void
}

export function KokedamaTopButton({ health, summary, dailyCapacity, onClick }: KokedamaTopButtonProps): React.ReactElement {
  const low = Math.round(dailyCapacity * 0.3)
  const high = Math.round(dailyCapacity * 0.7)
  const load = summary.netLoad
  const status = load < low ? tr('여유 있어요') : load > high ? tr('쉬어 가요') : tr('균형 잡힌 날')
  const label = [tr('이끼풀'), `${tr('적정 범위')} ${low}-${high}`, status, ...(health ? [healthLabel(health)] : [])].join(' / ')
  return (
    <button
      type="button"
      onClick={onClick}
      aria-label={label}
      title={label}
      className="inline-flex items-center justify-center size-11 md:size-9 rounded-full hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high transition-colors duration-state-change shrink-0"
    >
      <KokedamaMossIcon health={health} className="size-9" />
    </button>
  )
}
