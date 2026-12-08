// 목표 화면의 계산만 모아 둔 파일. 화면과 떨어져 있어서 npm test 로 확인한다 (tests/goals.test.ts).
// (Node 로 테스트를 돌리므로 다른 파일을 가져올 때 .ts 까지 적는다)
import { koreanDate } from './dates.ts'
import { daysBetween } from './koreaTime.ts'

// 목표 날짜 글자. 올해면 "12월 21일 월요일까지", 다른 해면 "2027년 3월 31일 수요일까지"
export function goalDateText(targetDate: string, today: string) {
  const year = targetDate.slice(0, 4)
  const prefix = year === today.slice(0, 4) ? '' : `${Number(year)}년 `
  return `${prefix}${koreanDate(targetDate)}까지`
}

// 목표 날짜까지 남은 날을 글자로. today 는 한국 날짜 ("2026-12-09").
// 남았으면 "D-12", 그날이면 "D-day", 지났으면 "3일 지남"
export function dDayText(targetDate: string, today: string) {
  const diff = daysBetween(today, targetDate)
  if (diff > 0) {
    return `D-${diff}`
  }
  if (diff === 0) {
    return 'D-day'
  }
  return `${-diff}일 지남`
}

// D-day 칸의 색을 고를 때 쓰는 이름. 지났음 / 오늘 / 7일 안 / 그보다 뒤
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

// 목표를 보여 줄 순서로 늘어놓은 새 목록.
// 안 한 목표가 먼저, 다 한 목표는 뒤. 각각 안에서는 목표 날짜가 이른 것부터, 날짜가 없는 것은 그 뒤.
// 날짜까지 같으면 먼저 만든 것(번호가 작은 것)이 앞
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
