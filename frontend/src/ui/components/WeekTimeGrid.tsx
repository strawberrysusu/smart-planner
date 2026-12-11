import { minuteClock, slicesForDay, spoonsForSlice } from '../utils/eventDay';
import React from 'react';
import { getKoreanDay } from '../../krCalendarDays';
import { SUGGESTED_WALK_EVENT, TODAY_ISO } from '../data/seedEvents';
import { type CalendarEvent, type EnergyLayer, type TaskItem } from '../types/calendar';
import { calculateDaySpoons, formatFullDate, formatHour12h, formatMonthDay, formatSignedSpoons, formatSpoonCount, formatEventSchedule, formatSliceTime, getEventColorClasses, getSpoonMeterTone, getWeekDates, parseIsoDate, timeToMinutes, WEEKDAY_LABELS } from '../utils/calendarUtils';

interface WeekTimeGridProps {
  selectedDate: string;
  showHolidays?: boolean;
  onSelectDate: (iso: string) => void;
  events: CalendarEvent[];
  tasks?: TaskItem[];
  visibleLayers: Record<EnergyLayer, boolean>;
  dailyCapacity: number;
  selectedEventId: string | null;
  onSelectEvent: (event: CalendarEvent, iso: string) => void;
  onCreateAtSlot: (dateIso: string, hour: number) => void;
  walkAdded: boolean;
  onAcceptSuggestedWalk: () => void;
}

const HOUR_HEIGHT = 60; // 1px per minute for true timebox proportions

