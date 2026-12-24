import { minuteClock, slicesForDay, spoonsForSlice } from '../utils/eventDay';
import { weekCards } from '../utils/weekCards';
import './WeekTimeGrid.css';
import { WeekOverlapGroup } from './WeekOverlapGroup';
import { laneInsets } from '../utils/timeLanes';
import React, { useLayoutEffect, useRef, useState } from 'react';
import { getCalendarDay, dateToneClass } from '../../holidayStore';
import { useSettingsPreferences } from '../../settingsPreferences';
import type { DayLabel } from '../../types';
import { customLabelsByDate } from '../data/serverEvents';
import { useEventQuickMenu, type OpenEventMenu } from './useEventQuickMenu';
import { CalendarBands } from './CalendarBands';
import { calendarBands } from '../utils/calendarBands';
import { suggestedWalk, walkInDaytime } from '../utils/suggestedWalk';
import { useCalendarClock } from './useSeoulClock';
import { type CalendarEvent, type EnergyLayer, type TaskItem } from '../types/calendar';
import { calculateDaySpoons, formatFullDate, formatHour12h, formatMonthDay, formatSignedSpoons, formatSpoonCount, formatEventSchedule, formatSliceTime, formatTime12h, getEventColorClasses, getSpoonMeterTone, getWeekDates, isoWeekNumber, parseIsoDate, timeToMinutes } from '../utils/calendarUtils';
import { lunarDisplay } from '../../lunarCalendar';
import { tr, weekdayLabel } from '../../i18n';

