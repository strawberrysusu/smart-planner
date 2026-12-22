import { Fragment, useLayoutEffect, useMemo, useRef } from 'react'
import { koreanDate } from '../../dates'
import { getCalendarDay, calendarDateTone } from '../../holidayStore'
import { useSettingsPreferences } from '../../settingsPreferences'
import type { CalendarEvent, MemberConfig } from '../types/calendar'
import { agendaInProgress, monthAgenda, nextAgendaSlice } from '../utils/agenda'
import { lastCalendarDay } from '../utils/calendarBands'
import { formatEventSchedule, formatSliceTime, formatYearMonth, getEventColorClasses, getPrimaryMemberConfig, parseIsoDate } from '../utils/calendarUtils'
import { lunarDateFor } from '../../lunarCalendar'
import { minuteClock, type EventDaySlice } from '../utils/eventDay'
import { useEventQuickMenu, type OpenEventMenu } from './useEventQuickMenu'
import { useCalendarClock } from './useSeoulClock'
import { swatches } from '../../labelColors'
import './AgendaView.css'
import { tr, weekdayLabel } from '../../i18n'

interface AgendaViewProps {
  selectedDate: string
  onSelectDate: (iso: string) => void
  events: CalendarEvent[]
  selectedEventId?: string | null
  onSelectEvent?: (event: CalendarEvent, iso: string) => void
  onOpenEventMenu?: OpenEventMenu
  onCreateOnDate?: (iso: string) => void
  members?: MemberConfig[]
  showHolidays?: boolean
  readOnly?: boolean
  flushBottom?: boolean
  today?: string
}

const muted = 'text-light-on-surface-variant dark:text-dark-on-surface-variant'
const action = 'inline-flex min-h-10 items-center justify-center gap-1 rounded-full px-2 @sm:px-3 text-xs font-semibold hover:bg-light-surface-container dark:hover:bg-dark-surface-container'

function agendaPeriod({ event, date }: EventDaySlice) {
  const last = lastCalendarDay(event)
  if (last <= event.date) return null
  const day = (Date.parse(date) - Date.parse(event.date)) / 86400000 + 1
  const part = date === event.date ? 'start' : date === last ? 'end' : 'middle'
  return { part, label: tr('{0}일차{1}', day, part === 'end' ? tr(' · 마지막 날') : '') }
}

