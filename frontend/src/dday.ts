// 할 일 마감까지 남은 날(D-day)을 세는 도구.
// 마감일은 "2026-12-15" 같은 날짜 글자만 쓰므로, 시간대나 서머타임에 흔들리지 않도록
// UTC 자정끼리 빼서 일 수를 센다.
import { todayKey } from './dates.ts'
import { tr } from './i18n.ts'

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
    return { days, label: 'D-DAY', tone: 'today', caption: tr('오늘 마감') }
  }
  if (days > 0) {
    return {
      days,
      label: `D-${days}`,
      tone: days <= 3 ? 'soon' : 'later',
      caption: tr('{0}일 남음', days),
    }
  }
  return { days, label: `D+${-days}`, tone: 'overdue', caption: tr('{0}일 지남', -days) }
}

// 화면에서 쓰는 D-day 배지 색과 두께. 마감이 가까울수록 색이 진한 그라데이션으로 바뀌어 중요도를 한눈에 보여 줘요.
// 지난 마감은 붉게, 오늘은 진하게, 3일 안은 노란빛, 그 밖은 차분하게
export function ddayBadgeClass(tone: DDayTone): string {
  if (tone === 'overdue') {
    return 'bg-gradient-to-r from-[#8E1D18] via-[#B3261E] to-[#E4574F] text-white'
  }
  if (tone === 'today') {
    return 'bg-gradient-to-r from-[#181A1A] via-[#21455C] to-[#2B5B78] text-white'
  }
  if (tone === 'soon') {
    return 'bg-gradient-to-r from-[#E8A33D] via-[#F2C14E] to-[#F6D77A] text-[#3A2A00]'
  }
  return 'bg-gradient-to-r from-light-surface-container to-light-surface-container-high text-light-on-surface-variant dark:from-dark-surface-container dark:to-dark-surface-container-high dark:text-dark-on-surface-variant'
}

// 할 일 카드 왼쪽에 세우는 얇은 세로 막대의 그라데이션. 배지와 같은 단계 색을 써요.
export function ddayBarClass(tone: DDayTone): string {
  if (tone === 'overdue') {
    return 'bg-gradient-to-b from-[#B3261E] to-[#E4574F]'
  }
  if (tone === 'today') {
    return 'bg-gradient-to-b from-[#181A1A] to-[#2B5B78]'
  }
  if (tone === 'soon') {
    return 'bg-gradient-to-b from-[#E8A33D] to-[#F6D77A]'
  }
  return 'bg-gradient-to-b from-light-outline-variant to-light-surface-container-high dark:from-dark-outline-variant dark:to-dark-surface-container-high'
}
