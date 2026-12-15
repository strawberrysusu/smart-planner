import type { ReactNode } from 'react'
import { buildMonthCells, WEEKDAYS } from './dates'
import { getCalendarDay, dateToneClass } from './holidayStore'
import { useSettingsPreferences } from './settingsPreferences'
import { weekColumnWeekday, weekdayOrder } from './weekStart'
import { lunarDateFor } from './lunarCalendar'

type Props = {
  year: number
  month: number
  selected: string
  today: string
  onSelect: (key: string) => void
  renderCell: (key: string) => ReactNode
  describe: (key: string) => string
  showHolidays?: boolean
  disabled?: boolean
}

function MonthGrid({ year, month, selected, today, onSelect, renderCell, describe, disabled = false, showHolidays = true }: Props) {
  const { preferences } = useSettingsPreferences()
  const saturdayBlue = preferences.saturdayBlue
  const weekStartsOn = preferences.weekStartsOn
  const showLunar = preferences.lunarCalendar
  const cells = buildMonthCells(year, month, weekStartsOn)

  return (
    <div className="month">
      <div className="weekdays" aria-hidden="true">
        {weekdayOrder(WEEKDAYS, weekStartsOn).map((w, i) => {
          const weekday = weekColumnWeekday(i, weekStartsOn)
          return (
            <div key={w} className={weekday === 0 ? 'kr-red-date' : weekday === 6 ? (saturdayBlue ? 'kr-blue-date' : 'kr-red-date') : undefined}>{w}</div>
          )
        })}
      </div>
      <div className="days">
        {cells.map((cell) => {
          const day = getCalendarDay(cell.key, showHolidays)
          const { holiday } = day
          const lunar = showLunar ? lunarDateFor(cell.key) : null
          const isToday = cell.inMonth && cell.key === today
          const toneClass = dateToneClass(day, saturdayBlue, isToday)
          const numberClass = `cell-day${isToday ? ' today' : ''}${toneClass ? ` ${toneClass}` : ''}`
          const hasTone = dateToneClass(day, saturdayBlue) !== ''

          if (!cell.inMonth) return (
            <div key={cell.key} className="cell outside" aria-hidden="true" title={holiday ?? undefined}>
              <span className={`${numberClass}${hasTone ? ' opacity-65' : ''}`}>{cell.day}</span>
              {lunar && <span className="block text-[0.5625rem] leading-tight text-light-on-surface-variant dark:text-dark-on-surface-variant">음 {lunar.label}</span>}
            </div>
          )

          const dateLabel = [describe(cell.key), lunar?.fullLabel, holiday].filter(Boolean).join(', ')
          return (
            <button
              key={cell.key}
              type="button"
              className={cell.key === selected ? 'cell selected' : 'cell'}
              aria-pressed={cell.key === selected}
              aria-label={dateLabel}
              title={holiday || lunar ? dateLabel : undefined}
              aria-current={isToday ? 'date' : undefined}
              disabled={disabled}
              onClick={() => onSelect(cell.key)}
            >
              {holiday ? (
                <span className="flex w-full min-w-0 items-center justify-center gap-0.5">
                  <span className={numberClass}>{cell.day}</span>
                  <span aria-hidden="true" className="kr-red-date min-w-0 truncate text-[0.625rem]">{holiday}</span>
                </span>
              ) : <span className={numberClass}>{cell.day}</span>}
              {lunar && <span className="block text-[0.5625rem] leading-tight text-light-on-surface-variant dark:text-dark-on-surface-variant">음 {lunar.label}</span>}
              {renderCell(cell.key)}
            </button>
          )
        })}
      </div>
    </div>
  )
}

export default MonthGrid