interface WeekTimeGridProps {
  selectedDate: string;
  dates?: string[];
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

export const WeekTimeGrid: React.FC<WeekTimeGridProps> = ({
  selectedDate,
  dates,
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
  const quickMenu = useEventQuickMenu(onOpenEventMenu);
  const { date: today, minuteOfDay, timeZone } = useCalendarClock();
  const weekDates = dates ?? getWeekDates(selectedDate, preferences.weekStartsOn);
  const dayCount = weekDates.length;
  const fullWeek = dayCount === 7;
  const shortRange = dayCount < 7;
  const denseRange = dayCount > 9;
  const compactRange = dayCount >= 8 && !denseRange;
  const timetable = dayCount === 1
    ? tr('일간 시간표')
    : dayCount === 2
      ? tr('2일 시간표')
      : dayCount === 3
        ? tr('3일 시간표')
        : fullWeek
          ? tr('주간 시간표')
          : tr('{0}일 시간표', dayCount);
  const columns = fullWeek
    ? 'grid-cols-[38px_repeat(7,minmax(0,1fr))] md:grid-cols-[4.5rem_repeat(7,minmax(0,1fr))]'
    : '';
  const minDayWidth = dayCount >= 15 ? 40 : dayCount >= 8 ? 52 : dayCount >= 4 ? 96 : 0;
  // '오전 10시'가 큰 글자에서도 잘리지 않게 시간 칸은 글자 크기를 따라간다.
  const axis = shortRange ? '4.5rem' : 'var(--time-axis, 64px)';
  const gridStyle = fullWeek ? undefined : { gridTemplateColumns: `${axis} repeat(${dayCount}, minmax(0, 1fr))` };
  const rangeStyle = minDayWidth > 0 ? { minWidth: `calc(${axis} + ${dayCount * minDayWidth}px)` } : undefined;
  const rangeClass = fullWeek ? 'full-week pb-2' : denseRange ? 'dense-days pb-2' : compactRange ? 'multi-days pb-2' : 'pb-2';
  const scroller = useRef<HTMLDivElement>(null);
  const selectedHeader = useRef<HTMLButtonElement>(null);

  const weekStart = weekDates[0];
  const firstDay = useRef<HTMLDivElement>(null);
  const [dayWidth, setDayWidth] = useState(87);
  useLayoutEffect(() => {
    const day = firstDay.current;
    if (!day) return;
    const measure = () => {
      const width = day.getBoundingClientRect().width - 1;
      if (width > 0) setDayWidth(width);
    };
    measure();
    if (typeof ResizeObserver === 'undefined') return;
    const observer = new ResizeObserver(measure);
    observer.observe(day);
    return () => observer.disconnect();
  }, [weekStart]);

  useLayoutEffect(() => {
    const viewport = scroller.current;
    const day = selectedHeader.current;
    if (!viewport || !day) return;
    const reveal = () => {
      const bounds = viewport.getBoundingClientRect();
      const cell = day.getBoundingClientRect();
      const timeWidth = day.parentElement?.firstElementChild?.clientWidth ?? 0;
      const left = bounds.left + timeWidth;
      if (cell.left < left || cell.right > bounds.right) {
        viewport.scrollLeft += (cell.left + cell.right - left - bounds.right) / 2;
      }
    };
    reveal();
    if (typeof ResizeObserver === 'undefined') return;
    const observer = new ResizeObserver(reveal);
    observer.observe(viewport);
    return () => observer.disconnect();
  }, [selectedDate]);

  const visibleEvents = events.filter((ev) => visibleLayers[ev.layer]);
  const badges = customLabelsByDate(visibleEvents, dayLabels);
  const days = new Map(weekDates.map(iso => [iso, slicesForDay(visibleEvents, iso)]));
  const includesToday = weekDates.includes(today);
  let chartStart = includesToday && minuteOfDay < 360 ? 0 : 360;
  let chartEnd = includesToday && minuteOfDay >= 1410 ? 1440 : 1410;
  for (const slices of days.values()) for (const slice of slices) {
    if (slice.event.isAllDay) continue;
    chartStart = Math.min(chartStart, Math.floor(slice.startMinute / 60) * 60);
    if (slice.endMinute > 1410 || slice.startMinute >= 1410) chartEnd = 1440;
  }
  const startHour = chartStart / 60;
  const hours = Array.from({ length: 24 - startHour }, (_, i) => startHour + i);
  const walk = suggestedWalk(selectedDate, timeZone);
  const walkStart = timeToMinutes(walk.startTime);
  const walkEnd = timeToMinutes(walk.endTime);
  const walkTime = `${formatTime12h(walk.startTime)} – ${formatTime12h(walk.endTime)}`;
  const showSuggestedWalk = !walkAdded && visibleLayers.recovery && walkInDaytime(walk) &&
    (selectedDate > today || (selectedDate === today && minuteOfDay < walkStart)) &&
    !days.get(selectedDate)!.some(s => !s.event.isAllDay && s.startMinute < walkEnd && s.endMinute > walkStart);

  return (
    <div ref={scroller} data-time-grid data-day-count={dayCount} role="region" aria-label={timetable}
      onScroll={({ currentTarget }) => currentTarget.style.setProperty('--week-scroll-x', `${currentTarget.scrollLeft}px`)}
      className="flex-1 min-w-0 min-h-0 overflow-auto overscroll-contain bg-light-surface-container-lowest dark:bg-dark-surface-container-lowest">
      <div className={rangeClass} style={rangeStyle}>
        <div className="sticky top-0 z-40">
          <div className={`grid ${columns} border-b border-light-outline-variant/50 dark:border-dark-outline-variant/60 bg-light-surface dark:bg-dark-surface`} style={gridStyle}>
            <div className="week-axis sticky left-0 z-10 bg-light-surface dark:bg-dark-surface py-2 flex items-end justify-center border-r border-light-outline-variant/40 dark:border-dark-outline-variant/50">
              <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                {preferences.weekNumbers && fullWeek ? tr('{0}주차', isoWeekNumber(weekDates)) : tr('시간')}
              </span>
            </div>

            {weekDates.map((iso, idx) => {
              const d = parseIsoDate(iso);
              const day = getCalendarDay(iso, showHolidays);
              const { holiday } = day;
              const toneClass = dateToneClass(day, saturdayBlue);
              const badge = badges.get(iso);
              const lunar = showLunar ? lunarDisplay(iso, preferences.language) : null;
              const dateLabel = [formatFullDate(iso), lunar?.fullLabel, holiday, badge?.name].filter(Boolean).join(' · ');
              const dayNum = d.getDate();
              const dayLabel = weekdayLabel(d.getDay());
              const isToday = iso === today;
              const isSelected = iso === selectedDate;
              const summary = calculateDaySpoons(events, iso, dailyCapacity, tasks);
              const tone = getSpoonMeterTone(summary, dailyCapacity);

              const netStress = Math.round((summary.drain - summary.recovery) * 10) / 10;
              const spoonText =
                netStress < 0
                  ? `-${formatSpoonCount(Math.abs(netStress))}`
                  : formatSpoonCount(summary.netLoad);

              const dateDescription = `${dateLabel} · ${tone.label} (${spoonText}/${dailyCapacity})`;

              return (
                <button
                  key={iso}
                  ref={isSelected ? selectedHeader : undefined}
                  type="button"
                  onClick={() => onSelectDate(iso)}
                  aria-label={dateDescription}
                  aria-current={isToday ? 'date' : undefined}
                  aria-pressed={isSelected}
                  title={dateDescription}
                  className={`week-heading py-2 px-1.5 lg:px-2 flex flex-col items-center gap-1 transition-colors ${
                    idx < weekDates.length - 1 ? 'border-r border-light-outline-variant/40 dark:border-dark-outline-variant/50' : ''
                  } ${
                    isToday || isSelected
                      ? 'bg-light-surface-container-low dark:bg-dark-surface-container-low'
                      : 'hover:bg-light-surface-container-low/60 dark:hover:bg-dark-surface-container-low/60'
                  }`}
                >
                  <div className="week-date flex items-center gap-1 lg:gap-1.5">
                    <span
                      className={`font-label text-label-sm font-medium uppercase ${
                        toneClass || (isToday
                          ? 'text-light-tertiary dark:text-dark-tertiary'
                          : 'text-light-on-surface-variant dark:text-dark-on-surface-variant')
                      }`}
                    >
                      {dayLabel}
                    </span>
                    <span
                      className={`week-day-number whitespace-nowrap font-title text-[1.25rem] md:text-[1.5rem] font-medium md:font-normal leading-none tabular-nums size-9 grid place-items-center shrink-0 ${
                        isToday
                          ? 'bg-light-primary dark:bg-dark-primary text-light-on-primary dark:text-dark-on-primary rounded-full'
                          : isSelected
                            ? 'bg-light-tertiary-container dark:bg-dark-tertiary text-light-on-tertiary dark:text-dark-on-tertiary rounded-full'
                            : 'text-light-on-surface dark:text-dark-on-surface'
                      } ${dateToneClass(day, saturdayBlue, isToday || isSelected)}`}
                    >
                      {dayNum}
                    </span>
                  </div>
                  {lunar && (
                    <span aria-hidden="true" title={lunar.fullLabel}
                      className="font-label text-[0.5rem] leading-none tabular-nums whitespace-nowrap text-light-on-surface-variant dark:text-dark-on-surface-variant">
                      {tr('음 {0}', lunar.label)}
                    </span>
                  )}

                  <div className="week-meter w-full max-w-[68px] lg:max-w-[84px] flex items-center gap-1 lg:gap-1.5">
                    <div className="flex-1 h-1.5 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high overflow-hidden">
                      <div
                        className={`h-full rounded-full transition-all duration-surface-enter ${tone.barGradientClass}`}
                        style={{ width: `${summary.percent}%` }}
                      />
                    </div>
                    <span className={`font-mono text-mono-sm tabular-nums ${tone.textClass}`}>
                      {spoonText}
                    </span>
                  </div>
                </button>
              );
            })}
          </div>

          <div className={`grid ${columns} border-b border-light-outline-variant/50 dark:border-dark-outline-variant/60 bg-light-surface dark:bg-dark-surface`} style={gridStyle}>
            <div className="week-axis sticky left-0 z-10 bg-light-surface dark:bg-dark-surface py-1.5 pr-2 lg:pr-gutter-sm flex items-center justify-end border-r border-light-outline-variant/40 dark:border-dark-outline-variant/50">
              <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant whitespace-nowrap">
                {tr('종일')}
              </span>
            </div>

            <div className="week-bands">
              <CalendarBands dates={weekDates} bands={calendarBands(visibleEvents, weekDates, 'allDay').bands}
                selectedEventId={selectedEventId} quickMenu={quickMenu} onSelectEvent={onSelectEvent} />
            </div>
          </div>
        </div>

        <div className={`grid ${columns} relative min-h-[1050px]`} style={gridStyle}>
          <div className="sticky left-0 z-30 border-r border-light-outline-variant/40 dark:border-dark-outline-variant/50 bg-light-surface dark:bg-dark-surface">
            {hours.map((hr, i) => (
              <div
                key={hr}
                className={`${
                  i === hours.length - 1 && chartEnd === 1410 ? 'h-[30px]' : 'h-[60px]'
                } week-axis pr-2 lg:pr-gutter-sm ${i === 0 ? 'pt-1' : ''} flex items-start justify-end`}
              >
                <span
                  className={`font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums whitespace-nowrap ${
                    i > 0 ? '-translate-y-2' : ''
                  }`}
                >
                  {shortRange ? formatHour12h(hr) : (
                    <>
                      <span className="week-hour-long">{formatHour12h(hr)}</span>
                      <span className="week-hour-short">{minuteClock(hr * 60)}</span>
                    </>
                  )}
                </span>
              </div>
            ))}
          </div>

          {weekDates.map((iso, idx) => {
            const weekday = parseIsoDate(iso).getDay();
            const isWeekend = weekday === 0 || weekday === 6;
            const isToday = iso === today;
            const dayEvents = weekCards(days.get(iso)!, dayWidth);

            return (
              <div
                key={iso}
                ref={idx === 0 ? firstDay : undefined}
                className={`relative ${
                  idx < weekDates.length - 1 ? 'border-r border-light-outline-variant/40 dark:border-dark-outline-variant/50' : ''
                } ${isWeekend ? 'bg-light-surface-bright dark:bg-dark-surface-bright' : ''}`}
              >
                {hours.map((hr, i) => (
                  <button
                    key={hr}
                    data-slot={iso + '-' + hr}
                    type="button"
                    aria-label={tr('{0} {1}에 일정 추가', formatMonthDay(iso), formatHour12h(hr))}
                    onClick={() => onCreateAtSlot(iso, hr)}
                    className={`block w-full text-left ${
                      i === hours.length - 1 && chartEnd === 1410 ? 'h-[30px]' : 'h-[60px]'
                    } border-b border-light-outline-variant/40 dark:border-dark-outline-variant/40 hover:bg-light-surface-container-low/40 dark:hover:bg-dark-surface-container-low/40 transition-colors`}
                  />
                ))}

                {isToday && (
                  <div
                    role="img"
                    aria-label={timeZone === 'Asia/Seoul' ? tr('서울 현재 시각 {0}', minuteClock(minuteOfDay)) : `${timeZone} ${minuteClock(minuteOfDay)}`}
                    style={{ top: `${(minuteOfDay - chartStart) * HOUR_HEIGHT / 60}px` }}
                    className="absolute left-0 right-0 z-10 -translate-y-1/2 flex items-center pointer-events-none"
                  >
                    <div className="w-2 h-2 rounded-full bg-light-tertiary dark:bg-dark-tertiary -ml-1" />
                    <div className="flex-1 h-0.5 bg-light-tertiary dark:bg-dark-tertiary" />
                  </div>
                )}

                {dayEvents.map(card => {
                  if ('slices' in card) {
                    return <WeekOverlapGroup key={card.slices[0].event.id} group={card}
                      chartStart={chartStart} chartEnd={chartEnd} selectedEventId={selectedEventId}
                      onSelectEvent={onSelectEvent} onOpenEventMenu={onOpenEventMenu} />;
                  }
                  const { slice, column, columns, limit } = card;
                  const { event: ev } = slice;
                  const startMins = Math.max(chartStart, slice.startMinute);
                  const endMins = Math.min(chartEnd, slice.endMinute);
                  const rawDurationMins = Math.max(15, endMins - startMins);
                  const topPx = ((startMins - startHour * 60) / 60) * HOUR_HEIGHT;
                  const heightPx = Math.min((Math.min(limit, chartEnd) - startMins) / 60 * HOUR_HEIGHT, Math.max(22, ((endMins - startMins) / 60) * HOUR_HEIGHT - 2));

                  const tier: 'micro' | 'short' | 'standard' | 'tall' =
                    rawDurationMins <= 35
                      ? 'micro'
                      : heightPx < 54
                        ? 'short'
                        : heightPx < 84
                          ? 'standard'
                          : 'tall';

                  const isSelected = ev.id === selectedEventId;
                  const colorClasses = getEventColorClasses(ev);
                  const ringClass = isSelected ? 'ring-2 ring-light-ink dark:ring-dark-ink' : '';
                  const dailySpoons = spoonsForSlice(slice);
                  const tooltip = tr('{0} · {1} · 이날 {2} 점', ev.title, formatEventSchedule(ev), formatSignedSpoons(dailySpoons));
                  const openUpward = startMins >= 20 * 60;
                  const alignRight = idx >= weekDates.length - (shortRange ? 1 : 2);

                  return (
                    <div
                      key={ev.id}
                      style={{ ...laneInsets(column, columns), top: `${topPx}px`, height: `${heightPx}px` }}
                      className="absolute left-1 right-1 group/ev hover:z-30 focus-within:z-30"
                    >
                      <div
                        {...quickMenu(ev)}
                        role="button"
                        tabIndex={0}
                        title={tooltip}
                        aria-label={tooltip}
                        onClick={(e) => {
                          e.stopPropagation();
                          onSelectEvent(ev, iso);
                        }}
                        onKeyDown={(e) => {
                          if (e.key === 'Enter' || e.key === ' ') {
                            e.preventDefault();
                            onSelectEvent(ev, iso);
                          }
                        }}
                        className={`event-card w-full h-full transition-all duration-state-change cursor-pointer overflow-clip text-left ${
                          columns > 1
                            ? `rounded-sm px-1 py-0.5 flex flex-col ${colorClasses.compactCard}`
                            : tier === 'micro'
                              ? `rounded-sm px-1.5 py-0 flex items-center gap-1 ${colorClasses.compactCard}`
                              : tier === 'short'
                                ? `rounded px-2 py-0.5 flex flex-col justify-center gap-0.5 ${colorClasses.card}`
                                : tier === 'standard'
                                  ? `rounded px-2 lg:px-2.5 py-1 flex flex-col justify-between gap-0.5 ${colorClasses.card}`
                                  : `rounded px-2 lg:px-2.5 py-1.5 flex flex-col justify-between gap-0.5 ${colorClasses.card}`
                        } ${ringClass}`}
                      >
                        {columns > 1 ? (
                          <>
                            <span className="sticky top-0 text-[0.75rem] font-medium leading-tight break-all line-clamp-2">{ev.important && '★ '}{ev.title}</span>
                            {heightPx >= 50 && <span className="font-mono text-[0.75rem] font-medium truncate">{formatSliceTime(slice)}</span>}
                          </>
                        ) : tier === 'micro' && (
                          <>
                            <span className="font-title text-[0.75rem] leading-[1.3] font-medium truncate flex-1 min-w-0">
                              {ev.important && '★ '}{ev.title}
                            </span>
                            <span className="font-mono text-[0.75rem] font-medium leading-[1.2] tabular-nums opacity-80 shrink-0 hidden xl:inline">
                              {formatSignedSpoons(dailySpoons)}
                            </span>
                          </>
                        )}

                        {columns === 1 && tier === 'short' && (
                          <>
                            <div className="flex items-center justify-between gap-1 min-w-0">
                              <span className="font-title text-[0.75rem] leading-[1.25] font-medium truncate min-w-0">
                                {ev.important && '★ '}{ev.title}
                              </span>
                              <span
                                className="material-symbols-outlined text-[12px] shrink-0 hidden lg:inline-block opacity-85"
                                aria-hidden="true"
                              >
                                {ev.icon}
                              </span>
                            </div>
                            <span className="font-mono text-[0.75rem] font-medium leading-[1.2] tabular-nums opacity-90 truncate">
                              {minuteClock(slice.startMinute)} · {formatSignedSpoons(dailySpoons)}
                            </span>
                          </>
                        )}

                        {columns === 1 && tier === 'standard' && (
                          <>
                            <div className="flex items-start justify-between gap-1 min-w-0">
                              <span className="font-title text-[0.75rem] leading-[0.9375rem] font-medium break-keep line-clamp-2 min-w-0">
                                {ev.important && '★ '}{ev.title}
                              </span>
                              <span
                                className="material-symbols-outlined text-[13px] shrink-0 hidden lg:inline-block opacity-85 mt-0.5"
                                aria-hidden="true"
                              >
                                {ev.icon}
                              </span>
                            </div>
                            <span className="font-mono text-[0.75rem] font-medium leading-[1rem] tabular-nums opacity-90 truncate shrink-0">
                              {tr('{0} · {1} 점', minuteClock(slice.startMinute), formatSignedSpoons(dailySpoons))}
                            </span>
                          </>
                        )}

                        {columns === 1 && tier === 'tall' && (
                          <>
                            <div className="sticky top-1 flex flex-col gap-0.5 min-w-0">
                              <div className="flex items-start justify-between gap-1 min-w-0">
                                <span className="font-title text-[0.75rem] leading-[1rem] font-medium break-keep line-clamp-2 min-w-0">
                                  {ev.important && '★ '}{ev.title}
                                </span>
                                <span
                                  className="material-symbols-outlined text-[13px] shrink-0 hidden lg:inline-block opacity-85 mt-0.5"
                                  aria-hidden="true"
                                >
                                  {ev.icon}
                                </span>
                              </div>
                              <span className="font-mono text-[0.75rem] font-medium leading-[0.875rem] tabular-nums opacity-90 truncate">
                                {formatSliceTime(slice)}
                              </span>
                            </div>
                            <span className="font-mono text-[0.75rem] font-medium leading-[1rem] tabular-nums opacity-95 truncate shrink-0">
                              {tr('{0} 점', formatSignedSpoons(dailySpoons))}
                            </span>
                          </>
                        )}
                      </div>

                      {(tier === 'micro' || tier === 'short') && (
                        <div
                          className={`week-preview hidden group-hover/ev:flex group-focus-within/ev:flex flex-col gap-0.5 absolute z-40 w-max min-w-[168px] max-w-[230px] p-2 rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container-high border border-light-outline-variant dark:border-dark-outline-variant shadow-lg pointer-events-none ${
                            openUpward ? 'bottom-full mb-1' : 'top-full mt-1'
                          } ${alignRight ? 'right-0' : 'left-0'}`}
                        >
                          <div className="flex items-center gap-1.5">
                            <span className={`px-1.5 py-0.5 rounded-sm font-mono text-[0.625rem] leading-none shrink-0 ${colorClasses.badge}`}>
                              {formatSignedSpoons(dailySpoons)}
                            </span>
                            <span className="font-title text-[0.75rem] leading-[1.3] font-semibold text-light-on-surface dark:text-dark-on-surface break-keep">
                              {ev.important && '★ '}{ev.title}
                            </span>
                          </div>
                          <span className="font-mono text-[0.75rem] text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                            {formatSliceTime(slice)}
                          </span>
                        </div>
                      )}
                    </div>
                  );
                })}

                {showSuggestedWalk && iso === selectedDate && (
                  <div
                    style={{
                      top: `${(walkStart - chartStart) * HOUR_HEIGHT / 60}px`,
                      height: `${Math.max(22, (walkEnd - walkStart) * HOUR_HEIGHT / 60 - 2)}px`,
                    }}
                    className="absolute left-1 right-1 group/ev hover:z-30 focus-within:z-30"
                  >
                    <button
                      type="button"
                      title={timeZone !== 'Asia/Seoul' ? `${walkTime} · ${tr('20분 리프레시 산책')}` : tr('추천: 20분 산책 · {0} 오후 3:30 – 오후 3:50 (-1.5 점)', formatMonthDay(selectedDate))}
                      onClick={(e) => {
                        e.stopPropagation();
                        onAcceptSuggestedWalk();
                      }}
                      className="w-full h-full pr-1.5 py-0 rounded-sm bg-light-surface-container-lowest dark:bg-dark-surface-container text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft border border-dashed border-light-tertiary dark:border-dark-tertiary hover:bg-light-tertiary-soft dark:hover:bg-dark-tertiary-soft transition-colors duration-state-change flex items-center gap-1.5 text-left overflow-hidden"
                    >
                      <span className="w-[3px] self-stretch bg-light-tertiary dark:bg-dark-tertiary shrink-0" aria-hidden="true" />
                      <span className="font-title text-[0.75rem] leading-[1.3] font-medium text-light-tertiary dark:text-dark-tertiary truncate flex-1 min-w-0">
                        {tr('+ 20분 산책 추천')}
                      </span>
                      <span className="font-mono text-[0.75rem] font-medium leading-[1.2] text-light-tertiary dark:text-dark-tertiary tabular-nums shrink-0 hidden xl:inline">
                        -1.5
                      </span>
                    </button>

                    <div className="week-preview hidden group-hover/ev:flex group-focus-within/ev:flex flex-col gap-0.5 absolute left-0 top-full mt-1 z-40 w-max min-w-[172px] max-w-[230px] p-2 rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container-high border border-light-outline-variant dark:border-dark-outline-variant shadow-lg pointer-events-none">
                      <div className="flex items-center gap-1.5">
                        <span className="px-1.5 py-0.5 rounded-sm font-mono text-[0.625rem] leading-none bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-tertiary dark:text-dark-tertiary shrink-0">
                          -1.5
                        </span>
                        <span className="font-title text-[12px] leading-[1.3] font-semibold text-light-on-surface dark:text-dark-on-surface">
                          {timeZone === 'Asia/Seoul' ? tr('오후 20분 리프레시 산책') : tr('20분 리프레시 산책')}
                        </span>
                      </div>
                      <span className="font-mono text-[0.75rem] text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                        {timeZone === 'Asia/Seoul' ? tr('오후 3:30 – 오후 3:50 · 클릭하여 추가') : walkTime}
                      </span>
                    </div>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      </div>
    </div>
  );
};
