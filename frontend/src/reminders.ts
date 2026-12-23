import { tr } from './i18n.ts'

export const MIDNIGHT = -1

export const REMIND_CHOICES: { minutes: number | null; text: string }[] = [
  { minutes: null, text: '알림 없음' },
  { minutes: 5, text: '5분 전' },
  { minutes: 10, text: '10분 전' },
  { minutes: 30, text: '30분 전' },
  { minutes: 60, text: '1시간 전' },
  { minutes: 1440, text: '24시간 전' },
  { minutes: MIDNIGHT, text: '당일 0시 (한국 시간)' },
]

export function remindText(minutes: number) {
  const choice = REMIND_CHOICES.find((item) => item.minutes === minutes)
  return choice ? tr(choice.text) : tr('{0}분 전', minutes)
}
