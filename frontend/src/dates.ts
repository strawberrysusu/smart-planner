// 이 파일 한눈에 보기: dates.ts
// [무엇을 계산하나요]
// 달력에 쓰는 날짜 글자와 요일, 일정이 보일 날짜를 계산해요. 현재 PlannerApp 은 오늘과 날짜 이동에,
// 알림함은 날짜 문구에 써요. buildMonthCells 등은 기존 CalendarPage 의 월 달력에서도 사용해요.
//
// [헷갈리기 쉬운 두 가지]
// ① 화면에 적을 "오늘"은 한국 기준이에요. 날짜를 하루씩 옮길 때는 컴퓨터가 어느 나라에 있든
//    같은 칸을 구하려고 UTC(세계 기준 시각)의 자정을 계산 기준으로 써요.
// ② 날짜 글자의 12월은 "12"이지만 자바스크립트 Date 가 쓰는 월 번호는 1월이 0, 12월이 11이에요.
//
// [예로 따라가기]
// 12월 31일 22시부터 새해 첫날 06시까지의 일정은 두 날에 보여요. 00시에 끝나면 31일에만 보여요.
// 어떤 날에 보일지 궁금하면 showsOn → lastVisibleDay → endsNextDay 순으로 따라가 보세요.

// 날짜를 다루는 작은 도구들. 날짜는 "2026-12-09" 같은 글자(key)로 주고받는다. npm test 로 확인한다 (tests/dates.test.ts, todayKorea.test.ts).
//
// "오늘"은 언제나 한국 날짜다 (서버도 한국 시간만 쓴다, config/TimeConfig.java).
// 달력 계산(칸, 요일, 하루 더하기)도 컴퓨터의 시간대를 쓰지 않으려고 UTC 로 센다 (서머타임이 있는 곳에서도 하루가 23·25시간이 되지 않는다)
// 다른 파일을 가져올 때 .ts 까지 적는다 (Node 로 테스트를 돌린다)
import { seoulToday } from './koreaTime.ts'
import { weekStartOffset, type WeekStartDay } from './weekStart.ts'
import { tr, weekdayLabel } from './i18n.ts'

// 요일도 번호로 찾아요. 일요일은 0번, 토요일은 6번이에요.
export const WEEKDAYS = ['일', '월', '화', '수', '목', '금', '토']

// 한 자릿수 월·일 앞에 0을 넣어 두면 날짜끼리 글자 순서로 비교해도 앞뒤가 맞아요.
// 숫자를 두 자리 글자로. 9 -> "09"
function pad(n: number) {
  return String(n).padStart(2, '0')
}

// getUTCMonth() 결과에 1을 더해 사람이 쓰는 달을 만들고 중괄호 안 값을 글에 끼워 넣어요.
// UTC 로 만든 날짜를 "2026-12-09" 로
function utcKey(date: Date) {
  return `${date.getUTCFullYear()}-${pad(date.getUTCMonth() + 1)}-${pad(date.getUTCDate())}`
}

// Date.UTC 에는 연·월 번호·일을 각각 넣어요. 3월의 0일을 넣으면 2월의 마지막 날로 계산돼요.
// "2026-12-09" -> 그날 0시(UTC)의 날짜 값. 일(d)이 달을 넘어도(0, 32 등) 앞뒤 달로 알맞게 넘어간다
function utcDate(year: number, month: number, day: number) {
  return new Date(Date.UTC(year, month, day))
}

// now 를 건네지 않으면 new Date() 가 현재 시각을 만들고, koreaTime.ts 가 서울의 오늘을 계산해요.
// 오늘 날짜 글자 (한국 날짜). now 는 테스트가 정해 둔 때를 넣을 때만 쓴다
export function todayKey(now: Date = new Date()) {
  return seoulToday(now)
}

// monthKey 는 서버에서 한 달을 읽을 때 주소에 붙이는 연월을 만들어요.
// 달 글자. month 는 0(1월)부터 11(12월)까지. (2026, 11) -> "2026-12"
export function monthKey(year: number, month: number) {
  return `${year}-${pad(month + 1)}`
}

