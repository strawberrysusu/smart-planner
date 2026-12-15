import { tr } from '../../i18n.ts'

export type Frequency = 'DAILY' | 'WEEKLY' | 'MONTHLY'
export type RepeatDraft = { frequency: Frequency; until: string; weekdays: number[] }

export function weekdayOf(date: string) {
  return new Date(`${date}T00:00:00Z`).getUTCDay() || 7
}

export function previewRepeat(start: string, end: string, rule?: RepeatDraft) {
  if (!rule) return { count: 1, error: '' }
  const invalid = (error: string) => ({ count: 0, error })
  const { frequency, until, weekdays } = rule
  const first = Date.parse(start), last = Date.parse(until), span = Date.parse(end) - first
  const day = 86_400_000
  if (!Number.isFinite(first + last + span) || last <= first || last - first > 365 * day || until > '2999-12-31') {
    return invalid(tr('반복 종료일은 시작일 다음 날부터 365일 이내로 선택해 주세요.'))
  }
  const target = new Date(first).getUTCDate()
  let count = 1
  for (let t = first + day; t <= last; t += day) {
    const date = new Date(t)
    if (frequency === 'MONTHLY' && date.getUTCDate() !== target) continue
    if (frequency === 'WEEKLY' && !weekdays.includes(date.getUTCDay() || 7)) continue
    if (++count > 100) return invalid(tr('최대 100회까지 등록할 수 있어요. 반복 종료일을 앞당겨 주세요.'))
    if (t + span > Date.UTC(2999, 11, 31)) return invalid(tr('마지막 일정은 2999년 안에 끝나야 해요.'))
  }
  return count > 1 ? { count, error: '' } : invalid(tr('추가 회차가 없어요. 반복 종료일을 더 늦게 선택해 주세요.'))
}
