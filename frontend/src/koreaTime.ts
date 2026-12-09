// 한국 시간(Asia/Seoul)으로 오늘 날짜와 지금 시각을 구하는 도구. npm test 로 확인한다 (tests/koreaTime.test.ts).
//
// 서버는 날짜와 시각을 언제나 한국 시간으로 다룬다 (config/TimeConfig.java). 화면도 같은 기준을 쓰려고,
// 컴퓨터의 시간대 설정과 상관없이 한국 시간을 직접 계산한다 (예: 외국에 있는 컴퓨터로 열어도 같은 "오늘").
// 한국은 서머타임이 없어서 언제나 세계 표준시(UTC)보다 9시간 빠르다. 그래서 9시간을 더한 뒤 UTC 로 읽으면 한국 시간이 된다
const NINE_HOURS = 9 * 60 * 60 * 1000
const ONE_DAY = 24 * 60 * 60 * 1000

// 숫자를 두 자리 글자로. 9 -> "09"
function pad(n: number) {
  return String(n).padStart(2, '0')
}

// now 가 한국 시간으로 몇 년 몇 월 며칠 몇 시인지. date = "2026-12-09", hour = 0 ~ 23
export function seoulParts(now: Date) {
  const shifted = new Date(now.getTime() + NINE_HOURS)
  return {
    date: `${shifted.getUTCFullYear()}-${pad(shifted.getUTCMonth() + 1)}-${pad(shifted.getUTCDate())}`,
    hour: shifted.getUTCHours(),
    minute: shifted.getUTCMinutes(),
  }
}

// 한국 시간으로 오늘 날짜 글자 ("2026-12-09")
export function seoulToday(now: Date) {
  return seoulParts(now).date
}

// 지금 이 순간의 한국 날짜 (화면에서 쓰는 짧은 이름. 테스트는 위의 seoulToday 에 정해 둔 때를 넣어서 한다)
export function seoulTodayNow() {
  return seoulToday(new Date())
}

// "오늘 일정에 넣기"의 처음 시간: 다음 정각부터 한 시간. 예: 14:20 이면 15:00 ~ 16:00.
// 밤 11시가 넘으면 다음 정각이 내일 0시라서, 오늘 23:00 ~ 00:00(다음 날 0시에 끝남)으로 둔다
export function nextHourRange(now: Date) {
  const start = Math.min(seoulParts(now).hour + 1, 23)
  return { startTime: `${pad(start)}:00`, endTime: `${pad((start + 1) % 24)}:00` }
}

// 두 날짜("2026-12-09") 사이가 며칠인지. to 가 from 보다 뒤면 양수, 앞이면 음수
export function daysBetween(from: string, to: string) {
  return Math.round((dayNumber(to) - dayNumber(from)) / ONE_DAY)
}

// "2026-12-09" -> 1970-01-01 부터 그날 0시까지의 밀리초 (UTC 로 세서 서머타임의 영향이 없다)
function dayNumber(key: string) {
  const [y, m, d] = key.split('-').map(Number)
  return Date.UTC(y, m - 1, d)
}

// 다음 한국 자정(0시)까지 남은 밀리초 (1 ~ 하루). 자정이 지나면 캘린더를 다시 그려 "오늘"을 다음 날로 옮길 때 쓴다
export function msUntilSeoulMidnight(now: Date) {
  return ONE_DAY - ((now.getTime() + NINE_HOURS) % ONE_DAY)
}
