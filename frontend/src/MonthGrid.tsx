// 이 파일 한눈에 보기: MonthGrid.tsx
// 기존 CalendarPage 의 한 달 달력에서 날짜 칸을 그려요. 현재 PlannerApp 의 월 보기는 ui/components/MonthView.tsx 를 써요.
// 대신 주말·공휴일을 판단하는 getCalendarDay 는 여러 달력에서 함께 사용해요.
//
// 예를 들어 1일이 화요일이면 먼저 지난달 일·월 두 칸이 흐리게 보여요. 이번 달 날짜 버튼을 누르면
// 이 파일이 onSelect 로 날짜를 보내고, CalendarPage 가 선택한 날의 일정 목록을 바꿔요.

// ReactNode 는 글자·버튼 등 React 가 화면에 그릴 수 있는 내용이에요.
import type { ReactNode } from 'react'
import { buildMonthCells, WEEKDAYS } from './dates'
import { getCalendarDay, dateToneClass } from './holidayStore'
import { useSettingsPreferences } from './settingsPreferences'
import { weekColumnWeekday, weekdayOrder } from './weekStart'
import { lunarDateFor } from './lunarCalendar'

// Props 는 달력 바깥에서 받아 온 값과 함수들의 모양이에요. ? 가 붙은 칸은 생략해도 돼요.
type Props = {
  year: number
  month: number // 0(1월) ~ 11(12월)
  selected: string // 고른 날짜 "2026-12-09"
  today: string
  // onSelect 는 선택을 전달하고, renderCell 은 날짜 아래에 보여 줄 내용, describe 는 읽어 줄 설명을 받아 와요.
  onSelect: (key: string) => void
  renderCell: (key: string) => ReactNode // 날짜 숫자 아래에 그릴 것 (라벨 등)
  describe: (key: string) => string // 화면 읽기 프로그램이 읽을 날짜 설명
  showHolidays?: boolean
  disabled?: boolean // true 면 날짜를 고르지 못한다 (저장하는 동안)
}

// month 는 0부터 세요. 12월을 보고 싶으면 11을 넘겨요. 저장 중 표시와 공휴일 표시는 기본값이 달라요.
// 한 달 달력. 내 캘린더와 팀 캘린더가 같이 쓴다
function MonthGrid({ year, month, selected, today, onSelect, renderCell, describe, disabled = false, showHolidays = true }: Props) {
  const { preferences } = useSettingsPreferences()
  const saturdayBlue = preferences.saturdayBlue
  const weekStartsOn = preferences.weekStartsOn
  const showLunar = preferences.lunarCalendar
  // dates.ts 가 이번 달과 양옆의 빈칸까지 설정한 시작 요일 기준 일주일 단위로 계산해 줘요.
  const cells = buildMonthCells(year, month, weekStartsOn)

  // 아래 HTML 모양의 코드가 JSX 예요. map 은 요일 이름을 반복해서 그린 뒤 날짜도 한 칸씩 그려요.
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
          // 한 날짜의 공휴일 이름과 빨간색 여부를 가져와요. 오늘인지와 사용자가 선택했는지는 따로 판단해요.
          const day = getCalendarDay(cell.key, showHolidays)
          const { holiday } = day
          const lunar = showLunar ? lunarDateFor(cell.key) : null
          const isToday = cell.inMonth && cell.key === today
          // 조건 ? A : B 로 적용할 모양의 이름을 골라 한 글에 이어 붙여요. 오늘인 동시에 주말일 수 있어요.
          const toneClass = dateToneClass(day, saturdayBlue, isToday)
          const numberClass = `cell-day${isToday ? ' today' : ''}${toneClass ? ` ${toneClass}` : ''}`
          const hasTone = dateToneClass(day, saturdayBlue) !== ''

          // 앞뒤 달은 클릭 동작이 없는 div 만 돌려줘요. return 은 지금 계산하는 이 한 칸을 여기서 끝내요.
          // 앞뒤 달의 날짜는 누를 수 없고 흐리게만 보인다
          if (!cell.inMonth) return (
            <div key={cell.key} className="cell outside" aria-hidden="true" title={holiday ?? undefined}>
              <span className={`${numberClass}${hasTone ? ' opacity-65' : ''}`}>{cell.day}</span>
              {lunar && <span className="block text-[0.5625rem] leading-tight text-light-on-surface-variant dark:text-dark-on-surface-variant">음 {lunar.label}</span>}
            </div>
          )

          // 이번 달은 button 으로 만들어요. 화면 읽기용 날짜 설명에 휴일 이름이 있으면 더해요.
          // 누르면 cell.key 전체를 건네요. 12라는 숫자만 보내면 어느 달의 12일인지 알 수 없기 때문이에요.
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
