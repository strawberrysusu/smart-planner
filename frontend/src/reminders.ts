// 이 파일 한눈에 보기: reminders.ts
// 일정 편집 창과 "일정 도구 → 추가 알림"에서 함께 쓰는 시간 선택지예요.
// 예를 들어 14시 일정에 "1시간 전"을 고르면 서버에는 60분이라는 숫자가 가요. 실제 발송 시각 계산은 서버가 해요.
// 기존 일정 목록 ScheduleList 도 여기 있는 remindText 로 숫자를 다시 한글로 바꿔요.

// minutes 는 몇 분 전인지, text 는 사람이 볼 문구예요. null 은 알림을 고르지 않았다는 뜻이에요.
// 일정 알림으로 고를 수 있는 값. 서버의 Schedule.REMIND_CHOICES 와 같아야 한다
import { tr } from './i18n.ts'

export const REMIND_CHOICES: { minutes: number | null; text: string }[] = [
  { minutes: null, text: '알림 없음' },
  { minutes: 5, text: '5분 전' },
  { minutes: 10, text: '10분 전' },
  { minutes: 30, text: '30분 전' },
  { minutes: 60, text: '1시간 전' },
  // 하루는 24시간 × 60분이라 1,440으로 적어요. 단위는 언제나 분이에요.
  { minutes: 1440, text: '하루 전' },
]

// find 는 분 숫자가 같은 첫 항목을 찾아요. ?. 로 해당 항목이 있을 때만 문구를 꺼내요.
// ?? 뒤는 없는 값의 대안이에요. 예를 들어 15를 받으면 "15분 전"으로 표시할 수 있어요.
// 10 -> "10분 전"
export function remindText(minutes: number) {
  const choice = REMIND_CHOICES.find((item) => item.minutes === minutes)
  return choice ? tr(choice.text) : tr('{0}분 전', minutes)
}