// 날짜 글자에 며칠을 더한(빼면 음수) 날짜 글자. ("2026-12-01", -1) -> "2026-11-30"
export function addDays(key: string, days: number) {
  // split 으로 붙임표 사이를 나누고 map(Number) 로 글자 세 조각을 숫자로 바꿔 연·월·일에 나눠 담아요.
  const [y, m, d] = key.split('-').map(Number)
  return utcKey(utcDate(y, m - 1, d + days))
}

// "2026-12-09" -> "12월 9일 수요일"
export function koreanDate(key: string) {
  const [y, m, d] = key.split('-').map(Number)
  // getUTCDay 는 요일 번호예요. weekdayLabel 이 고른 언어의 요일 글자를 찾아 줘요.
  return tr('{0}월 {1}일 {2}요일', m, d, weekdayLabel(utcDate(y, m - 1, d).getUTCDay()))
}

// "2026-12-09 13:50" -> "12월 9일 13:50"
export function shortDateTime(text: string) {
  // 공백으로 날짜와 시각을 나눠요. 아래 [, m, d] 는 연도는 건너뛰고 월과 일만 받는 문법이에요.
  const [date, time] = text.split(' ')
  const [, m, d] = date.split('-').map(Number)
  return tr('{0}월 {1}일 {2}', m, d, time)
}

// Cell 은 날짜 칸 하나의 모양이에요. key 는 전체 날짜, day 는 표시할 숫자, inMonth 는 이번 달에 속하는지예요.
// 달력에 그릴 칸 목록. 설정한 시작 요일(기본 일요일)부터 시작하고, 앞뒤 달의 날짜로 빈 곳을 채워 한 주(7칸) 단위로 맞춘다
export type Cell = {
  key: string
  day: number
  inMonth: boolean
}

// 기존 월 달력의 칸을 만들어요. 1일이 화요일이고 일요일 시작이라면 앞에 일·월 두 칸이 더 필요해요.
export function buildMonthCells(year: number, month: number, weekStartsOn: WeekStartDay = 'sunday'): Cell[] {
  const startOffset = (utcDate(year, month, 1).getUTCDay() - weekStartOffset(weekStartsOn) + 7) % 7
  // 다음 달의 0일로 이번 달 길이를 구해요. Math.ceil 은 소수점이 남으면 올려서 7칸짜리 마지막 주도 채워요.
  const daysInMonth = utcDate(year, month + 1, 0).getUTCDate()
  const total = Math.ceil((startOffset + daysInMonth) / 7) * 7

  const cells: Cell[] = []
  // i 를 0부터 한 칸씩 늘려요. 앞 빈칸이 두 개라면 1 - 2 + 0부터 계산해 지난달 날짜로 채워요.
  for (let i = 0; i < total; i++) {
    const date = utcDate(year, month, 1 - startOffset + i)
    cells.push({ key: utcKey(date), day: date.getUTCDate(), inMonth: date.getUTCMonth() === month })
  }
  return cells
}

// 끝 날짜는 칸이 없거나 값이 null 일 수도 있어요. 종료 시각은 모르더라도 칸은 있고 값이 null 이에요.
type TimedSchedule = { date: string; endDate?: string | null; startTime: string; endTime: string | null }

// Omit 으로 시작일 칸을 한 번 빼고 date? 로 다시 더해 시작일이 없는 호출도 받게 해요.
// 여러 날에 걸친 일정은 어느 날 읽더라도 시작일·종료일이 헷갈리지 않게 둘 다 표시한다.
export function timeRange(schedule: Omit<TimedSchedule, 'date'> & { date?: string }) {
  if (schedule.date && schedule.endDate && schedule.endDate > schedule.date) {
    const endTime = schedule.endTime ? ' ' + schedule.endTime : ''
    return `${schedule.date} ${schedule.startTime} ~ ${schedule.endDate}${endTime}`
  }
  // 여러 날짜가 아니고 끝 시각도 모르면 시작 시각만 보여 줘요.
  if (schedule.endTime === null) {
    return schedule.startTime
  }
  // 끝 날짜를 따로 지정하지 않은 상태에서 22:00 다음에 02:00이 오면 "다음 날"이라고 붙여요.
  const nextDay = !schedule.endDate && schedule.endTime < schedule.startTime ? tr(' (다음 날)') : ''
  return `${schedule.startTime} ~ ${schedule.endTime}${nextDay}`
}

