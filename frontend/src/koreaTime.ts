// 이 파일 한눈에 보기: koreaTime.ts
// ==========================================================================
// [내 컴퓨터가 다른 시간대여도 '오늘'을 맞춰요]
// 서버가 한국 날짜로 일정을 분류하니 화면도 같은 기준을 써야 해요. 예를 들어 세계 표준시로
// 12월 11일 15시 10분은 한국에서 12월 12일 00시 10분이에요. 이때 룰렛에서 오늘을 누르면
// 12일 일정이 되어야 하고, 12일이 목표 날짜라면 'D-day'로 보여야 해요.
//
// [어디에서 부르나요?]
// RecommendPage는 오늘과 추천 시각을, GoalsPage는 오늘을, goals.ts는 날짜 차이를 물어봐요.
// 예전 CalendarPage에서 썼던 자정 대기 시간 계산도 아래에 있어요.
// ==========================================================================

// 한국 시간(Asia/Seoul)으로 오늘 날짜와 지금 시각을 구하는 도구. npm test 로 확인한다 (tests/koreaTime.test.ts).
//
// 서버는 날짜와 시각을 언제나 한국 시간으로 다룬다 (config/TimeConfig.java). 화면도 같은 기준을 쓰려고,
// 컴퓨터의 시간대 설정과 상관없이 한국 시간을 직접 계산한다 (예: 외국에 있는 컴퓨터로 열어도 같은 "오늘").
// 한국은 서머타임이 없어서 언제나 세계 표준시(UTC)보다 9시간 빠르다. 그래서 9시간을 더한 뒤 UTC 로 읽으면 한국 시간이 된다
// Date는 한 순간을 밀리초 단위로 나타낼 수 있어요. 1초는 1000밀리초라 시간·분·초를
// 차례로 곱해 9시간과 하루를 같은 단위로 맞춰요. const는 다른 값으로 다시 지정하지 않아요.
const NINE_HOURS = 9 * 60 * 60 * 1000
const ONE_DAY = 24 * 60 * 60 * 1000

// 숫자를 두 자리 글자로. 9 -> "09"
function pad(n: number) {
  // 숫자를 먼저 글자로 바꿔요. padStart는 두 자리가 될 때까지 앞을 0으로 채워요. 10은 그대로예요.
  return String(n).padStart(2, '0')
}

// now 가 한국 시간으로 몇 년 몇 월 며칠 몇 시인지. date = "2026-12-09", hour = 0 ~ 23
export function seoulParts(now: Date) {
  // getTime()은 한 순간을 밀리초 숫자로 알려 줘요. 9시간 더한 사본을 만들고 아래에서 UTC로
  // 읽어요. 여기서 다시 컴퓨터의 현지 시각으로 읽으면 시간대 차이를 중복해서 더할 수 있어요.
  const shifted = new Date(now.getTime() + NINE_HOURS)
  return {
    // 월은 1월이 0, 12월이 11이라 1을 더해요. ${...} 안의 계산을 문자열 사이에 끼워 넣어요.
    date: `${shifted.getUTCFullYear()}-${pad(shifted.getUTCMonth() + 1)}-${pad(shifted.getUTCDate())}`,
    hour: shifted.getUTCHours(),
    minute: shifted.getUTCMinutes(),
  }
}

// 한국 시간으로 오늘 날짜 글자 ("2026-12-09")
export function seoulToday(now: Date) {
  // 점(.)으로 여러 결과 중 날짜만 꺼내요. 시각을 인자로 받으니 자정 전후를 기다리지 않고 시험할 수 있어요.
  return seoulParts(now).date
}

// 지금 이 순간의 한국 날짜 (화면에서 쓰는 짧은 이름. 테스트는 위의 seoulToday 에 정해 둔 때를 넣어서 한다)
export function seoulTodayNow() {
  // 인자 없이 만든 new Date()가 실제 지금이에요. 함수를 부르는 순간마다 다시 읽어요.
  return seoulToday(new Date())
}

// "오늘 일정에 넣기"의 처음 시간: 다음 정각부터 한 시간. 예: 14:20 이면 15:00 ~ 16:00.
// 밤 11시가 넘으면 다음 정각이 내일 0시라서, 오늘 23:00 ~ 00:00(다음 날 0시에 끝남)으로 둔다
export function nextHourRange(now: Date) {
  // Math.min은 둘 중 작은 값이에요. 오늘 안에 시작해야 하므로 24시는 23시로 제한해요.
  // %는 나눈 나머지예요. 밤 23시의 한 시간 뒤인 24를 24로 나누면 0이어서 끝은 '00:00'이에요.
  const start = Math.min(seoulParts(now).hour + 1, 23)
  return { startTime: `${pad(start)}:00`, endTime: `${pad((start + 1) % 24)}:00` }
}

// 두 날짜("2026-12-09") 사이가 며칠인지. to 가 from 보다 뒤면 양수, 앞이면 음수
export function daysBetween(from: string, to: string) {
  // '12일에서 15일까지'는 15일의 기준값에서 12일의 기준값을 뺀 뒤 하루의 길이로 나눠 3이에요.
  // 순서를 바꾸면 -3이에요. Math.round는 가까운 정수로 반올림해요.
  return Math.round((dayNumber(to) - dayNumber(from)) / ONE_DAY)
}

// "2026-12-09" -> 1970-01-01 부터 그날 0시까지의 밀리초 (UTC 로 세서 서머타임의 영향이 없다)
function dayNumber(key: string) {
  // split은 '-'를 기준으로 글을 나누고 map(Number)는 각 조각을 숫자로 바꿔요.
  // [y, m, d]는 그 세 값을 앞에서부터 연도, 월, 일이라는 이름에 나눠 담는 문법이에요.
  // Date.UTC에 넘길 때는 월이 0부터라 여기서는 반대로 1을 빼요.
  const [y, m, d] = key.split('-').map(Number)
  return Date.UTC(y, m - 1, d)
}

// 다음 한국 자정(0시)까지 남은 밀리초 (1 ~ 하루). 자정이 지나면 캘린더를 다시 그려 "오늘"을 다음 날로 옮길 때 쓴다
export function msUntilSeoulMidnight(now: Date) {
  // 현재 날짜에서 자정 이후 흐른 밀리초만 나머지로 구해 하루에서 빼요.
  // 예를 들어 23시 59분이라면 남은 1분, 즉 60000밀리초가 나와요.
  return ONE_DAY - ((now.getTime() + NINE_HOURS) % ONE_DAY)
}
