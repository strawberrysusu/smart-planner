import React from 'react';
import { getKoreanDay } from '../../krCalendarDays';
import { TODAY_ISO } from '../data/seedEvents';
import { type CalendarEvent, type TaskItem } from '../types/calendar';
import { calculateDaySpoons, formatFullDate, formatSpoonCount, formatTime24h, getEventColorClasses, getMonthGridDates, getPrimaryMemberConfig, getSpoonMeterTone, parseIsoDate, WEEKDAY_LABELS } from '../utils/calendarUtils';

interface MonthViewProps {
  selectedDate: string;
  onSelectDate: (iso: string) => void;
  events: CalendarEvent[];
  tasks?: TaskItem[];
  showHolidays?: boolean;
  dailyCapacity: number;
  selectedEventId: string | null;
  onSelectEvent: (event: CalendarEvent) => void;
  onCreateOnDate: (iso: string) => void;
  onOpenScheduleForDate?: (iso: string) => void;
  /** true 면 아래쪽 여백(pb-24)을 두지 않는다. 팀 화면처럼 카드 안에 넣을 때 쓴다 */
  flushBottom?: boolean;
}

export const MonthView: React.FC<MonthViewProps> = ({
  selectedDate,
  onSelectDate,
  events,
  tasks = [],
  showHolidays = true,
  dailyCapacity,
  selectedEventId,
  onSelectEvent,
  onCreateOnDate,
  onOpenScheduleForDate,
  flushBottom = false,
}) => {
  const anchor = parseIsoDate(selectedDate);
  const cells = getMonthGridDates(anchor.getFullYear(), anchor.getMonth());

  return (
    <div
      className={`flex-1 flex flex-col min-w-0 min-h-0 bg-light-surface-container-lowest dark:bg-dark-surface-container-lowest overflow-y-auto ${
        flushBottom ? '' : 'pb-24'
      }`}
    >
      {/* Weekday Header */}
      <div className="grid grid-cols-7 border-b border-light-outline-variant dark:border-dark-outline-variant bg-light-surface dark:bg-dark-surface sticky top-0 z-10 shrink-0">
        {WEEKDAY_LABELS.map((day, idx) => (
          <div
            key={day}
            className={`py-2 text-center font-label text-label-sm border-r last:border-r-0 border-light-outline-variant/60 dark:border-dark-outline-variant/60 ${
              idx === 0 || idx === 6
                ? 'kr-red-date'
                : 'text-light-on-surface-variant dark:text-dark-on-surface-variant'
            }`}
          >
            {day}
          </div>
        ))}
      </div>

      {/* Month Cells */}
      <div className="flex-1 grid grid-cols-7 auto-rows-fr">
        {cells.map((cell, idx) => {
          const isToday = cell.iso === TODAY_ISO;
          const isSelected = cell.iso === selectedDate;
          const { holiday, isRed } = getKoreanDay(cell.iso, showHolidays);
          const dateLabel = formatFullDate(cell.iso) + (holiday ? `, ${holiday}` : '');
          const dayEvents = [...events]
            .filter((ev) => ev.date === cell.iso)
            .sort((a, b) => {
              if (Boolean(a.isAllDay) !== Boolean(b.isAllDay)) return a.isAllDay ? -1 : 1;
              return a.startTime.localeCompare(b.startTime);
            });
          const summary = calculateDaySpoons(events, cell.iso, dailyCapacity, tasks);
          const tone = getSpoonMeterTone(summary, dailyCapacity);
          const hasActivity = summary.drain > 0 || summary.recovery > 0;

          return (
            <div
              key={cell.iso}
              onClick={() => onSelectDate(cell.iso)}
              onDoubleClick={() => onCreateOnDate(cell.iso)}
              className={`min-h-[96px] lg:min-h-[116px] p-1.5 lg:p-2 border-b border-r border-light-outline-variant/70 dark:border-dark-outline-variant/70 flex flex-col gap-1 cursor-pointer transition-colors ${
                (idx + 1) % 7 === 0 ? 'border-r-0' : ''
              } ${
                !cell.inMonth
                  ? 'bg-light-surface-bright/80 dark:bg-dark-surface-bright/70 opacity-65'
                  : isToday
                    ? 'bg-light-surface-container-low dark:bg-dark-surface-container-low'
                    : 'bg-light-surface-container-lowest dark:bg-dark-surface-container-lowest hover:bg-light-surface-container-low/60 dark:hover:bg-dark-surface-container-low/60'
              } ${
                isSelected ? 'ring-1 ring-inset ring-light-primary dark:ring-dark-primary' : ''
              }`}
            >
              <div className="flex items-center justify-between gap-1">
                <button
                  type="button"
                  onClick={(e) => {
                    e.stopPropagation();
                    onSelectDate(cell.iso);
                  }}
                  aria-label={dateLabel}
                  title={holiday ? dateLabel : undefined}
                  aria-pressed={isSelected}
                  aria-current={isToday ? 'date' : undefined}
                  className={`font-title text-label-sm lg:text-title-sm tabular-nums w-6 h-6 rounded-full flex items-center justify-center shrink-0 ${
                    isToday
                      ? 'bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink'
                      : isSelected
                        ? 'ring-1 ring-light-ink dark:ring-dark-ink text-light-on-surface dark:text-dark-on-surface'
                        : 'text-light-on-surface dark:text-dark-on-surface'
                  } ${isRed ? (isToday ? 'kr-red-date kr-red-date-filled' : 'kr-red-date') : ''}`}
                >
                  {cell.dayNum}
                </button>
                {holiday && (
                  <span aria-hidden="true" title={holiday} className="kr-red-date min-w-0 flex-1 truncate font-label text-[10px]">
                    {holiday}
                  </span>
                )}

                {hasActivity && (
                  <div className="flex items-center gap-1 min-w-0">
                    <div className="hidden sm:block w-8 lg:w-10 h-1.5 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high overflow-hidden">
                      <div
                        className={`h-full rounded-full ${tone.barGradientClass}`}
                        style={{ width: `${summary.percent}%` }}
                      />
                    </div>
                    <span className={`font-mono text-[10px] lg:text-mono-sm tabular-nums ${tone.textClass}`}>
                      {summary.drain - summary.recovery < 0
                        ? `-${formatSpoonCount(Math.abs(Math.round((summary.drain - summary.recovery) * 10) / 10))}`
                        : `${formatSpoonCount(summary.netLoad)}/${dailyCapacity}`}
                    </span>
                  </div>
                )}
              </div>

              <div className="flex flex-col gap-1 overflow-hidden">
                {dayEvents.slice(0, 3).map((ev) => {
                  const colorClasses = getEventColorClasses(ev);
                  const member = getPrimaryMemberConfig(ev);
                  const isFocused = ev.id === selectedEventId;
                  // 시간은 칩 바로 위(칩 밖)에 24시 기준으로 따로 적고, 칩 안에는 제목을 자르지 않고 다 보여 준다
                  return (
                    <div key={ev.id} className="flex flex-col">
                      {!ev.isAllDay && (
                        <span className="self-end font-mono text-[10px] leading-none tabular-nums mb-0.5 text-light-on-surface-variant dark:text-dark-on-surface-variant">
                          {formatTime24h(ev.startTime)}
                        </span>
                      )}
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          onSelectDate(cell.iso);
                          onSelectEvent(ev);
                        }}
                        title={ev.isAllDay ? ev.title : `${formatTime24h(ev.startTime)} ${ev.title}`}
                        className={`w-full text-left px-1.5 py-0.5 rounded-sm font-label text-[11px] leading-tight flex items-start justify-between gap-1 hover:opacity-90 transition-opacity ${colorClasses.chip} ${
                          isFocused ? 'ring-1 ring-light-ink dark:ring-dark-ink' : ''
                        }`}
                      >
                        <span className="min-w-0 whitespace-normal break-words">{ev.title}</span>
                        {member?.avatarText && (
                          <span className="hidden sm:inline font-mono text-[9px] opacity-80 shrink-0">
                            {member.avatarText}
                          </span>
                        )}
                      </button>
                    </div>
                  );
                })}
                {dayEvents.length > 3 && (
                  <button
                    type="button"
                    onClick={(e) => {
                      e.stopPropagation();
                      onSelectDate(cell.iso);
                      onOpenScheduleForDate?.(cell.iso);
                    }}
                    className="text-left font-mono text-[11px] text-light-on-surface-variant dark:text-dark-on-surface-variant hover:text-light-primary dark:hover:text-dark-primary px-1"
                  >
                    +{dayEvents.length - 3}개 더보기
                  </button>
                )}
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
};
