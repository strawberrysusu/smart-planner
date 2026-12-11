import { buildMonthCells, koreanDate, WEEKDAYS } from './dates'
import './MonthGridDesign.css'

type Props = {
  year: number
  month: number
  selected: string
  today: string
  disabled: boolean
  onSelect: (key: string) => void
  onMonthChange: (year: number, month: number) => void
}

// 선택 상태를 따로 저장하지 않는다. 작은 달력, 큰 달력, 날짜 상세가 항상 함께 바뀐다.
export default function MiniCalendar({ year, month, selected, today, disabled, onSelect, onMonthChange }: Props) {
  const cells = buildMonthCells(year, month)

  function moveMonth(delta: number) {
    const total = year * 12 + month + delta
    const nextYear = Math.floor(total / 12)
    onMonthChange(nextYear, total - nextYear * 12)
  }

  return (
    <section className="pentask-mini" aria-label="작은 달력">
      <div className="mini-header">
        <h2>{year}년 {month + 1}월</h2>
        {[-1, 1].map((delta) => (
          <button
            key={delta}
            type="button"
            className="mini-step"
            aria-label={delta < 0 ? '작은 달력 이전 달' : '작은 달력 다음 달'}
            disabled={disabled}
            onClick={() => moveMonth(delta)}
          >
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
              <path d={delta < 0 ? 'M14 5l-7 7 7 7' : 'M10 5l7 7-7 7'} />
            </svg>
          </button>
        ))}
      </div>
      <div className="mini-weekdays" aria-hidden="true">
        {WEEKDAYS.map((weekday) => <span key={weekday}>{weekday}</span>)}
      </div>
      {Array.from({ length: cells.length / 7 }, (_, i) => {
        const week = cells.slice(i * 7, i * 7 + 7)
        const selectedWeek = week.some((cell) => cell.inMonth && cell.key === selected)
        return (
          <div className={selectedWeek ? 'mini-week is-selected-week' : 'mini-week'} key={week[0].key}>
            {week.map((cell) => cell.inMonth ? (
              <button
                key={cell.key}
                type="button"
                className="mini-day"
                aria-label={`${year}년 ${koreanDate(cell.key)}`}
                aria-pressed={cell.key === selected}
                aria-current={cell.key === today ? 'date' : undefined}
                disabled={disabled}
                onClick={() => onSelect(cell.key)}
              >
                <span>{cell.day}</span>
              </button>
            ) : (
              <span className="mini-outside" key={cell.key} aria-hidden="true">{cell.day}</span>
            ))}
          </div>
        )
      })}
    </section>
  )
}
