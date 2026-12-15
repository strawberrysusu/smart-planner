// 이 파일 한눈에 보기: goals.ts
// ==========================================================================
// [목표의 날짜 하나로 화면 세 곳을 정해요]
// GoalsPage가 목표 목록을 받으면 여기서 보여 줄 순서, 날짜 문장, D-day 표시를 계산해요.
// 예를 들어 오늘이 12월 12일이고 시험이 12월 15일이라면 'D-3'과 'soon'을 돌려줘요.
// 글자와 색을 고르는 이름을 분리해 두었으니 색만 바꾸려면 화면과 CSS도 함께 찾아보세요.
//
// 이 파일은 서버에 저장하지 않아요. 오늘을 인자로 받는 함수는 컴퓨터 날짜를 바꾸지 않고도
// 목표일 전날, 당일, 다음 날을 각각 넣어 확인할 수 있어요.
// ==========================================================================

// 목표 화면의 계산만 모아 둔 파일. 화면과 떨어져 있어서 npm test 로 확인한다 (tests/goals.test.ts).
// (Node 로 테스트를 돌리므로 다른 파일을 가져올 때 .ts 까지 적는다)
// import는 다른 파일에서 공개한 기능을 가져와요. 날짜를 한국어로 쓰는 일과 날짜 차이 계산을 나눴어요.
import { koreanDate } from './dates.ts'
import { daysBetween } from './koreaTime.ts'
import { tr } from './i18n.ts'

// 자바스크립트 시계는 밀리초로 계산해요. 1초가 1000밀리초라 맨 끝에 1000을 곱해요.
const NINE_HOURS = 9 * 60 * 60 * 1000
const ONE_DAY = 24 * 60 * 60 * 1000

// 다음 한국 자정까지 1밀리초~24시간이 남아요. 정확히 0시라면 다음 날 0시까지 하루예요.
// 한국은 서머타임이 없어서 언제나 세계 표준시보다 9시간 빠르다 (koreaTime.ts 와 같은 계산)
export function msUntilNextSeoulMidnight(now: Date) {
  // 지금 시각을 한국 기준으로 맞추고 하루로 나눈 나머지(%)를 구하면 자정부터 흐른 시간이 돼요.
  // 하루를 더하고 다시 나머지를 구하는 건 날짜 기준점보다 앞선 음수 값도 양수 범위로 맞추기 위해서예요.
  // 23시 59분 59초라면 1000밀리초, 정확히 자정이라면 다음 자정까지 하루가 남아요.
  const sinceMidnight = (((now.getTime() + NINE_HOURS) % ONE_DAY) + ONE_DAY) % ONE_DAY
  return ONE_DAY - sinceMidnight
}

// 목표 날짜 글자. 올해면 "12월 21일 월요일까지", 다른 해면 "2027년 3월 31일 수요일까지"
export function goalDateText(targetDate: string, today: string) {
  // 날짜는 '2026-12-15'처럼 와요. slice(0, 4)는 맨 앞부터 4번째 자리 직전까지인 '2026'을 꺼내요.
  // 조건 ? A : B는 조건이 맞으면 A, 아니면 B예요. 올해라면 앞에 붙일 글을 비워요.
  const year = targetDate.slice(0, 4)
  const prefix = year === today.slice(0, 4) ? '' : tr('{0}년 ', Number(year))
  return tr('{0}{1}까지', prefix, koreanDate(targetDate))
}

// 목표 날짜까지 남은 날을 글자로. today 는 한국 날짜 ("2026-12-09").
// 남았으면 "D-12", 그날이면 "D-day", 지났으면 "3일 지남"
export function dDayText(targetDate: string, today: string) {
  // 날짜 차이가 3이면 첫 return에서 'D-3'으로 끝나요. 0이면 'D-day', -3이면
  // 마지막에서 부호를 바꿔 '3일 지남'이 돼요. return을 만나면 그 아래 줄은 실행하지 않아요.
  const diff = daysBetween(today, targetDate)
  if (diff > 0) {
    return `D-${diff}`
  }
  if (diff === 0) {
    return 'D-day'
  }
  return tr('{0}일 지남', -diff)
}

// D-day 칸의 색을 고를 때 쓰는 이름. 지났음 / 오늘 / 7일 안 / 그보다 뒤
// 괄호 뒤의 네 이름을 |로 연결한 것은 그중 한 값을 돌려주겠다는 TypeScript 약속이에요.
export function dDayKind(targetDate: string, today: string): 'past' | 'today' | 'soon' | 'later' {
  const diff = daysBetween(today, targetDate)
  if (diff < 0) {
    return 'past'
  }
  if (diff === 0) {
    return 'today'
  }
  // 지난 날과 오늘은 이미 위에서 끝났으니 여기서는 앞으로 1~7일이 soon, 8일부터 later예요.
  return diff <= 7 ? 'soon' : 'later'
}

// 목표를 보여 줄 순서로 늘어놓은 새 목록.
// 안 한 목표가 먼저, 다 한 목표는 뒤. 각각 안에서는 목표 날짜가 이른 것부터, 날짜가 없는 것은 그 뒤.
// 날짜까지 같으면 먼저 만든 것(번호가 작은 것)이 앞
// T는 목표 한 건의 모양을 부르는 임시 이름이에요. extends는 적어도 번호, 목표 날짜, 완료 여부가
// 있어야 한다는 뜻이에요. 제목처럼 다른 정보도 정렬한 결과에 그대로 남아요.
export function sortGoals<T extends { id: number; targetDate: string | null; done: boolean }>(goals: T[]) {
  // sort는 그 자리에서 순서를 바꾸므로 [...goals]로 목록을 먼저 복사해요.
  // 비교 함수가 음수를 주면 a가 앞, 양수면 b가 앞이에요. 우선 완료 여부부터 비교해요.
  return [...goals].sort((a, b) => {
    if (a.done !== b.done) {
      return a.done ? 1 : -1
    }
    if (a.targetDate !== b.targetDate) {
      // 완료 여부가 같을 때만 날짜를 봐요. null은 '날짜를 정하지 않음'이에요.
      if (a.targetDate === null) {
        return 1
      }
      if (b.targetDate === null) {
        return -1
      }
      // 연·월·일 순서와 자릿수가 일정한 날짜 문자열이라 글자 순으로 비교해도 날짜 순서가 돼요.
      return a.targetDate < b.targetDate ? -1 : 1
    }
    // 둘 다 날짜가 없거나 날짜도 똑같으면 마지막에 번호를 비교해요. 3 - 8은 음수라 3번이 앞이에요.
    return a.id - b.id
  })
}
