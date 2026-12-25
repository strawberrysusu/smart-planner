import { tr } from '../../i18n.ts'

export type Frequency = 'DAILY' | 'WEEKLY' | 'MONTHLY' | 'YEARLY' | 'CUSTOM'
export type RepeatDraft = {
  frequency: Frequency
  until?: string
  weekdays?: number[]
  interval?: number
  monthDay?: number
  dates?: string[]
  count?: number
}
export type RepeatPreview = { count: number; error: string; last: string }

const DAY = 86_400_000
const MAX_DAY = Math.floor(Date.UTC(2999, 11, 31) / DAY)

function dayOf(value: string): number | null {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return null
  const time = Date.parse(`${value}T00:00:00Z`)
  if (!Number.isFinite(time)) return null
  const day = Math.floor(time / DAY)
  return isoDay(day) === value ? day : null
}

function isoDay(day: number) {
  return new Date(day * DAY).toISOString().slice(0, 10)
}

function weekdayOfDay(day: number) {
  return new Date(day * DAY).getUTCDay() || 7
}

export function weekdayOf(date: string) {
  const day = dayOf(date)
  return day === null ? 1 : weekdayOfDay(day)
}

// 윤일이 끼면 다음 해 같은 날짜가 366일 뒤라서, 매년 반복만 그날까지 고를 수 있게 한다.
export function repeatSpan(start: string, frequency?: Frequency): number {
  const startDay = dayOf(start)
  if (frequency !== 'YEARLY' || startDay === null) return 365
  const nextYear = dayOf(String(Number(start.slice(0, 4)) + 1).padStart(4, '0') + start.slice(4))
  return nextYear === null ? 365 : Math.max(365, nextYear - startDay)
}

export function repeatUntilHint(days: number) {
  return tr('반복 종료일은 시작일 다음 날부터 {0}일 이내로 선택해 주세요.', days)
}

function matches(start: number, day: number, frequency: Frequency, interval: number, weekdays: Set<number>, monthDay: number | null) {
  const date = new Date(day * DAY)
  switch (frequency) {
    case 'DAILY':
      return (day - start) % interval === 0
    case 'WEEKLY': {
      if (!weekdays.has(weekdayOfDay(day))) return false
      const firstWeek = start - (weekdayOfDay(start) - 1)
      const otherWeek = day - (weekdayOfDay(day) - 1)
      return ((otherWeek - firstWeek) / 7) % interval === 0
    }
    case 'MONTHLY': {
      const first = new Date(start * DAY)
      const months = (date.getUTCFullYear() - first.getUTCFullYear()) * 12 + date.getUTCMonth() - first.getUTCMonth()
      return date.getUTCDate() === monthDay && months % interval === 0
    }
    case 'YEARLY': {
      const first = new Date(start * DAY)
      return date.getUTCMonth() === first.getUTCMonth() && date.getUTCDate() === first.getUTCDate()
        && (date.getUTCFullYear() - first.getUTCFullYear()) % interval === 0
    }
    default:
      return false
  }
}

export function previewRepeat(start: string, end: string, rule?: RepeatDraft): RepeatPreview {
  if (!rule) return { count: 1, error: '', last: start }
  const startDay = dayOf(start)
  const endDay = dayOf(end)
  const invalid = (error: string): RepeatPreview => ({ count: 0, error, last: '' })
  const limitDays = repeatSpan(start, rule.frequency)
  if (startDay === null || endDay === null || endDay < startDay) return invalid(repeatUntilHint(limitDays))
  const span = endDay - startDay
  const startDate = new Date(startDay * DAY)
  if (rule.frequency === 'CUSTOM') {
    const raw = rule.dates ?? []
    if (!raw.length) return invalid(tr('반복할 날짜를 하나 이상 선택해 주세요.'))
    const selected = new Set<number>()
    for (const text of raw) {
      const day = dayOf(text)
      if (day === null) return invalid(tr('직접 선택한 날짜를 확인해 주세요.'))
      if (day <= startDay || day - startDay > 365) {
        return invalid(tr('직접 선택한 날짜는 시작일 다음 날부터 365일 이내로 선택해 주세요.'))
      }
      selected.add(day)
    }
    if (selected.size > 99) return invalid(tr('최대 100회까지 등록할 수 있어요. 반복 날짜를 줄여 주세요.'))
    const sorted = [...selected].sort((a, b) => a - b)
    const last = sorted[sorted.length - 1]
    if (last + span > MAX_DAY) return invalid(tr('마지막 일정은 2999년 안에 끝나야 해요.'))
    return { count: sorted.length + 1, error: '', last: isoDay(last) }
  }

  const interval = rule.interval ?? 1
  if (!Number.isInteger(interval) || interval < 1 || interval > 100) {
    return invalid(tr('반복 간격은 1~100 사이로 입력해 주세요.'))
  }
  const weekdays = new Set((rule.weekdays ?? []).filter(day => Number.isInteger(day) && day >= 1 && day <= 7))
  if (rule.frequency === 'WEEKLY' && weekdays.size === 0) {
    return invalid(tr('매주 반복할 요일을 한 개 이상 선택해 주세요.'))
  }
  const monthDay = rule.frequency === 'MONTHLY' ? rule.monthDay ?? startDate.getUTCDate() : null
  if (monthDay !== null && (!Number.isInteger(monthDay) || monthDay < 1 || monthDay > 31)) {
    return invalid(tr('매월 반복할 날짜는 1~31일 사이로 선택해 주세요.'))
  }

  const byCount = rule.count !== undefined && rule.count !== null
  let limit: number
  let wanted = 0
  if (byCount) {
    const count = Number(rule.count)
    if (!Number.isInteger(count) || count < 2 || count > 100) {
      return invalid(tr('원본을 포함해 2~100회 사이로 선택해 주세요.'))
    }
    wanted = count
    limit = startDay + limitDays
  } else {
    const untilDay = rule.until ? dayOf(rule.until) : null
    if (untilDay === null || untilDay <= startDay || untilDay - startDay > limitDays) {
      return invalid(repeatUntilHint(limitDays))
    }
    limit = untilDay
  }

  let count = 1
  let last = startDay
  for (let day = startDay + 1; day <= limit; day++) {
    if (!matches(startDay, day, rule.frequency, interval, weekdays, monthDay)) continue
    count++
    last = day
    if (count > 100) return invalid(tr('최대 100회까지 등록할 수 있어요. 반복 종료일을 앞당겨 주세요.'))
    if (last + span > MAX_DAY) return invalid(tr('마지막 일정은 2999년 안에 끝나야 해요.'))
    if (byCount && count === wanted) return { count, error: '', last: isoDay(last) }
  }
  if (byCount) return invalid(tr('{0}일 안에 요청한 횟수를 채울 수 없어요. 간격이나 횟수를 조정해 주세요.', limitDays))
  return count > 1 ? { count, error: '', last: isoDay(last) } : invalid(tr('추가 회차가 없어요. 반복 종료일을 더 늦게 선택해 주세요.'))
}
