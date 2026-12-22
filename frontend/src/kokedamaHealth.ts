import { tr } from './i18n'
import type { SpoonStatus } from './types'
import type { TaskItem } from './ui/types/calendar'
import { getWeekDates } from './ui/utils/calendarUtils'

export type KokedamaHealth = {
  tone: 'dry' | 'balanced' | 'stressed'
  wilted: boolean
}

export function weeklyHealth(status: SpoonStatus | null, tasks: TaskItem[], today: string): KokedamaHealth | undefined {
  if (!status?.growth) return undefined
  const ratio = status.growth.activity / status.growth.target
  // 보상 주기는 달력의 시작 요일 설정과 관계없이 월요일부터다.
  const monday = getWeekDates(today, 'monday')[0]
  return {
    tone: ratio < 0.85 ? 'dry' : ratio > 1.15 ? 'stressed' : 'balanced',
    wilted: status.hasWeeklySetback || tasks.some(task =>
      !task.completed && task.dueDate && task.dueDate >= monday && task.dueDate < today),
  }
}

export function healthLabel({ tone, wilted }: KokedamaHealth) {
  const state = tone === 'dry' ? tr('목표 미만') : tone === 'balanced' ? tr('균형 달성') : tr('목표 초과')
  return wilted ? tr('{0} · 취소하거나 놓친 계획으로 시들었어요', state) : state
}