export const WeekTimeGrid: React.FC<WeekTimeGridProps> = ({
  selectedDate,
  showHolidays = true,
  onSelectDate,
  events,
  tasks = [],
  visibleLayers,
  dailyCapacity,
  selectedEventId,
  onSelectEvent,
  onCreateAtSlot,
  walkAdded,
  onAcceptSuggestedWalk,
}) => {
  const weekDates = getWeekDates(selectedDate);

  const visibleEvents = events.filter((ev) => visibleLayers[ev.layer]);
  const days = new Map(weekDates.map(iso => [iso, slicesForDay(visibleEvents, iso)]));
  // Keep the usual 06:00–23:30 view, extending it for early or late appointments this week.
  let chartStart = 360, chartEnd = 1410;
  for (const slices of days.values()) for (const slice of slices) {
    if (slice.event.isAllDay) continue;
    chartStart = Math.min(chartStart, Math.floor(slice.startMinute / 60) * 60);
    if (slice.endMinute > 1410 || slice.startMinute >= 1410) chartEnd = 1440;
  }
  const startHour = chartStart / 60;
  const hours = Array.from({ length: 24 - startHour }, (_, i) => startHour + i);
  const showSuggestedWalk = !walkAdded && visibleLayers.recovery && weekDates.includes(SUGGESTED_WALK_EVENT.date);

  return (
    <div className="flex-1 flex flex-col min-w-0 bg-light-surface-container-lowest dark:bg-dark-surface-container-lowest">
      {/* Day Column Headers */}
      <div className="grid grid-cols-[64px_repeat(7,minmax(0,1fr))] lg:grid-cols-[72px_repeat(7,minmax(0,1fr))] border-b border-light-outline-variant/50 dark:border-dark-outline-variant/60 bg-light-surface dark:bg-dark-surface sticky top-14 md:top-16 z-20">
        <div className="py-2 flex items-end justify-center border-r border-light-outline-variant/40 dark:border-dark-outline-variant/50">
          <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
            시간
          </span>
        </div>

        {weekDates.map((iso, idx) => {
          const d = parseIsoDate(iso);
          const { isRed, holiday } = getKoreanDay(iso, showHolidays);
          const dateLabel = `${formatFullDate(iso)}${holiday ? ` · ${holiday}` : ''}`;
          const dayNum = d.getDate();
          const dayLabel = WEEKDAY_LABELS[d.getDay()];
          const isToday = iso === TODAY_ISO;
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
              type="button"
              onClick={() => onSelectDate(iso)}
              aria-label={dateDescription}
              aria-current={isToday ? 'date' : undefined}
              aria-pressed={isSelected}
              title={dateDescription}
              className={`py-2 px-1.5 lg:px-2 flex flex-col items-center gap-1 transition-colors ${
                idx < 6 ? 'border-r border-light-outline-variant/40 dark:border-dark-outline-variant/50' : ''
              } ${
                isToday || isSelected
                  ? 'bg-light-surface-container-low dark:bg-dark-surface-container-low'
                  : 'hover:bg-light-surface-container-low/60 dark:hover:bg-dark-surface-container-low/60'
              }`}
            >
              <div className="flex items-center gap-1 lg:gap-1.5">
                <span
                  className={`font-label text-label-sm ${isToday ? 'font-semibold' : ''} ${
                    isRed ? 'kr-red-date' : isToday
                      ? 'text-light-tertiary dark:text-dark-tertiary'
                      : 'text-light-on-surface-variant dark:text-dark-on-surface-variant'
                  }`}
                >
                  {dayLabel}
                </span>
                <span
                  className={`font-title text-title-sm lg:text-title-md tabular-nums ${
                    isToday
                      ? 'bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink px-2 py-0.5 rounded-full text-title-sm'
                      : isSelected
                        ? 'ring-1 ring-light-ink dark:ring-dark-ink text-light-on-surface dark:text-dark-on-surface px-2 py-0.5 rounded-full text-title-sm'
                        : 'text-light-on-surface dark:text-dark-on-surface'
                  } ${isRed ? (isToday ? 'kr-red-date kr-red-date-filled' : 'kr-red-date') : ''}`}
                >
                  {dayNum}
                </span>
              </div>

              <div className="w-full max-w-[68px] lg:max-w-[84px] flex items-center gap-1 lg:gap-1.5">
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

      {/* All-Day Row */}
      <div className="grid grid-cols-[64px_repeat(7,minmax(0,1fr))] lg:grid-cols-[72px_repeat(7,minmax(0,1fr))] border-b border-light-outline-variant/50 dark:border-dark-outline-variant/60 bg-light-surface dark:bg-dark-surface">
        <div className="py-1.5 pr-2 lg:pr-gutter-sm flex items-center justify-end border-r border-light-outline-variant/40 dark:border-dark-outline-variant/50">
          <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant whitespace-nowrap">
            종일
          </span>
        </div>

        {weekDates.map((iso, idx) => {
          const isWeekend = idx === 0 || idx === 6;
          const allDayEvents = days.get(iso)!.filter(({ event }) => event.isAllDay);
          return (
            <div
              key={iso}
              className={`py-1 px-1 min-h-[28px] flex flex-col gap-1 justify-center ${
                idx < 6 ? 'border-r border-light-outline-variant/40 dark:border-dark-outline-variant/50' : ''
              } ${isWeekend ? 'bg-light-surface-bright dark:bg-dark-surface-bright' : ''}`}
            >
              {allDayEvents.map(({ event: ev }) => {
                const colorClasses = getEventColorClasses(ev);
                return (
                  <button
                    key={ev.id}
                    type="button"
                    onClick={() => onSelectEvent(ev, iso)}
                    title={`${ev.title} · ${formatEventSchedule(ev)}`}
                    className={`w-full text-left px-1.5 lg:px-2 py-0.5 rounded-sm font-label text-label-sm truncate hover:opacity-90 transition-opacity ${colorClasses.chip}`}
                  >
                    {ev.title}
                  </button>
                );
              })}
            </div>
          );
        })}
      </div>

      {/* Time Grid (6:00 AM – 11:00 PM) */}
      <div className="flex-1 overflow-y-auto pb-28">
        <div className="grid grid-cols-[64px_repeat(7,minmax(0,1fr))] lg:grid-cols-[72px_repeat(7,minmax(0,1fr))] relative min-h-[1050px]">
          {/* Time Gutter */}
          <div className="border-r border-light-outline-variant/40 dark:border-dark-outline-variant/50 bg-light-surface dark:bg-dark-surface">
            {hours.map((hr, i) => (
              <div
                key={hr}
                className={`${
                  i === hours.length - 1 && chartEnd === 1410 ? 'h-[30px]' : 'h-[60px]'
                } pr-2 lg:pr-gutter-sm ${i === 0 ? 'pt-1' : ''} flex items-start justify-end`}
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

          {/* 7 Day Columns */}
          {weekDates.map((iso, idx) => {
            const isWeekend = idx === 0 || idx === 6;
            const isToday = iso === TODAY_ISO;
            const dayEvents = days.get(iso)!.filter(({ event }) => !event.isAllDay);

            return (
              <div
                key={iso}
                className={`relative ${
                  idx < 6 ? 'border-r border-light-outline-variant/40 dark:border-dark-outline-variant/50' : ''
                } ${isWeekend ? 'bg-light-surface-bright dark:bg-dark-surface-bright' : ''}`}
              >
                {/* Clickable Hour Slots */}
                {hours.map((hr, i) => (
                  <button
                    key={hr}
                    type="button"
                    aria-label={`${formatMonthDay(iso)} ${formatHour12h(hr)}에 일정 추가`}
                    onClick={() => onCreateAtSlot(iso, hr)}
                    className={`block w-full text-left ${
                      i === hours.length - 1 && chartEnd === 1410 ? 'h-[30px]' : 'h-[60px]'
                    } border-b border-light-outline-variant/40 dark:border-dark-outline-variant/40 hover:bg-light-surface-container-low/40 dark:hover:bg-dark-surface-container-low/40 transition-colors`}
                  />
                ))}

                {/* Current Time Indicator (10:45 AM on Today) */}
                {isToday && (
                  <div
                    style={{ top: `${((10 * 60 + 45 - startHour * 60) / 60) * HOUR_HEIGHT}px` }}
                    className="absolute left-0 right-0 z-10 flex items-center pointer-events-none"
                  >
                    <div className="w-2 h-2 rounded-full bg-light-tertiary dark:bg-dark-tertiary -ml-1" />
                    <div className="flex-1 h-0.5 bg-light-tertiary dark:bg-dark-tertiary" />
                  </div>
                )}

                {/* Scheduled Events — Duration-Specific Box Treatments with Clean Overflow */}
                {dayEvents.map((slice) => {
                  const { event: ev } = slice;
                  const startMins = Math.max(chartStart, slice.startMinute);
                  const endMins = Math.min(chartEnd, slice.endMinute);
                  const rawDurationMins = Math.max(15, endMins - startMins);
                  const topPx = ((startMins - startHour * 60) / 60) * HOUR_HEIGHT;
                  const heightPx = Math.min((chartEnd - startMins) / 60 * HOUR_HEIGHT, Math.max(22, ((endMins - startMins) / 60) * HOUR_HEIGHT - 2));

                  // Distinct templates by duration:
                  // - micro (<= 35m, e.g. 15m buffer, 20m walk, 30m yoga): single-row left-accented compact strip
                  // - short (36–52m, e.g. 45m stretching): two-row compact block with tight safe padding
                  // - standard (53–83m, e.g. 60m): two-line title + footer metadata
                  // - tall (>= 84m, e.g. 90m+): full block with title, full time range & spoons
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
                  const tooltip = `${ev.title} · ${formatEventSchedule(ev)} · 이날 ${formatSignedSpoons(dailySpoons)} 스푼`;
                  const openUpward = startMins >= 20 * 60;
                  const alignRight = idx >= 5;

                  return (
                    <div
                      key={ev.id}
                      style={{ top: `${topPx}px`, height: `${heightPx}px` }}
                      className="absolute left-1 right-1 group/ev hover:z-30 focus-within:z-30"
                    >
                      <div
                        role="button"
                        tabIndex={0}
                        title={tooltip}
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
                          tier === 'micro'
                            ? `rounded-sm px-1.5 py-0 flex items-center gap-1 ${colorClasses.compactCard}`
                            : tier === 'short'
                              ? `rounded px-2 py-0.5 flex flex-col justify-center gap-0.5 ${colorClasses.card}`
                              : tier === 'standard'
                                ? `rounded px-2 lg:px-2.5 py-1 flex flex-col justify-between gap-0.5 ${colorClasses.card}`
                                : `rounded px-2 lg:px-2.5 py-1.5 flex flex-col justify-between gap-0.5 ${colorClasses.card}`
                        } ${ringClass}`}
                      >
                        {tier === 'micro' && (
                          <>
                            <span className="font-title text-[11px] leading-[1.3] font-semibold truncate flex-1 min-w-0">
                              {ev.title}
                            </span>
                            <span className="font-mono text-[10px] leading-[1.2] tabular-nums opacity-80 shrink-0 hidden xl:inline">
                              {formatSignedSpoons(dailySpoons)}
                            </span>
                          </>
                        )}

                        {tier === 'short' && (
                          <>
                            <div className="flex items-center justify-between gap-1 min-w-0">
                              <span className="font-title text-[11.5px] leading-[1.25] font-semibold truncate min-w-0">
                                {ev.title}
                              </span>
                              <span
                                className="material-symbols-outlined text-[12px] shrink-0 hidden lg:inline-block opacity-85"
                                aria-hidden="true"
                              >
                                {ev.icon}
                              </span>
                            </div>
                            <span className="font-mono text-[10px] leading-[1.2] tabular-nums opacity-90 truncate">
                              {minuteClock(slice.startMinute)} · {formatSignedSpoons(dailySpoons)}
                            </span>
                          </>
                        )}

                        {tier === 'standard' && (
                          <>
                            <div className="flex items-start justify-between gap-1 min-w-0">
                              <span className="font-title text-[12px] leading-[15px] font-semibold break-keep line-clamp-2 min-w-0">
                                {ev.title}
                              </span>
                              <span
                                className="material-symbols-outlined text-[13px] shrink-0 hidden lg:inline-block opacity-85 mt-0.5"
                                aria-hidden="true"
                              >
                                {ev.icon}
                              </span>
                            </div>
                            <span className="font-mono text-[10.5px] leading-[13px] tabular-nums opacity-90 truncate shrink-0">
                              {minuteClock(slice.startMinute)} · {formatSignedSpoons(dailySpoons)} 스푼
                            </span>
                          </>
                        )}

                        {tier === 'tall' && (
                          <>
                            <div className="sticky top-1 flex flex-col gap-0.5 min-w-0">
                              <div className="flex items-start justify-between gap-1 min-w-0">
                                <span className="font-title text-[12.5px] leading-[16px] font-semibold break-keep line-clamp-2 min-w-0">
                                  {ev.title}
                                </span>
                                <span
                                  className="material-symbols-outlined text-[13px] shrink-0 hidden lg:inline-block opacity-85 mt-0.5"
                                  aria-hidden="true"
                                >
                                  {ev.icon}
                                </span>
                              </div>
                              <span className="font-mono text-[10.5px] leading-[14px] tabular-nums opacity-90 truncate">
                                {formatSliceTime(slice)}
                              </span>
                            </div>
                            <span className="font-mono text-[10.5px] leading-[13px] tabular-nums opacity-95 truncate shrink-0">
                              {formatSignedSpoons(dailySpoons)} 스푼
                            </span>
                          </>
                        )}
                      </div>

                      {/* Clean Hover/Focus Floating Detail Card for Micro & Short Boxes */}
                      {(tier === 'micro' || tier === 'short') && (
                        <div
                          className={`hidden group-hover/ev:flex group-focus-within/ev:flex flex-col gap-0.5 absolute z-40 w-max min-w-[168px] max-w-[230px] p-2 rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container-high border border-light-outline-variant dark:border-dark-outline-variant shadow-lg pointer-events-none ${
                            openUpward ? 'bottom-full mb-1' : 'top-full mt-1'
                          } ${alignRight ? 'right-0' : 'left-0'}`}
                        >
                          <div className="flex items-center gap-1.5">
                            <span className={`px-1.5 py-0.5 rounded-sm font-mono text-[10px] leading-none shrink-0 ${colorClasses.badge}`}>
                              {formatSignedSpoons(dailySpoons)}
                            </span>
                            <span className="font-title text-[12px] leading-[1.3] font-semibold text-light-on-surface dark:text-dark-on-surface break-keep">
                              {ev.title}
                            </span>
                          </div>
                          <span className="font-mono text-[10.5px] text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                            {formatSliceTime(slice)}
                          </span>
                        </div>
                      )}
                    </div>
                  );
                })}

                {/* Suggested Recovery Ghost Card on Wed Dec 9 (Compact 20-min Strip Treatment) */}
                {showSuggestedWalk && iso === SUGGESTED_WALK_EVENT.date && (
                  <div
                    style={{
                      top: `${((timeToMinutes(SUGGESTED_WALK_EVENT.startTime) - startHour * 60) / 60) * HOUR_HEIGHT}px`,
                      height: `${Math.max(
                        22,
                        ((timeToMinutes(SUGGESTED_WALK_EVENT.endTime) -
                          timeToMinutes(SUGGESTED_WALK_EVENT.startTime)) /
                          60) *
                          HOUR_HEIGHT -
                          2
                      )}px`,
                    }}
                    className="absolute left-1 right-1 group/ev hover:z-30 focus-within:z-30"
                  >
                    <button
                      type="button"
                      title="추천: 20분 산책 · 오후 3:30 – 오후 3:50 (-1.5 스푼)"
                      onClick={(e) => {
                        e.stopPropagation();
                        onAcceptSuggestedWalk();
                      }}
                      className="w-full h-full pr-1.5 py-0 rounded-sm bg-light-surface-container-lowest dark:bg-dark-surface-container text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft border border-dashed border-light-tertiary dark:border-dark-tertiary hover:bg-light-tertiary-soft dark:hover:bg-dark-tertiary-soft transition-colors duration-state-change flex items-center gap-1.5 text-left overflow-hidden"
                    >
                      <span className="w-[3px] self-stretch bg-light-tertiary dark:bg-dark-tertiary shrink-0" aria-hidden="true" />
                      <span className="font-title text-[11px] leading-[1.3] font-semibold text-light-tertiary dark:text-dark-tertiary truncate flex-1 min-w-0">
                        + 20분 산책 추천
                      </span>
                      <span className="font-mono text-[10px] leading-[1.2] text-light-tertiary dark:text-dark-tertiary tabular-nums shrink-0 hidden xl:inline">
                        -1.5
                      </span>
                    </button>

                    <div className="hidden group-hover/ev:flex group-focus-within/ev:flex flex-col gap-0.5 absolute left-0 top-full mt-1 z-40 w-max min-w-[172px] max-w-[230px] p-2 rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container-high border border-light-outline-variant dark:border-dark-outline-variant shadow-lg pointer-events-none">
                      <div className="flex items-center gap-1.5">
                        <span className="px-1.5 py-0.5 rounded-sm font-mono text-[10px] leading-none bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-tertiary dark:text-dark-tertiary shrink-0">
                          -1.5
                        </span>
                        <span className="font-title text-[12px] leading-[1.3] font-semibold text-light-on-surface dark:text-dark-on-surface">
                          오후 20분 리프레시 산책
                        </span>
                      </div>
                      <span className="font-mono text-[10.5px] text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                        오후 3:30 – 오후 3:50 · 클릭하여 추가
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
