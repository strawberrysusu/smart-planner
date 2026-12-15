// 이 파일 한눈에 보기: eventDay.ts
// 12월 11일 밤 10시부터 13일 오전 7시까지 여행을 등록했다고 해 봐요.
// 월간 달력에는 세 날에 걸쳐 보이지만 계정에 저장한 원본 일정은 하나예요.
// 이 파일은 그중 특정 날짜에 해당하는 구간(slice)을 계산해요.
// 11일은 22:00~24:00, 12일은 00:00~24:00, 13일은 00:00~07:00이에요.
// WeekTimeGrid.tsx에서는 이 구간으로 카드의 위치를 정하고, 원본으로 수정 창을 열 수 있어요.
//
// 처음에는 eventSliceOnDay를 따라가 보세요. 함수 이름 뒤 괄호는 입력, 그 뒤의 :는 결과의 종류예요.
// return을 만나면 그 자리에서 계산을 끝내고 값을 돌려줘요. null은 이 날짜에 그릴 구간이 없다는 뜻이에요.

import type { CalendarEvent } from '../types/calendar.ts'

// 하루를 분으로 세면 24 × 60, 밀리초로 세면 여기에 60 × 1,000을 더 곱해요. 계산 단위에 맞춰 골라 써요.
const DAY = 1440
const DAY_MS = 86400000

// 표시용 구간 안의 event는 원본을 그대로 가리켜요. 끝 분은 포함하지 않아요. 1,440분은 그날이 끝나는 자정이에요.
export interface EventDaySlice {
  event: CalendarEvent
  date: string
  startMinute: number
  endMinute: number // exclusive; 1440 is midnight at the end of this date
}

// 끝 시각을 따로 보관하지 않은 옛 모양(undefined)이면 endTime을 봐요.
// sourceEndTime이 null이면 '종료 미정'이므로 화면에서 임시로 채운 시각을 실제 종료로 쓰지 않아요.
export function originalEndTime(event: CalendarEvent) {
  return event.sourceEndTime === undefined ? event.endTime || null : event.sourceEndTime
}

// '22:30'을 :에서 나누고 각각 숫자로 바꿔 자정부터 몇 분인지 계산해요. 결과는 1,350이에요.
function minute(clock: string) {
  const [h, m] = clock.split(':')
  return Number(h) * 60 + Number(m)
}

// 끝나는 날짜를 찾아요. 날짜만 하루 넘길 때는 시간대나 서머타임으로 날짜가 엇갈리지 않게 UTC 기준을 써요.
export function eventEndDate(event: CalendarEvent): string {
  const end = originalEndTime(event)
  // 종료 미정이면 시작일에만 표시해요. 끝 날짜를 입력했다면 그 날짜를 우선해서 사용해요.
  if (!event.isAllDay && !end) return event.date
  if (event.endDate) return event.endDate
  // 옛 일정에 끝 날짜가 없고 22:00~07:00처럼 끝 시각이 더 작다면 다음 날 아침으로 봐요.
  // 날짜 글자 끝에 Z를 붙여 UTC 시각을 만들고 하루를 더한 뒤 앞 10글자인 날짜만 남겨요.
  if (!event.isAllDay && end && minute(end) < minute(event.startTime)) {
    const next = new Date(`${event.date}T00:00:00Z`)
    next.setUTCDate(next.getUTCDate() + 1)
    return next.toISOString().slice(0, 10)
  }
  return event.date
}

// iso에는 확인할 날짜 한 개를 넣어요. 연·월·일을 같은 자리 수로 맞췄으므로 글자 순서로 날짜도 비교할 수 있어요.
export function eventSliceOnDay(event: CalendarEvent, iso: string): EventDaySlice | null {
  if (iso < event.date) return null
  const last = eventEndDate(event)
  if (iso > last) return null
  // 종일이면 마지막 날짜까지 꽉 채워요. 시각을 정했다면 첫날에는 실제 시작 분, 다음 날부터는 0분이에요.
  if (event.isAllDay) return { event, date: iso, startMinute: 0, endMinute: DAY }
  const startMinute = iso === event.date ? minute(event.startTime) : 0
  const end = originalEndTime(event)
  // 마지막 날 전까지는 24:00에 잘라요. 마지막 날에 종료 미정이면 시작부터 최대 한 시간만 그려요.
  const endMinute = iso < last ? DAY : end ? minute(end) : Math.min(DAY, startMinute + 60)
  // 13일 00:00에 끝났다면 13일에는 한 분도 쓰지 않아 빠져요. 첫날에 길이 0인 옛 일정은 계속 선택할 수 있어요.
  if (endMinute <= startMinute && iso !== event.date) return null
  return { event, date: iso, startMinute, endMinute: Math.max(startMinute, endMinute) }
}

// filter는 조건을 통과한 원본들만 새 배열에 남겨요. readonly는 입력 배열을 이 경로에서 고치지 않겠다는 표시예요.
export function eventsForDay(events: readonly CalendarEvent[], iso: string): CalendarEvent[] {
  return events.filter(event => eventSliceOnDay(event, iso) !== null)
}

