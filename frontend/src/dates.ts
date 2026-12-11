// 날짜를 다루는 작은 도구들. 날짜는 "2026-12-09" 같은 글자(key)로 주고받는다. npm test 로 확인한다 (tests/dates.test.ts, todayKorea.test.ts).
//
// "오늘"은 언제나 한국 날짜다 (서버도 한국 시간만 쓴다, config/TimeConfig.java). 예전에는 컴퓨터의 시간대로 오늘을 구해서,
// 시간대가 한국이 아닌 기기에서는 캘린더의 "오늘"과 추천의 "오늘 일정에 넣기"가 서로 다른 날을 가리켰다 (Codex 3차 11번).
// 달력 계산(칸, 요일, 하루 더하기)도 컴퓨터의 시간대를 쓰지 않으려고 UTC 로 센다 (서머타임이 있는 곳에서도 하루가 23·25시간이 되지 않는다)
// 다른 파일을 가져올 때 .ts 까지 적는다 (Node 로 테스트를 돌린다)
import { seoulToday } from './koreaTime.ts'

export const WEEKDAYS = ['일', '월', '화', '수', '목', '금', '토']

// 숫자를 두 자리 글자로. 9 -> "09"
function pad(n: number) {
  return String(n).padStart(2, '0')
}

// UTC 로 만든 날짜를 "2026-12-09" 로
function utcKey(date: Date) {
  return `${date.getUTCFullYear()}-${pad(date.getUTCMonth() + 1)}-${pad(date.getUTCDate())}`
}

// "2026-12-09" -> 그날 0시(UTC)의 날짜 값. 일(d)이 달을 넘어도(0, 32 등) 앞뒤 달로 알맞게 넘어간다
function utcDate(year: number, month: number, day: number) {
  return new Date(Date.UTC(year, month, day))
}

// 오늘 날짜 글자 (한국 날짜). now 는 테스트가 정해 둔 때를 넣을 때만 쓴다
export function todayKey(now: Date = new Date()) {
  return seoulToday(now)
}

// 달 글자. month 는 0(1월)부터 11(12월)까지. (2026, 11) -> "2026-12"
export function monthKey(year: number, month: number) {
  return `${year}-${pad(month + 1)}`
}

// 날짜 글자에 며칠을 더한(빼면 음수) 날짜 글자. ("2026-12-01", -1) -> "2026-11-30"
export function addDays(key: string, days: number) {
  const [y, m, d] = key.split('-').map(Number)
  return utcKey(utcDate(y, m - 1, d + days))
}

// "2026-12-09" -> "12월 9일 수요일"
export function koreanDate(key: string) {
  const [y, m, d] = key.split('-').map(Number)
  return `${m}월 ${d}일 ${WEEKDAYS[utcDate(y, m - 1, d).getUTCDay()]}요일`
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
  const startOffset = utcDate(year, month, 1).getUTCDay()
  const daysInMonth = utcDate(year, month + 1, 0).getUTCDate()
  const total = Math.ceil((startOffset + daysInMonth) / 7) * 7

  const cells: Cell[] = []
  for (let i = 0; i < total; i++) {
    const date = utcDate(year, month, 1 - startOffset + i)
    cells.push({ key: utcKey(date), day: date.getUTCDate(), inMonth: date.getUTCMonth() === month })
  }
  return cells
}

type TimedSchedule = { date: string; endDate?: string | null; startTime: string; endTime: string | null }

// 여러 날에 걸친 일정은 어느 날 읽더라도 시작일·종료일이 헷갈리지 않게 둘 다 표시한다.
export function timeRange(schedule: Omit<TimedSchedule, 'date'> & { date?: string }) {
  if (schedule.date && schedule.endDate && schedule.endDate > schedule.date) {
    const endTime = schedule.endTime ? ' ' + schedule.endTime : ''
    return `${schedule.date} ${schedule.startTime} ~ ${schedule.endDate}${endTime}`
  }
  if (schedule.endTime === null) {
    return schedule.startTime
  }
  const nextDay = !schedule.endDate && schedule.endTime < schedule.startTime ? ' (다음 날)' : ''
  return `${schedule.startTime} ~ ${schedule.endTime}${nextDay}`
}

// 종료일을 지정하지 않은 기존 일정만 시각으로 야간 근무를 판정한다. 0시 정각에는 다음 날에 표시하지 않는다.
export function endsNextDay(schedule: Omit<TimedSchedule, 'date'>) {
  return !schedule.endDate && schedule.endTime !== null && schedule.endTime !== '00:00' && schedule.endTime < schedule.startTime
}

export const CONTINUED_FROM = '(전날부터)'

export function continuedRange(schedule: { endTime: string | null }) {
  return `${CONTINUED_FROM} ~ ${schedule.endTime}`
}

// 시간 일정이 종료일 0시에 끝나면 그날 차지하는 시간이 없다. 종일 일정(00:00~23:59)은 종료일도 포함한다.
function lastVisibleDay(schedule: TimedSchedule) {
  if (schedule.endDate && schedule.endTime) {
    return schedule.endTime === '00:00' && schedule.endDate > schedule.date
      ? addDays(schedule.endDate, -1) : schedule.endDate
  }
  return endsNextDay(schedule) ? addDays(schedule.date, 1) : schedule.date
}

export function showsOn(schedule: TimedSchedule, day: string) {
  return schedule.date <= day && day <= lastVisibleDay(schedule)
}

export type DayEntry<T> = { schedule: T; continued: boolean }

// 날짜 순으로 정렬하면 앞선 날부터 이어지는 일정이 새 일정보다 먼저 온다. 편집에는 원본을 넘긴다.
export function schedulesOn<T extends TimedSchedule>(list: T[], day: string): DayEntry<T>[] {
  return sortByTime(list.filter((s) => showsOn(s, day))).map((schedule) => ({ schedule, continued: schedule.date < day }))
}

// 이달에 시작했거나, 이달 1일에 이미 진행 중인 일정 (시작일·종료일 모두 다른 달일 수 있다).
export function inMonthView(schedule: TimedSchedule, month: string) {
  return schedule.date.startsWith(`${month}-`) || showsOn(schedule, `${month}-01`)
}

// 일정 목록을 날짜, 시작 시각 순서로 정렬한 새 목록
export function sortByTime<T extends { date: string; startTime: string }>(list: T[]) {
  return [...list].sort((a, b) =>
    a.date === b.date ? a.startTime.localeCompare(b.startTime) : a.date.localeCompare(b.date),
  )
}
