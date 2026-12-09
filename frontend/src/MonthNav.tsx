import { todayKey } from './dates'

type Props = {
  year: number
  month: number // 0(1월) ~ 11(12월)
  onChange: (year: number, month: number) => void
  // "오늘"을 눌렀을 때 (없으면 오늘이 든 달로 onChange 를 부른다).
  // 내 캘린더는 이미 이번 달이어도 오늘을 고르고 다시 받아 오려고 따로 받는다 (독립 리뷰 C8)
  onToday?: () => void
  title?: string // 달 앞에 붙일 말 (예: 팀 이름)
  disabled?: boolean // true 면 달을 넘기지 못한다 (저장하는 동안)
}

// "2026년 12월" 제목과 이전 달 / 오늘 / 다음 달 버튼
function MonthNav({ year, month, onChange, onToday, title, disabled = false }: Props) {
  // 달을 delta 만큼 옮긴다. 12월에서 +1 하면 다음 해 1월
  function move(delta: number) {
    const total = year * 12 + month + delta
    onChange(Math.floor(total / 12), total % 12)
  }

  // 누른 순간의 한국 날짜 (dates.ts 의 todayKey)
  function goToday() {
    if (onToday !== undefined) {
      onToday()
      return
    }
    const today = todayKey()
    onChange(Number(today.slice(0, 4)), Number(today.slice(5, 7)) - 1)
  }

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