// 이번에는 원본 대신 오늘 보이는 구간들을 모아요. push는 새 구간을 배열 끝에 붙이는 동작이에요.
export function slicesForDay(events: readonly CalendarEvent[], iso: string): EventDaySlice[] {
  const result: EventDaySlice[] = []
  for (const event of events) {
    const slice = eventSliceOnDay(event, iso)
    if (slice) result.push(slice)
  }
  // !!로 참/거짓을 만들고 Number로 1/0으로 바꿔 종일을 먼저 둬요. 두 값이 같으면 || 오른쪽으로 가서 이른 시각부터 정렬해요.
  return result.sort((a, b) => Number(!!b.event.isAllDay) - Number(!!a.event.isAllDay) || a.startMinute - b.startMinute)
}

// 여러 날의 예상 에너지(스푼)를 날짜별로 나눠요. 예를 들어 밤 10시~새벽 2시의 총 부담이 6이면
// 앞뒤 이틀에 각각 3씩 배정해요. 매일 6을 더하면 원래 양의 두 배를 세게 돼요.
/** Apportion the original total, not the whole total per day. Round cumulative endpoints
 * to tenths so adding daily figures recovers the original total, even for very long ranges. */
export function spoonsForSlice(slice: EventDaySlice): number {
  const { event, date, startMinute, endMinute } = slice
  // 종일은 계산에서 빼요. 하루에 끝나는 일정은 나눌 필요 없이 정해진 양을 그대로 돌려줘요.
  if (event.isAllDay) return 0
  const last = eventEndDate(event)
  if (last === event.date) return event.spoons
  const initial = minute(event.startTime)
  const firstMs = Date.parse(event.date)
  // 날짜 차이(밀리초)를 일수로 바꾸고 1,440을 곱해 분으로 맞춰요. duration은 전체 길이, before는 오늘 구간 전까지 지난 길이예요.
  // originalEndTime(event)!에서 !는 여기까지 온 여러 날 일정에는 종료 시각이 있다고 타입 검사기에 알리는 표시에요.
  const duration = (Date.parse(last) - firstMs) / DAY_MS * DAY + minute(originalEndTime(event)!) - initial
  const before = (Date.parse(date) - firstMs) / DAY_MS * DAY + startMinute - initial
  // 전체의 몇 분이 지났는지로 시작점과 끝점의 누적량을 구한 뒤 빼요. 매일 따로 반올림하면 생기는 오차를 줄여요.
  // 계산 중에는 10배 해서 정수 단위로 반올림하고, 마지막에 원래 부호를 붙이고 10으로 나눠요.
  const rounded = (minutes: number) => Math.round(Math.abs(event.spoons) * 10 * minutes / duration)
  return Math.sign(event.spoons) * (rounded(before + endMinute - startMinute) - rounded(before)) / 10
}

// 1,350분을 60으로 나눈 몫은 22, 나머지(%)는 30이라 '22:30'이 돼요. 1,440은 구간 표시용 '24:00'이에요.
export function minuteClock(value: number) {
  return `${String(Math.floor(value / 60)).padStart(2, '0')}:${String(value % 60).padStart(2, '0')}`
}

export function isMonthQuery(query: string): boolean {
  return /^\d{4}-(0[1-9]|1[0-2])$/.test(query)
}

export function occupiedMonthDate(event: CalendarEvent, month: string): string | null {
  const first = month + '-01'
  const candidate = event.date > first ? event.date : first
  return candidate.startsWith(month + '-') && eventSliceOnDay(event, candidate) ? candidate : null
}

// 날짜로 검색할 때 시작일뿐 아니라 실제로 걸치는 날도 찾도록 해요. 긴 기간 전체를 배열로 펼칠 필요가 없어요.
export function matchesOccupiedDate(event: CalendarEvent, query: string): boolean {
  if (isMonthQuery(query)) return occupiedMonthDate(event, query) !== null
  // 정규식은 글자의 모양을 검사하는 규칙이에요. 첫 갈래는 연도 네 자리와 월·일 두 자리 형식이에요.
  // '2026-02-30'처럼 모양만 맞는 날짜는 다시 날짜 글자로 바꿨을 때 원래와 달라서 통과하지 못해요.
  if (/^\d{4}-\d{2}-\d{2}$/.test(query)) {
    const dt = new Date(query + 'T00:00:00Z')
    return !Number.isNaN(dt.getTime()) && dt.toISOString().startsWith(query) && !!eventSliceOnDay(event, query)
  }
  // 두 번째 갈래는 '2월 9일'처럼 연도를 생략한 검색이에요. 괄호에 잡힌 월과 일을 두 자리로 맞춰요.
  const match = /^(\d{1,2})[월月]\s*(\d{1,2})[일日]$/.exec(query)
  if (!match) return false
  const month = match[1].padStart(2, '0'), day = match[2].padStart(2, '0')
  const firstYear = Number(event.date.slice(0, 4)), lastYear = Number(eventEndDate(event).slice(0, 4))
  // 윤년이 아닌 세기의 해를 사이에 둬도 2월 29일을 한 번은 만나도록 최대 아홉 해를 살펴봐요. 예를 들면 2096년부터 2104년까지예요.
  for (let year = firstYear; year <= Math.min(lastYear, firstYear + 8); year++) {
    const iso = `${String(year).padStart(4, '0')}-${month}-${day}`
    const dt = new Date(`${iso}T00:00:00Z`)
    if (!Number.isNaN(dt.getTime()) && dt.toISOString().startsWith(iso) && eventSliceOnDay(event, iso)) return true
  }
  return false
}
