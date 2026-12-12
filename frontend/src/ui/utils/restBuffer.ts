// 이 파일 한눈에 보기: restBuffer.ts
// 일정 상세에서 15분 휴식을 붙일 때 새 일정에 넣을 날짜와 시각을 계산해요.
// 예를 들어 면접이 12일 23:55에 끝나면 12일 23:55부터 13일 00:10까지 쉬는 일정을 제안해요.
// 이 파일은 계산 결과만 돌려줘요. 실제로 제목을 붙이고 서버에 저장을 요청하는 곳은
// PlannerApp.tsx의 handleAddRestBuffer예요. 저장에 실패할 때의 안내도 거기서 정해요.

import type { CalendarEvent } from '../types/calendar'
import { eventEndDate, minuteClock, originalEndTime } from './eventDay'

// 여행 중간 날짜의 카드를 눌러도 원본 여행이 끝난 다음에 쉬어야 해요. 원본 종료를 읽는 규칙은 eventDay.ts에서 가져와요.
export function restAfter(event: CalendarEvent) {
  const startTime = originalEndTime(event)
  // ||는 둘 중 하나라도 참인지 물어요. 종일이거나 종료 미정이면 기준 시각이 없어 null을 돌려줘요.
  if (event.isAllDay || !startTime) return null
  const date = eventEndDate(event)
  // '23:55'를 나누고 숫자로 바꾸면 h에는 23, m에는 55가 들어가요. 분으로 합쳐 15를 더하면 1,450분이에요.
  const [h, m] = startTime.split(':').map(Number)
  const until = h * 60 + m + 15
  // 하루는 1,440분이에요. 그만큼 넘었으면 날짜를 하루 올려요. Z는 세계 표준시(UTC)로 계산한다는 표시예요.
  // toISOString()으로 만든 글자에서 slice(0, 10)으로 앞 10글자 '연-월-일'만 남겨요.
  const next = new Date(`${date}T00:00:00Z`)
  if (until >= 1440) next.setUTCDate(next.getUTCDate() + 1)
  const endDate = next.toISOString().slice(0, 10)
  // 달력에서 지원하는 마지막 날짜까지 넘기면 새 일정을 만들지 않아요.
  if (endDate > '2999-12-31') return null
  // %는 나눗셈의 나머지예요. 1,450에서 하루를 빼고 남은 10분을 minuteClock이 '00:10'으로 바꿔요.
  return { date, startTime, endDate, endTime: minuteClock(until % 1440) }
}
