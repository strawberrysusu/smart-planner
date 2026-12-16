import { todayKey } from './dates'

type Props = {
  year: number
  month: number
  onChange: (year: number, month: number) => void
  onToday?: () => void
  title?: string
  disabled?: boolean
}

function MonthNav({ year, month, onChange, onToday, title, disabled = false }: Props) {
  function move(delta: number) {
    const total = year * 12 + month + delta
    onChange(Math.floor(total / 12), total % 12)
  }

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