export function AgendaView({
  selectedDate, onSelectDate, events, selectedEventId, onSelectEvent, onOpenEventMenu, onCreateOnDate,
  members, showHolidays = true, readOnly = false, flushBottom = false, today: todayOverride,
}: AgendaViewProps) {
  const { preferences } = useSettingsPreferences()
  const saturdayBlue = preferences.saturdayBlue
  const showLunar = preferences.lunarCalendar
  const clock = useCalendarClock()
  const today = todayOverride ?? clock.date
  const month = selectedDate.slice(0, 7)
  const { days, count } = useMemo(() => monthAgenda(events, month), [events, month])
  const next = nextAgendaSlice(days, selectedDate, today, clock.minuteOfDay)
  const nextTime = next && (next.date > next.event.date ? tr('이어짐') : next.event.isAllDay ? tr('종일') : minuteClock(next.startMinute))
  const quickMenu = useEventQuickMenu(readOnly ? undefined : onOpenEventMenu)
  const create = readOnly ? undefined : onCreateOnDate
  const list = useRef<HTMLDivElement>(null)
  const anchor = useRef<HTMLElement>(null)
  const nextButton = useRef<HTMLButtonElement>(null)
  const firstButton = useRef<HTMLButtonElement>(null)
  const anchorDate = days.find(day => day.iso >= selectedDate)?.iso

  useLayoutEffect(() => {
    if (list.current) list.current.scrollTop = anchor.current?.offsetTop ?? 0
  }, [anchorDate, selectedDate])

  function jump(button: HTMLButtonElement | null) {
    if (!list.current || !button) return
    button.focus({ preventScroll: true })
    list.current.scrollTop = button === firstButton.current ? 0 : Math.max(0, button.offsetTop - 56)
  }

  const monthName = formatYearMonth(selectedDate)
  const addLabel = tr('{0} 일정 추가', koreanDate(selectedDate))
  if (!count) {
    return (
      <section aria-label={tr('{0} 스케줄', monthName)} className="flex-1 min-h-0 overflow-y-auto bg-light-surface-container-lowest dark:bg-dark-surface-container-lowest text-light-on-surface dark:text-dark-on-surface">
        <div className="flex min-h-full flex-col items-center justify-center gap-3 py-10 px-4 text-center">
          <span aria-hidden="true" className={`material-symbols-outlined text-4xl ${muted}`}>event_note</span>
          <h2 className="text-sm font-semibold">{tr('{0}월에 표시할 일정이 없어요', Number(month.slice(5)))}</h2>
          {create && (
            <button type="button" aria-label={addLabel} onClick={() => create(selectedDate)}
              className="mt-1 min-h-11 rounded-full px-5 text-sm font-semibold bg-light-ink text-light-on-ink dark:bg-dark-ink dark:text-dark-on-ink">
              {tr('{0}일에 일정 추가', Number(selectedDate.slice(8)))}
            </button>
          )}
        </div>
      </section>
    )
  }

  return (
    <section aria-label={tr('{0} 스케줄', monthName)} className="@container flex min-h-0 min-w-0 flex-1 flex-col bg-light-surface-container-lowest dark:bg-dark-surface-container-lowest text-light-on-surface dark:text-dark-on-surface">
      <header className="border-b border-light-outline-variant/70 dark:border-dark-outline-variant">
        <div className="mx-auto flex max-w-4xl flex-wrap items-center gap-1 px-3 py-1.5 @lg:px-6">
          <h2 className="mr-auto text-sm font-semibold tabular-nums">{tr('일정 {0}건', count)}</h2>
          <button type="button" className={`${action} ${muted}`} onClick={() => jump(firstButton.current)}>{tr('월 처음')}</button>
          {next && (
            <button type="button" className={`${action} bg-light-primary-soft dark:bg-dark-primary-soft text-light-primary dark:text-dark-primary`}
              aria-label={`${selectedDate === today ? tr('다음 일정') : tr('선택일부터 첫 일정')}: ${next.event.title}, ${koreanDate(next.date)} ${nextTime}`}
              title={selectedDate === today ? tr('다음 일정으로 이동') : tr('{0}부터 첫 일정으로 이동', koreanDate(selectedDate))}
              onClick={() => jump(nextButton.current)}>
              {selectedDate === today && tr('다음 ·')}
              <span className="tabular-nums">{tr('{0}일 {1}', Number(next.date.slice(8)), nextTime)}</span>
              <span aria-hidden="true" className="material-symbols-outlined text-base">arrow_forward</span>
            </button>
          )}
          {create && !days.some(day => day.iso === selectedDate) && (
            <button type="button" aria-label={addLabel} title={addLabel} className={`${action} ${muted}`} onClick={() => create(selectedDate)}>
              <span className="material-symbols-outlined text-lg" aria-hidden="true">add</span>
            </button>
          )}
        </div>
      </header>
      <div ref={list} className={`relative min-h-0 flex-1 overflow-y-auto ${flushBottom ? '' : 'pb-6'}`}>
        <div className="mx-auto max-w-4xl px-3 @lg:px-6">
          {days.map(({ iso, slices }, index) => {
            const day = getCalendarDay(iso, showHolidays)
            const { holiday } = day
            const { isRed, isBlue } = calendarDateTone(day, saturdayBlue)
            const toneClass = isRed ? 'kr-red-date' : isBlue ? 'kr-blue-date' : ''
            const filledToneClass = isRed ? 'kr-red-date-filled' : isBlue ? 'kr-blue-date-filled' : ''
            const date = koreanDate(iso)
            const lunar = showLunar ? lunarDateFor(iso) : null
            const dateLabel = [date, lunar?.fullLabel].filter(Boolean).join(', ')
            const isToday = iso === today
            const selected = iso === selectedDate
            return (
              <section key={iso} ref={iso === anchorDate ? anchor : null} aria-label={dateLabel}
                className="border-b border-light-outline-variant/70 dark:border-dark-outline-variant last:border-0 pb-3 pt-2 @2xl:grid @2xl:grid-cols-[11rem_minmax(0,1fr)] @2xl:gap-4 @2xl:py-4">
                <div className="flex items-start justify-between gap-1">
                  <h3 className="min-w-0 flex flex-wrap items-center gap-x-2 gap-y-1 pb-1">
                    <button type="button" ref={index === 0 ? firstButton : null} aria-label={dateLabel}
                      aria-pressed={selected} aria-current={isToday ? 'date' : undefined} onClick={() => onSelectDate(iso)}
                      className={`flex min-h-11 items-center gap-2 whitespace-nowrap rounded-full pr-1 ${toneClass || muted}`}>
                      <span className={`grid size-10 place-items-center rounded-full text-[1.25rem] font-medium leading-none tabular-nums ${isToday
                        ? `bg-light-primary dark:bg-dark-primary text-light-on-primary dark:text-dark-on-primary ${filledToneClass}`
                        : selected ? `bg-light-tertiary-container dark:bg-dark-tertiary text-light-on-tertiary dark:text-dark-on-tertiary ${filledToneClass}`
                          : 'bg-light-surface-container-low dark:bg-dark-surface-container-low'}`}>
                        {Number(iso.slice(8))}
                      </span>
                      <span className="font-label text-[0.75rem] font-medium uppercase">
                        {tr('{0}요일', weekdayLabel(parseIsoDate(iso).getDay()))}
                      </span>
                      {lunar && <span title={lunar.fullLabel} className={`text-xs font-normal tabular-nums ${muted}`}>음 {lunar.label}</span>}
                      {isToday && <span className="text-xs font-medium">{tr('오늘')}</span>}
                    </button>
                    {holiday && <span className="kr-red-date text-xs">{holiday}</span>}
                  </h3>
                  {create && (
                    <button type="button" aria-label={tr('{0} 일정 추가', date)} title={tr('{0} 일정 추가', date)} onClick={() => create(iso)}
                      className={`${action} size-11 shrink-0 ${muted}`}>
                      <span aria-hidden="true" className="material-symbols-outlined text-lg">add</span>
                    </button>
                  )}
                </div>
                <ul className="flex min-w-0 flex-col gap-1.5">
                  {slices.map(slice => {
                    const { event } = slice
                    const member = readOnly && members ? getPrimaryMemberConfig(event, members) : null
                    const active = selected && selectedEventId === event.id
                    const running = agendaInProgress(slice, today, clock.minuteOfDay)
                    const status = running ? tr('진행 중') : slice === next && selectedDate === today ? tr('다음##일정') : null
                    const schedule = formatEventSchedule(event)
                    const period = agendaPeriod(slice)
                    const continued = iso > event.date
                    const accent = continued && swatches[event.eventColor || event.customLabelColor || '']
                    const showRange = period && (!continued || index === 0)
                    const endTime = period?.part === 'end' && !event.isAllDay && !showRange && tr('{0} 종료', minuteClock(slice.endMinute))
                    const meta = [endTime, status, member?.name].filter(Boolean).join(' · ')
                    const joinNext = period && slice === slices.at(-1) && days[index + 1]?.slices[0].event.id === event.id
                    return (
                      <li key={event.id} className={joinNext ? '@2xl:flex @2xl:flex-1' : undefined}>
                        <button type="button" ref={slice === next ? nextButton : null} {...quickMenu(event)}
                          title={`${event.title} · ${schedule}`} aria-current={active ? 'true' : undefined}
                          data-agenda-part={period?.part} data-join-next={joinNext || undefined}
                          style={accent ? { '--agenda-accent': accent, color: 'inherit' } as React.CSSProperties : undefined}
                          onClick={() => { onSelectDate(iso); onSelectEvent?.(event, iso) }}
                          className={`flex min-h-14 w-full items-center gap-3 @max-[18rem]:flex-wrap @max-[18rem]:gap-y-1 rounded-lg px-3 py-2 text-left ${getEventColorClasses(event).compactCard} ${active ? 'ring-2 ring-light-ink dark:ring-dark-ink' : ''}`}>
                          <span className="sr-only">{date} {period && `${formatSliceTime(slice)} `}</span>
                          <span className={`shrink-0 ${period ? 'w-[calc(5.7rem+3px)]' : 'w-[6.7rem]'} @max-[18rem]:w-full text-[0.75rem] font-normal tabular-nums break-keep`}>{period?.label ?? formatSliceTime(slice)}</span>
                          <span className="min-w-0 flex-1 @max-[18rem]:basis-full [overflow-wrap:anywhere]">
                            <span className={`block text-[0.875rem] ${continued ? 'font-normal' : 'font-medium'}`}>{event.title}</span>
                            {continued && <span className="sr-only">{tr('전날부터 이어지는 일정')}</span>}
                            {showRange && <span className="block text-xs mt-0.5 text-pretty break-keep">
                              {/* 줄이 바뀌어도 '· 종일'만 따로 떨어지지 않게 시작과 끝을 각각 묶는다. */}
                              {schedule.split(' ~ ').map((part, i, all) => <Fragment key={i}><span className="inline-block">{part}{i < all.length - 1 && ' ~'}</span>{i < all.length - 1 && ' '}</Fragment>)}
                            </span>}
                            {meta && <span className="block text-xs mt-0.5">{meta}</span>}
                          </span>
                          {onSelectEvent && !continued && <span aria-hidden="true" className="hidden @sm:block @max-[18rem]:hidden! material-symbols-outlined text-lg shrink-0">chevron_right</span>}
                        </button>
                      </li>
                    )
                  })}
                </ul>
              </section>
            )
          })}
        </div>
      </div>
    </section>
  )
}
