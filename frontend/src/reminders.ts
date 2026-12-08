// 일정 알림으로 고를 수 있는 값. 서버의 Schedule.REMIND_CHOICES 와 같아야 한다
export const REMIND_CHOICES: { minutes: number | null; text: string }[] = [
  { minutes: null, text: '알림 없음' },
  { minutes: 5, text: '5분 전' },
  { minutes: 10, text: '10분 전' },
  { minutes: 30, text: '30분 전' },
  { minutes: 60, text: '1시간 전' },
  { minutes: 1440, text: '하루 전' },
]

// 10 -> "10분 전"
export function remindText(minutes: number) {
  return REMIND_CHOICES.find((choice) => choice.minutes === minutes)?.text ?? `${minutes}분 전`
}
