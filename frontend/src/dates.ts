// 날짜를 다루는 작은 도구들. 날짜는 "2026-12-09" 같은 글자(key)로 주고받는다

export const WEEKDAYS = ['일', '월', '화', '수', '목', '금', '토']

// 숫자를 두 자리 글자로. 9 -> "09"
function pad(n: number) {
  return String(n).padStart(2, '0')
}

// 자바스크립트 날짜를 "2026-12-09" 로
export function toKey(date: Date) {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

// 오늘 날짜 글자
export function todayKey() {
  return toKey(new Date())
}

// 달 글자. month 는 0(1월)부터 11(12월)까지. (2026, 11) -> "2026-12"
export function monthKey(year: number, month: number) {
  return `${year}-${pad(month + 1)}`
}

// "2026-12-09" -> "12월 9일 수요일"
export function koreanDate(key: string) {
  const [y, m, d] = key.split('-').map(Number)
  const date = new Date(y, m - 1, d)
  return `${m}월 ${d}일 ${WEEKDAYS[date.getDay()]}요일`
}

// "2026-12-09 13:50" -> "12월 9일 13:50"
export function shortDateTime(text: string) {
  const [date, time] = text.split(' ')
  const [, m, d] = date.split('-').map(Number)
  return `${m}월 ${d}일 ${time}`
}

// 달력에 그릴 칸 목록. 일요일부터 시작하고, 앞뒤 달의 날짜로 빈 곳을 채워 한 주(7칸) 단위로 맞춘다
export type Cell = {
  key: string
  day: number
  inMonth: boolean
}

export function buildMonthCells(year: number, month: number): Cell[] {
  const first = new Date(year, month, 1)
  const startOffset = first.getDay()
  const daysInMonth = new Date(year, month + 1, 0).getDate()
  const total = Math.ceil((startOffset + daysInMonth) / 7) * 7

  const cells: Cell[] = []
  for (let i = 0; i < total; i++) {
    const date = new Date(year, month, 1 - startOffset + i)
    cells.push({ key: toKey(date), day: date.getDate(), inMonth: date.getMonth() === month })
  }
  return cells
}

// 일정의 시간 글자. "14:00 ~ 15:30", 끝이 없으면 "14:00".
// 끝나는 시각이 시작보다 이르면 다음 날에 끝나는 일정이다 (예: "22:00 ~ 07:00 (다음 날)")
export function timeRange(schedule: { startTime: string; endTime: string | null }) {
  if (schedule.endTime === null) {
    return schedule.startTime
  }
  const nextDay = schedule.endTime < schedule.startTime ? ' (다음 날)' : ''
  return `${schedule.startTime} ~ ${schedule.endTime}${nextDay}`
}

// 일정 목록을 날짜, 시작 시각 순서로 정렬한 새 목록
export function sortByTime<T extends { date: string; startTime: string }>(list: T[]) {
  return [...list].sort((a, b) =>
    a.date === b.date ? a.startTime.localeCompare(b.startTime) : a.date.localeCompare(b.date),
  )
}
