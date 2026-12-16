import { koreanDate } from './dates.ts'
import { daysBetween } from './koreaTime.ts'
import { tr } from './i18n.ts'

const NINE_HOURS = 9 * 60 * 60 * 1000
const ONE_DAY = 24 * 60 * 60 * 1000

export function msUntilNextSeoulMidnight(now: Date) {
  const sinceMidnight = (((now.getTime() + NINE_HOURS) % ONE_DAY) + ONE_DAY) % ONE_DAY
  return ONE_DAY - sinceMidnight
}

export function goalDateText(targetDate: string, today: string) {
  const year = targetDate.slice(0, 4)
  const prefix = year === today.slice(0, 4) ? '' : tr('{0}년 ', Number(year))
  return tr('{0}{1}까지', prefix, koreanDate(targetDate))
}

export function dDayText(targetDate: string, today: string) {
  const diff = daysBetween(today, targetDate)
  if (diff > 0) {
    return `D-${diff}`
  }
  if (diff === 0) {
    return 'D-day'
  }
  return tr('{0}일 지남', -diff)
}

export function dDayKind(targetDate: string, today: string): 'past' | 'today' | 'soon' | 'later' {
  const diff = daysBetween(today, targetDate)
  if (diff < 0) {
    return 'past'
  }
  if (diff === 0) {
    return 'today'
  }
  return diff <= 7 ? 'soon' : 'later'
}

export function sortGoals<T extends { id: number; targetDate: string | null; done: boolean }>(goals: T[]) {
  return [...goals].sort((a, b) => {
    if (a.done !== b.done) {
      return a.done ? 1 : -1
    }
    if (a.targetDate !== b.targetDate) {
      if (a.targetDate === null) {
        return 1
      }
      if (b.targetDate === null) {
        return -1
      }
      return a.targetDate < b.targetDate ? -1 : 1
    }
    return a.id - b.id
  })
}
