// 이 파일 한눈에 보기: MonthNav.tsx
// 기존 CalendarPage 위의 "이전 달 / 오늘 / 다음 달" 버튼이에요. 지금 주 화면의 위쪽 도구는 PlannerApp 과 TopBar 를 살펴보세요.
// 이 파일은 바뀔 연도와 월을 계산해 바깥에 알려요. 일정을 실제로 다시 받는 일은 바깥 달력이 맡아요.

// todayKey 는 기기의 지역 설정에 상관없이 한국 기준 오늘을 "2026-12-12"처럼 알려 줘요.
import { todayKey } from './dates'

// TypeScript 에서 Props 는 화면 조각이 받을 값의 모양이에요. ? 가 있으면 안 넘겨도 돼요.
type Props = {
  year: number
  month: number // 0(1월) ~ 11(12월)
  // onChange 는 계산이 끝날 때 연도와 월 두 숫자를 전달할 함수예요.
  onChange: (year: number, month: number) => void
  // "오늘"을 눌렀을 때 (없으면 오늘이 든 달로 onChange 를 부른다).
  // 내 캘린더는 이미 이번 달이어도 오늘을 고르고 다시 받아 오려고 따로 받는다 (독립 리뷰 C8)
  onToday?: () => void
  title?: string // 달 앞에 붙일 말 (예: 팀 이름)
  disabled?: boolean // true 면 달을 넘기지 못한다 (저장하는 동안)
}

// 전달받은 값을 { } 안에서 이름별로 꺼내요. disabled 를 생략하면 처음부터 버튼을 쓸 수 있어요.
// "2026년 12월" 제목과 이전 달 / 오늘 / 다음 달 버튼
function MonthNav({ year, month, onChange, onToday, title, disabled = false }: Props) {
  // move 의 delta 는 몇 달을 옮길지예요. 이전 버튼은 -1, 다음 버튼은 1을 넣어요.
  // 달을 delta 만큼 옮긴다. 12월에서 +1 하면 다음 해 1월
  function move(delta: number) {
    // 연도와 월을 한 숫자로 세요. 2026년 12월의 번호는 2026 × 12 + 11이고 거기에 1을 더하면 2027 × 12예요.
    const total = year * 12 + month + delta
    // 12로 나눈 몫은 연도이고 나머지(%)는 월 번호예요. 나머지 0은 1월을 뜻해요.
    onChange(Math.floor(total / 12), total % 12)
  }

  // goToday 는 "오늘"을 눌렀을 때 실행돼요. onToday 가 있다면 그 동작을 쓰고 return 으로 끝내요.
  // 누른 순간의 한국 날짜 (dates.ts 의 todayKey)
  function goToday() {
    if (onToday !== undefined) {
      onToday()
      return
    }
    // 따로 받은 동작이 없으면 연도와 월을 글자에서 잘라 숫자로 바꿔요. 12월 표시는 12지만 내부 번호는 11이에요.
    const today = todayKey()
    onChange(Number(today.slice(0, 4)), Number(today.slice(5, 7)) - 1)
  }

  // 아래 JSX 는 화면 모양이에요. onClick 에 함수를 넣으면 눌렀을 때 실행돼요.
  // svg 와 path 는 화살표를 그리는 그림이고, aria-label 은 그림을 보지 않아도 알 수 있게 적은 버튼 이름이에요.
  return (
    <div className="page-head">
      <h1>
        {title && <span className="page-head-title">{title}</span>}
        {year}년 {month + 1}월
      </h1>
      <div className="month-nav">
        <button type="button" className="icon-button" aria-label="이전 달" disabled={disabled} onClick={() => move(-1)}>
          <svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M15 6l-6 6 6 6"></path>
          </svg>
        </button>
        <button type="button" className="btn-secondary" disabled={disabled} onClick={goToday}>
          오늘
        </button>
        <button type="button" className="icon-button" aria-label="다음 달" disabled={disabled} onClick={() => move(1)}>
          <svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M9 6l6 6-6 6"></path>
          </svg>
        </button>
      </div>
    </div>
  )
}

export default MonthNav
