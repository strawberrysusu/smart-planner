import { minuteClock, slicesForDay, spoonsForSlice } from '../utils/eventDay';
import { laneInsets, timeLanes } from '../utils/timeLanes';
import React, { useEffect, useRef } from 'react';
import { getCalendarDay, dateToneClass } from '../../holidayStore';
import { useSettingsPreferences } from '../../settingsPreferences';
import type { DayLabel } from '../../types';
import { customLabelsByDate } from '../data/serverEvents';
import { useEventQuickMenu, type OpenEventMenu } from './useEventQuickMenu';
import { CustomDayBadge } from './CustomDayBadge';
import { suggestedWalk, walkInDaytime } from '../utils/suggestedWalk';
import { useCalendarClock } from './useSeoulClock';
import { type CalendarEvent, type EnergyLayer, type TaskItem } from '../types/calendar';
import { calculateDaySpoons, formatFullDate, formatHour12h, formatMonthDay, formatSignedSpoons, formatEventSchedule, formatSliceTime, formatTime12h, getEventColorClasses, getSpoonMeterTone, formatSpoonCount, parseIsoDate, timeToMinutes } from '../utils/calendarUtils';
import { lunarDisplay } from '../../lunarCalendar';
import { tr, weekdayLabel } from '../../i18n';

interface MobileDayViewProps {
  selectedDate: string;
  showHolidays?: boolean;
  onSelectDate: (iso: string) => void;
  events: CalendarEvent[];
  dayLabels?: DayLabel[];
  tasks?: TaskItem[];
  visibleLayers: Record<EnergyLayer, boolean>;
  dailyCapacity: number;
  selectedEventId: string | null;
  onSelectEvent: (event: CalendarEvent, iso: string) => void;
  onOpenEventMenu?: OpenEventMenu;
  onCreateAtSlot: (dateIso: string, hour: number) => void;
  walkAdded: boolean;
  onAcceptSuggestedWalk: () => void;
}

const HOUR_HEIGHT = 60;

