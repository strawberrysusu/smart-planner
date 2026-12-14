import { tr } from '../../i18n.ts'

export type Frequency = 'DAILY' | 'WEEKLY' | 'MONTHLY'
export type RepeatDraft = { frequency: Frequency; until: string; weekdays: number[] }

// 요일과 월말은 브라우저의 현지 시간대가 아닌 달력에 적은 날짜로 계산해요.
export function weekdayOf(date: string) {
  return new Date(`${date}T00:00:00Z`).getUTCDay() || 7
}

// 첫 일정은 항상 포함해요. 실제 생성 여부와 한도는 서버 RepeatRule에서 다시 확인해요.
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
