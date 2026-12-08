import type { ReactNode } from 'react'
import { buildMonthCells, WEEKDAYS } from './dates'

type Props = {
  year: number
  month: number // 0(1월) ~ 11(12월)
  selected: string // 고른 날짜 "2026-12-09"
  today: string
  onSelect: (key: string) => void
  renderCell: (key: string) => ReactNode // 날짜 숫자 아래에 그릴 것 (라벨 등)
  describe: (key: string) => string // 화면 읽기 프로그램이 읽을 날짜 설명
  disabled?: boolean // true 면 날짜를 고르지 못한다 (저장하는 동안)
}

// 한 달 달력. 내 캘린더와 팀 캘린더가 같이 쓴다
function MonthGrid({ year, month, selected, today, onSelect, renderCell, describe, disabled = false }: Props) {
  const cells = buildMonthCells(year, month)

  return (
    <div className="month">
      <div className="weekdays" aria-hidden="true">
        {WEEKDAYS.map((w) => (
          <div key={w}>{w}</div>
        ))}
      </div>
      <div className="days">
        {cells.map((cell) =>
          cell.inMonth ? (
            <button
              key={cell.key}
              type="button"
              className={cell.key === selected ? 'cell selected' : 'cell'}
              aria-pressed={cell.key === selected}
              aria-label={describe(cell.key)}
              disabled={disabled}
              onClick={() => onSelect(cell.key)}
            >
              <span className={cell.key === today ? 'cell-day today' : 'cell-day'}>{cell.day}</span>
              {renderCell(cell.key)}
            </button>
          ) : (
            // 앞뒤 달의 날짜는 누를 수 없고 흐리게만 보인다
            <div key={cell.key} className="cell outside" aria-hidden="true">
              <span className="cell-day">{cell.day}</span>
            </div>
          ),
        )}
      </div>
    </div>
  )
}

export default MonthGrid
