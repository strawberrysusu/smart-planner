import type { ReactNode } from 'react'
import { buildMonthCells, WEEKDAYS } from './dates'
import './MonthGridDesign.css'

type Props = {
  year: number
  month: number // 0(1월) ~ 11(12월)
  selected: string
  today: string
  onSelect: (key: string) => void
  renderCell: (key: string) => ReactNode
  describe: (key: string) => string
  disabled?: boolean
}

// 개인·팀 달력 모두 같은 날짜 계산, 버튼과 화면 읽기 설명을 쓴다.
export default function MonthGrid({ year, month, selected, today, onSelect, renderCell, describe, disabled = false }: Props) {
  const cells = buildMonthCells(year, month)

  return (
    <div className="month pentask-month">
      <div className="weekdays" aria-hidden="true">
        {WEEKDAYS.map((weekday) => <div key={weekday}>{weekday}</div>)}
      </div>
      <div className="days">
        {cells.map((cell) => {
          if (!cell.inMonth) {
            return (
              <div key={cell.key} className="cell outside" aria-hidden="true">
                <span className="cell-day">{cell.day}</span>
              </div>
            )
          }
          const isSelected = cell.key === selected
          const isToday = cell.key === today
          return (
            <button
              key={cell.key}
              type="button"
              className={isSelected ? 'cell selected' : 'cell'}
              data-date={cell.key}
              aria-label={describe(cell.key)}
              aria-pressed={isSelected}
              aria-current={isToday ? 'date' : undefined}
              disabled={disabled}
              onClick={() => onSelect(cell.key)}
            >
              <span className={isToday ? 'cell-day today' : 'cell-day'}>{cell.day}</span>
              {renderCell(cell.key)}
            </button>
          )
        })}
      </div>
    </div>
  )
}
