import { todayKey } from './dates.ts'
import { tr } from './i18n.ts'

export type DDayTone = 'overdue' | 'today' | 'soon' | 'later'

export interface DDayInfo {
  days: number
  label: string
  tone: DDayTone
  caption: string
}

export function daysBetweenIso(fromIso: string, toIso: string): number {
  const [fromYear, fromMonth, fromDay] = fromIso.split('-').map(Number)
  const [toYear, toMonth, toDay] = toIso.split('-').map(Number)
  return Math.round(
    (Date.UTC(toYear, toMonth - 1, toDay) - Date.UTC(fromYear, fromMonth - 1, fromDay)) / 86_400_000,
  )
}

export function getDDay(dueIso: string, todayIso: string = todayKey()): DDayInfo {
  const days = daysBetweenIso(todayIso, dueIso)
  if (days === 0) {
    return { days, label: 'D-DAY', tone: 'today', caption: tr('오늘 마감') }
  }
  if (days > 0) {
    return {
      days,
      label: `D-${days}`,
      tone: days <= 3 ? 'soon' : 'later',
      caption: tr('{0}일 남음', days),
    }
  }
  return { days, label: `D+${-days}`, tone: 'overdue', caption: tr('{0}일 지남', -days) }
}

export function ddayBadgeClass(tone: DDayTone): string {
  if (tone === 'overdue') {
    return 'bg-gradient-to-r from-[#8E1D18] via-[#B3261E] to-[#E4574F] text-white'
  }
  if (tone === 'today') {
    return 'bg-gradient-to-r from-[#181A1A] via-[#21455C] to-[#2B5B78] text-white'
  }
  if (tone === 'soon') {
    return 'bg-gradient-to-r from-[#E8A33D] via-[#F2C14E] to-[#F6D77A] text-[#3A2A00]'
  }
  return 'bg-gradient-to-r from-light-surface-container to-light-surface-container-high text-light-on-surface-variant dark:from-dark-surface-container dark:to-dark-surface-container-high dark:text-dark-on-surface-variant'
}

export function ddayBarClass(tone: DDayTone): string {
  if (tone === 'overdue') {
    return 'bg-gradient-to-b from-[#B3261E] to-[#E4574F]'
  }
  if (tone === 'today') {
    return 'bg-gradient-to-b from-[#181A1A] to-[#2B5B78]'
  }
  if (tone === 'soon') {
    return 'bg-gradient-to-b from-[#E8A33D] to-[#F6D77A]'
  }
  return 'bg-gradient-to-b from-light-outline-variant to-light-surface-container-high dark:from-dark-outline-variant dark:to-dark-surface-container-high'
}
