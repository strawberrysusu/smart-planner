// 이 파일 한눈에 보기: weekStart.ts
// 설정에서 고른 "한 주 시작" 요일을 달력 계산에 쓰기 좋은 숫자와 순서로 바꿔요.
// 일요일은 0, 월요일은 1, ... 토요일은 6이에요(Date.getDay()와 같은 번호).
//
// 화면 코드에 기대지 않으므로 Node 테스트에서 그대로 쓸 수 있어요.

export type WeekStartDay = 'sunday' | 'monday' | 'tuesday' | 'wednesday' | 'thursday' | 'friday' | 'saturday'

export const WEEK_START_ORDER: WeekStartDay[] = [
  'sunday',
  'monday',
  'tuesday',
  'wednesday',
  'thursday',
  'friday',
  'saturday',
]

const WEEK_START_OFFSET: Record<WeekStartDay, number> = {
  sunday: 0,
  monday: 1,
  tuesday: 2,
  wednesday: 3,
  thursday: 4,
  friday: 5,
  saturday: 6,
}

// 잘못된 값이 들어와도 일요일(0)로 안전하게 돌아가요.
export function weekStartOffset(weekStartsOn: WeekStartDay = 'sunday'): number {
  return WEEK_START_OFFSET[weekStartsOn] ?? 0
}

// 달력의 왼쪽부터 column번째 칸이 무슨 요일인지 0~6 숫자로 돌려줘요.
export function weekColumnWeekday(column: number, weekStartsOn: WeekStartDay = 'sunday'): number {
  return (weekStartOffset(weekStartsOn) + column) % 7
}

// 일~토 순서의 목록을 고른 시작 요일에 맞춰 돌려줘요. 예를 들어 월요일이면 [월,화,수,목,금,토,일]이에요.
export function weekdayOrder<T>(labels: readonly T[], weekStartsOn: WeekStartDay = 'sunday'): T[] {
  const start = weekStartOffset(weekStartsOn)
  return [...labels.slice(start), ...labels.slice(0, start)]
}
