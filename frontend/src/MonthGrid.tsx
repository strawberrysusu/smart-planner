import type { ReactNode } from 'react'
import { buildMonthCells, WEEKDAYS } from './dates'
import { getKoreanDay } from './krCalendarDays'

type Props = {
  year: number
  month: number // 0(1월) ~ 11(12월)
  selected: string // 고른 날짜 "2026-12-09"
  today: string
  onSelect: (key: string) => void
  renderCell: (key: string) => ReactNode // 날짜 숫자 아래에 그릴 것 (라벨 등)
  describe: (key: string) => string // 화면 읽기 프로그램이 읽을 날짜 설명
  showHolidays?: boolean
  disabled?: boolean // true 면 날짜를 고르지 못한다 (저장하는 동안)
}

// 한 달 달력. 내 캘린더와 팀 캘린더가 같이 쓴다
function MonthGrid({ year, month, selected, today, onSelect, renderCell, describe, disabled = false, showHolidays = true }: Props) {
  const cells = buildMonthCells(year, month)

  return (
    <div className="month">
      <div className="weekdays" aria-hidden="true">
        {WEEKDAYS.map((w, i) => (
          <div key={w} className={i === 0 || i === 6 ? 'kr-red-date' : undefined}>{w}</div>
        ))}
      </div>
      <div className="days">
        {cells.map((cell) => {
          const { holiday, isRed } = getKoreanDay(cell.key, showHolidays)
          const isToday = cell.inMonth && cell.key === today
          const numberClass = `cell-day${isToday ? ' today' : ''}${isRed ? ' kr-red-date' : ''}${isRed && isToday ? ' kr-red-date-filled' : ''}`

          // 앞뒤 달의 날짜는 누를 수 없고 흐리게만 보인다
          if (!cell.inMonth) return (
            <div key={cell.key} className="cell outside" aria-hidden="true" title={holiday ?? undefined}>
              <span className={`${numberClass}${isRed ? ' opacity-65' : ''}`}>{cell.day}</span>
            </div>
          )

          const dateLabel = describe(cell.key) + (holiday ? `, ${holiday}` : '')
          return (
            <button
              key={cell.key}
              type="button"
              className={cell.key === selected ? 'cell selected' : 'cell'}
              aria-pressed={cell.key === selected}
              aria-label={dateLabel}
              title={holiday ? dateLabel : undefined}
              aria-current={isToday ? 'date' : undefined}
              disabled={disabled}
              onClick={() => onSelect(cell.key)}
            >
              {holiday ? (
                <span className="flex w-full min-w-0 items-center justify-center gap-0.5">
                  <span className={numberClass}>{cell.day}</span>
                  <span aria-hidden="true" className="kr-red-date min-w-0 truncate text-[10px]">{holiday}</span>
                </span>
              ) : <span className={numberClass}>{cell.day}</span>}
              {renderCell(cell.key)}
            </button>
          )
        })}
      </div>
    </div>
  )
}

export default MonthGrid
