// 할 일 마감까지 남은 날(D-day)을 세는 도구.
// 마감일은 "2026-12-15" 같은 날짜 글자만 쓰므로, 시간대나 서머타임에 흔들리지 않도록
// UTC 자정끼리 빼서 일 수를 센다.
import { todayKey } from './dates.ts'

export type DDayTone = 'overdue' | 'today' | 'soon' | 'later'

export interface DDayInfo {
  /** 마감일까지 남은 날. 0 = 오늘, 3 = 3일 뒤, -2 = 이틀 지남 */
  days: number
  /** 화면에 크게 보여 줄 글자: D-DAY, D-3, D+2 */
  label: string
  tone: DDayTone
  /** 화면에 함께 보여 줄 짧은 설명: 오늘 마감, 3일 남음, 2일 지남 */
  caption: string
}

// 두 날짜 사이의 일 수 (to - from)
export function daysBetweenIso(fromIso: string, toIso: string): number {
  const [fromYear, fromMonth, fromDay] = fromIso.split('-').map(Number)
  const [toYear, toMonth, toDay] = toIso.split('-').map(Number)
  return Math.round(
    (Date.UTC(toYear, toMonth - 1, toDay) - Date.UTC(fromYear, fromMonth - 1, fromDay)) / 86_400_000,
  )
}

// 마감일(dueIso)이 오늘(todayIso)로부터 며칠 남았는지 D-day로 바꾼다.
// 0~3일 남으면 눈에 띄게(soon), 4일 이상 남으면 차분하게(later), 지났으면 overdue로 알린다.
export function getDDay(dueIso: string, todayIso: string = todayKey()): DDayInfo {
  const days = daysBetweenIso(todayIso, dueIso)
  if (days === 0) {
    return { days, label: 'D-DAY', tone: 'today', caption: '오늘 마감' }
  }
  if (days > 0) {
    return {
      days,
      label: `D-${days}`,
      tone: days <= 3 ? 'soon' : 'later',
      caption: `${days}일 남음`,
    }
  }
  return { days, label: `D+${-days}`, tone: 'overdue', caption: `${-days}일 지남` }
}

// 화면에서 쓰는 D-day 배지 색. 지난 마감은 붉게, 오늘은 진하게, 3일 안은 노란빛, 그 밖은 차분하게
export function ddayBadgeClass(tone: DDayTone): string {
  if (tone === 'overdue') {
    return 'bg-light-error-container text-light-on-error-container dark:bg-dark-error-container dark:text-dark-on-error-container'
  }
  if (tone === 'today') {
    return 'bg-light-ink text-light-on-ink dark:bg-dark-ink dark:text-dark-on-ink'
  }
  if (tone === 'soon') {
    return 'bg-light-secondary-soft text-light-on-secondary-soft dark:bg-dark-secondary-soft dark:text-dark-on-secondary-soft'
  }
  return 'bg-light-surface-container text-light-on-surface-variant dark:bg-dark-surface-container dark:text-dark-on-surface-variant'
}