export const MobileDayView: React.FC<MobileDayViewProps> = ({
  selectedDate,
  showHolidays = true,
  onSelectDate,
  events,
  dayLabels,
  tasks = [],
  visibleLayers,
  dailyCapacity,
  selectedEventId,
  onSelectEvent,
  onOpenEventMenu,
  onCreateAtSlot,
  walkAdded,
  onAcceptSuggestedWalk,
}) => {
  const { preferences } = useSettingsPreferences();
  const saturdayBlue = preferences.saturdayBlue;
  const showLunar = preferences.lunarCalendar;
  const largestText = preferences.textSize === 'xlarge';
  const quickMenu = useEventQuickMenu(onOpenEventMenu);
  const { date: today, minuteOfDay, timeZone } = useCalendarClock();
  const scrollRef = useRef<HTMLDivElement | null>(null);
  const hours = Array.from({ length: 24 }, (_, i) => i);

  useEffect(() => {
    if (scrollRef.current) {
      scrollRef.current.scrollTop = 420;
    }
  }, []);

  const visibleEvents = events.filter((ev) => visibleLayers[ev.layer]);
  const slices = slicesForDay(visibleEvents, selectedDate);
  const allDayEvents = slices.filter(({ event }) => event.isAllDay);
  const dayEvents = timeLanes(slices);
  const walk = suggestedWalk(selectedDate, timeZone);
  const walkStart = timeToMinutes(walk.startTime);
  const walkEnd = timeToMinutes(walk.endTime);
  const walkTime = `${formatTime12h(walk.startTime)} – ${formatTime12h(walk.endTime)}`;
  const showSuggestedWalk = !walkAdded && visibleLayers.recovery && walkInDaytime(walk) &&
    (selectedDate > today || (selectedDate === today && minuteOfDay < walkStart)) &&
    !dayEvents.some(({ slice }) => slice.startMinute < walkEnd && slice.endMinute > walkStart);
  const isToday = selectedDate === today;
  const date = parseIsoDate(selectedDate);
  const day = getCalendarDay(selectedDate, showHolidays);
  const selectedHoliday = day.holiday;
  const lunar = showLunar ? lunarDisplay(selectedDate, preferences.language) : null;
  const summary = calculateDaySpoons(events, selectedDate, dailyCapacity, tasks);
  const tone = getSpoonMeterTone(summary, dailyCapacity);
  const dateLabel = [formatFullDate(selectedDate), lunar?.fullLabel, selectedHoliday, tone.label].filter(Boolean).join(' · ');
  const badge = customLabelsByDate(visibleEvents, dayLabels).get(selectedDate);

  return (
    <div role="region" aria-label={tr('일간 시간표')} className="flex-1 flex flex-col min-h-0 bg-light-surface-container-lowest dark:bg-dark-surface-container-lowest relative">
      <div className="day-heading border-b border-light-outline-variant/50 dark:border-dark-outline-variant/60 bg-light-surface dark:bg-dark-surface px-2 py-2 shrink-0 z-20">
        <div className="flex items-center justify-between gap-3 max-w-4xl mx-auto px-1">
          <button type="button" onClick={() => onSelectDate(selectedDate)}
            aria-current={isToday ? 'date' : undefined} aria-pressed={true}
            aria-label={dateLabel} title={dateLabel}
            className="flex items-center gap-2 min-h-11 rounded-lg px-1 hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high">
            <span className={`font-title text-[1.5rem] font-medium leading-none tabular-nums size-10 rounded-full grid place-items-center ${
              isToday
                ? 'bg-light-primary dark:bg-dark-primary text-light-on-primary dark:text-dark-on-primary'
                : 'bg-light-tertiary-container dark:bg-dark-tertiary text-light-on-tertiary dark:text-dark-on-tertiary'
            } ${dateToneClass(day, saturdayBlue, true)}`}>
              {date.getDate()}
            </span>
            <span className={`font-label text-label-sm font-medium uppercase ${dateToneClass(day, saturdayBlue)}`}>
              {weekdayLabel(date.getDay())}
            </span>
            {lunar && <span title={lunar.fullLabel} className="text-xs">{tr('음 {0}', lunar.label)}</span>}
          </button>
          <div className="flex items-center gap-2" title={tone.label}>
            <div className="w-16 h-1.5 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high overflow-hidden">
              <div className={`h-full rounded-full ${tone.barGradientClass}`} style={{ width: `${summary.percent}%` }} />
            </div>
            <span className="font-mono text-mono-sm tabular-nums">{formatSpoonCount(summary.netLoad)} / {dailyCapacity}</span>
          </div>
        </div>
        {badge && (
          <div className="max-w-4xl mx-auto mt-1.5 px-1">
            <CustomDayBadge label={badge} />
          </div>
        )}
        {selectedHoliday && (
          <p className="max-w-4xl mx-auto mt-1.5 px-1 font-label text-label-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
            {tr('선택한 공휴일: {0}', selectedHoliday)}
          </p>
        )}
      </div>

      {allDayEvents.length > 0 && (
        <div className="day-all-day border-b border-light-outline-variant/50 dark:border-dark-outline-variant/60 bg-light-surface dark:bg-dark-surface px-3 py-1.5 flex items-center gap-2 shrink-0">
          <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant shrink-0">
            {tr('종일')}
          </span>
          <div className="flex flex-wrap gap-1.5 min-w-0">
            {allDayEvents.map(({ event: ev }) => {
              const colorClasses = getEventColorClasses(ev);
              return (
                <button
                  key={ev.id}
                  type="button"
                  {...quickMenu(ev)}
                  onClick={() => onSelectEvent(ev, selectedDate)}
                  className={`px-2 py-0.5 rounded-sm font-label text-[12px] truncate ${colorClasses.chip}`}
                >
                  {ev.important && '★ '}{ev.title}
                </button>
              );
            })}
          </div>
        </div>
      )}

      <div ref={scrollRef} className="flex-1 overflow-y-auto pb-2">
        <div className="grid grid-cols-[4.5rem_1fr] relative min-h-[1440px]">
          <div className="border-r border-light-outline-variant/40 dark:border-dark-outline-variant/50 bg-light-surface dark:bg-dark-surface">
            {hours.map((hr, i) => (
              <div
                key={hr}
                className={`h-[60px] pr-2 ${i === 0 ? 'pt-1' : ''} flex items-start justify-end`}
              >
                <span
                  className={`font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums whitespace-nowrap ${
                    i > 0 ? '-translate-y-2' : ''
                  }`}
                >
                  {formatHour12h(hr)}
                </span>
              </div>
            ))}
          </div>

          <div className="relative">
            {hours.map((hr) => (
              <button
                key={hr}
                type="button"
                aria-label={tr('{0} {1}에 일정 추가', formatMonthDay(selectedDate), formatHour12h(hr))}
                onClick={() => onCreateAtSlot(selectedDate, hr)}
                className="block w-full h-[60px] border-b border-light-outline-variant/40 dark:border-dark-outline-variant/40 hover:bg-light-surface-container-low/40 dark:hover:bg-dark-surface-container-low/40 transition-colors"
              />
            ))}

            {isToday && (
              <div
                role="img"
                aria-label={timeZone === 'Asia/Seoul' ? tr('서울 현재 시각 {0}', minuteClock(minuteOfDay)) : `${timeZone} ${minuteClock(minuteOfDay)}`}
                style={{ top: `${minuteOfDay * HOUR_HEIGHT / 60}px` }}
                className="absolute left-0 right-0 z-10 -translate-y-1/2 flex items-center pointer-events-none"
              >
                <div className="w-2.5 h-2.5 rounded-full bg-light-tertiary dark:bg-dark-tertiary -ml-1.5" />
                <div className="flex-1 h-0.5 bg-light-tertiary dark:bg-dark-tertiary" />
              </div>
            )}

            {dayEvents.map(({ slice, column, columns, limit }) => {
              const { event: ev, startMinute: startMins, endMinute: endMins } = slice;
              const rawDurationMins = Math.max(15, endMins - startMins);
              const topPx = (startMins / 60) * HOUR_HEIGHT;
              const heightPx = Math.min((limit - startMins) / 60 * HOUR_HEIGHT, Math.max(22, ((endMins - startMins) / 60) * HOUR_HEIGHT - 2));
              const isMicro = rawDurationMins <= 35;
              // 가장 큰 글자에서는 한 시간 칸에 두 줄이 들어가지 않는다.
              const isCompact = !isMicro && heightPx < (largestText ? 80 : 54);
              const isSelected = ev.id === selectedEventId;
              const menu = quickMenu(ev);

              const colorClasses = getEventColorClasses(ev);
              const ringClass = isSelected ? 'ring-2 ring-light-ink dark:ring-dark-ink' : '';
              const dailySpoons = spoonsForSlice(slice);
              const tooltip = tr('{0} · {1} · 이날 {2} 점', ev.title, formatEventSchedule(ev), formatSignedSpoons(dailySpoons));

              return (
                <div
                  key={ev.id}
                  {...menu}
                  role="button"
                  tabIndex={0}
                  title={tooltip}
                  onClick={(e) => {
                    e.stopPropagation();
                    onSelectEvent(ev, selectedDate);
                  }}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter' || e.key === ' ') {
                      e.preventDefault();
                      onSelectEvent(ev, selectedDate);
                    }
                  }}
                  style={{ ...menu.style, ...laneInsets(column, columns), top: `${topPx}px`, height: `${heightPx}px` }}
                  className={`event-card absolute left-2 right-2 transition-all duration-state-change flex justify-between gap-2 cursor-pointer overflow-clip ${
                    columns > 1
                      ? `px-1 py-0.5 rounded-sm flex-col ${colorClasses.compactCard}`
                      : isMicro
                        ? `px-2.5 py-0 rounded-sm flex-row items-center ${colorClasses.compactCard}`
                        : isCompact
                          ? `px-3 py-0.5 rounded flex-row items-center ${colorClasses.card}`
                          : `px-3 py-1.5 rounded flex-col ${colorClasses.card}`
                  } ${ringClass}`}
                >
                  {columns > 1 ? (
                    <>
                      <span className="sticky top-0 text-[0.75rem] font-medium leading-tight truncate">{ev.important && '★ '}{ev.title}</span>
                      {heightPx >= (largestText ? 72 : 50) && <span className="font-mono text-[0.75rem] font-medium truncate">{formatSliceTime(slice)}</span>}
                    </>
                  ) : isMicro ? (
                    <>
                      <div className="flex items-center gap-1.5 min-w-0">
                        <span className="material-symbols-outlined text-[14px] shrink-0 opacity-85" aria-hidden="true">
                          {ev.icon}
                        </span>
                        <span className="font-title text-[0.75rem] leading-[1.3] font-medium truncate">{ev.important && '★ '}{ev.title}</span>
                      </div>
                      <span className="font-mono text-[0.75rem] font-medium leading-[1.2] tabular-nums shrink-0 opacity-90 whitespace-nowrap">
                        {minuteClock(slice.startMinute)} · {formatSignedSpoons(dailySpoons)}
                      </span>
                    </>
                  ) : isCompact ? (
                    <>
                      <div className="flex items-center gap-2 min-w-0">
                        <span className="material-symbols-outlined text-[15px] shrink-0 opacity-90" aria-hidden="true">
                          {ev.icon}
                        </span>
                        <span className="font-title text-[0.75rem] leading-[1.3] font-medium truncate">{ev.important && '★ '}{ev.title}</span>
                      </div>
                      <span className={`${largestText ? 'max-md:hidden ' : ''}font-mono text-mono-sm font-medium leading-[1.2] tabular-nums shrink-0 opacity-95 whitespace-nowrap`}>
                        {minuteClock(slice.startMinute)} · {formatSignedSpoons(dailySpoons)}
                      </span>
                    </>
                  ) : (
                    <>
                      <div className="sticky top-1 flex items-center justify-between gap-2 min-w-0">
                        <span className="font-title text-[0.75rem] leading-[1.3] font-medium break-keep truncate">{ev.important && '★ '}{ev.title}</span>
                        <span className="material-symbols-outlined text-[16px] shrink-0 opacity-90" aria-hidden="true">
                          {ev.icon}
                        </span>
                      </div>
                      <div className="flex items-center justify-between gap-2 min-w-0">
                        <span className="font-mono text-mono-sm font-medium tabular-nums opacity-90 truncate">
                          {formatSliceTime(slice)}
                        </span>
                        <span className="font-mono text-mono-sm font-medium tabular-nums opacity-95 shrink-0 whitespace-nowrap">
                          {tr('{0} 점', formatSignedSpoons(dailySpoons))}
                        </span>
                      </div>
                    </>
                  )}
                </div>
              );
            })}

            {showSuggestedWalk && (
              <button
                type="button"
                title={timeZone !== 'Asia/Seoul' ? `${walkTime} · ${tr('20분 리프레시 산책')}` : tr('추천: 20분 산책 · {0} 오후 3:30 – 오후 3:50 (-1.5 점)', formatMonthDay(selectedDate))}
                onClick={(e) => {
                  e.stopPropagation();
                  onAcceptSuggestedWalk();
                }}
                style={{
                  top: `${walkStart * HOUR_HEIGHT / 60}px`,
                  height: `${Math.max(22, (walkEnd - walkStart) * HOUR_HEIGHT / 60 - 2)}px`,
                }}
                className="absolute left-2 right-2 pr-2.5 py-0 rounded-sm bg-light-surface-container-lowest dark:bg-dark-surface-container text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft border border-dashed border-light-tertiary dark:border-dark-tertiary hover:bg-light-tertiary-soft dark:hover:bg-dark-tertiary-soft transition-colors flex items-center justify-between gap-2 text-left overflow-hidden"
              >
                <div className="flex items-center gap-1.5 min-w-0 h-full">
                  <span className="w-[3px] self-stretch bg-light-tertiary dark:bg-dark-tertiary shrink-0" aria-hidden="true" />
                  <span className="material-symbols-outlined text-[14px] text-light-tertiary dark:text-dark-tertiary shrink-0" aria-hidden="true">
                    add_circle
                  </span>
                  <span className="font-title text-[12px] leading-[1.3] font-medium text-light-tertiary dark:text-dark-tertiary truncate">
                    {timeZone === 'Asia/Seoul' ? tr('추천: 오후 20분 리프레시 산책') : tr('20분 리프레시 산책')}
                  </span>
                </div>
                <span className="font-mono text-[0.75rem] font-medium leading-[1.2] tabular-nums shrink-0 whitespace-nowrap">
                  {timeZone === 'Asia/Seoul' ? tr('오후 3:30 · -1.5 점') : `${formatTime12h(walk.startTime)} · ${tr('{0} 점', '-1.5')}`}
                </span>
              </button>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};