// 시각 글자는 항상 두 자리씩이라 02:00이 22:00보다 작아요. && 조건이 모두 맞아야 다음 날 칸에도 나타나요.
// 종료일을 지정하지 않은 기존 일정만 시각으로 야간 근무를 판정한다. 0시 정각에는 다음 날에 표시하지 않는다.
export function endsNextDay(schedule: Omit<TimedSchedule, 'date'>) {
  return !schedule.endDate && schedule.endTime !== null && schedule.endTime !== '00:00' && schedule.endTime < schedule.startTime
}

// 전날부터 이어지는 일정에 붙일 공통 문구예요. continuedRange 는 여기에 끝 시각까지 붙여요.
export const CONTINUED_FROM = '(전날부터)'

export function continuedRange(schedule: { endTime: string | null }) {
  return `${tr(CONTINUED_FROM)} ~ ${schedule.endTime}`
}

// 끝 날짜와 시각이 둘 다 있으면 종료일 00시만 전날까지 표시해요. 그날의 첫 순간에 딱 끝나기 때문이에요.
// 시간 일정이 종료일 0시에 끝나면 그날 차지하는 시간이 없다. 종일 일정(00:00~23:59)은 종료일도 포함한다.
function lastVisibleDay(schedule: TimedSchedule) {
  if (schedule.endDate && schedule.endTime) {
    return schedule.endTime === '00:00' && schedule.endDate > schedule.date
      ? addDays(schedule.endDate, -1) : schedule.endDate
  }
  // 그 밖에는 endsNextDay 로 야간 일정을 확인해 마지막 날을 정해요.
  return endsNextDay(schedule) ? addDays(schedule.date, 1) : schedule.date
}

// 두 비교가 모두 참이면 선택한 날은 시작일과 마지막 표시일 사이에 있어요. 양 끝도 포함해요.
export function showsOn(schedule: TimedSchedule, day: string) {
  return schedule.date <= day && day <= lastVisibleDay(schedule)
}

// T 는 여러 종류의 일정에서 공통으로 쓸 수 있는 자리예요. 원본 일정에 이어지는지 여부만 함께 보관해요.
export type DayEntry<T> = { schedule: T; continued: boolean }

// filter 로 선택일에 보일 일정을 남겨 정렬해요. map 이 항목별로 원본과 continued 를 한 쌍으로 만들어요.
// 날짜 순으로 정렬하면 앞선 날부터 이어지는 일정이 새 일정보다 먼저 온다. 편집에는 원본을 넘긴다.
export function schedulesOn<T extends TimedSchedule>(list: T[], day: string): DayEntry<T>[] {
  return sortByTime(list.filter((s) => showsOn(s, day))).map((schedule) => ({ schedule, continued: schedule.date < day }))
}

// 예를 들어 11월부터 1월까지 이어지면 12월에 시작하지 않았어도 12월 1일에 보이므로 포함해요.
// 이달에 시작했거나, 이달 1일에 이미 진행 중인 일정 (시작일·종료일 모두 다른 달일 수 있다).
export function inMonthView(schedule: TimedSchedule, month: string) {
  return schedule.date.startsWith(`${month}-`) || showsOn(schedule, `${month}-01`)
}

// sort 는 원래 배열 순서를 바꿔요. 먼저 [...list] 로 복사해 원래 목록에 영향이 없게 해요.
// 날짜가 같으면 시작 시각을 비교해요. localeCompare 는 두 글자의 순서에 따라 음수, 0, 양수를 줘요.
// 일정 목록을 날짜, 시작 시각 순서로 정렬한 새 목록
export function sortByTime<T extends { date: string; startTime: string }>(list: T[]) {
  return [...list].sort((a, b) =>
    a.date === b.date ? a.startTime.localeCompare(b.startTime) : a.date.localeCompare(b.date),
  )
}
