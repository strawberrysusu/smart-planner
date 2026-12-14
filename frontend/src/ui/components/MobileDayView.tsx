import React, { useEffect, useRef } from 'react';
import { SUGGESTED_WALK_EVENT, TODAY_ISO } from '../data/seedEvents';
import { eventSourceMeta } from '../data/eventSource';
import { type CalendarEvent, type EnergyLayer, type TaskItem } from '../types/calendar';
import { calculateDaySpoons, formatHour12h, formatMonthDay, formatSignedSpoons, formatTime12h, getEventColorClasses, getSpoonMeterTone, getWeekDates, parseIsoDate, timeToMinutes, WEEKDAY_LABELS } from '../utils/calendarUtils';

interface MobileDayViewProps {
  selectedDate: string;
  onSelectDate: (iso: string) => void;
  events: CalendarEvent[];
  tasks?: TaskItem[];
  visibleLayers: Record<EnergyLayer, boolean>;
  dailyCapacity: number;
  selectedEventId: string | null;
  onSelectEvent: (event: CalendarEvent) => void;
  onCreateAtSlot: (dateIso: string, hour: number) => void;
  walkAdded: boolean;
  onAcceptSuggestedWalk: () => void;
}

const HOUR_HEIGHT = 60;

export const MobileDayView: React.FC<MobileDayViewProps> = ({
  selectedDate,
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
  const scrollRef = useRef<HTMLDivElement | null>(null);
  const weekDates = getWeekDates(selectedDate);
  const hours = Array.from({ length: 24 }, (_, i) => i);

  useEffect(() => {
    if (scrollRef.current) {
      scrollRef.current.scrollTop = 420;
    }
  }, []);

  const visibleEvents = events.filter((ev) => visibleLayers[ev.layer]);
  const allDayEvents = visibleEvents.filter((ev) => ev.date === selectedDate && ev.isAllDay);
  const dayEvents = visibleEvents.filter((ev) => ev.date === selectedDate && !ev.isAllDay);
  const showSuggestedWalk = !walkAdded && visibleLayers.recovery && selectedDate === SUGGESTED_WALK_EVENT.date;
  const isToday = selectedDate === TODAY_ISO;

  return (
    <div className="flex-1 flex flex-col min-h-0 bg-light-surface-container-lowest dark:bg-dark-surface-container-lowest relative">
      {/* 7-Day Interactive Week Strip */}
      <div className="border-b border-light-outline-variant/50 dark:border-dark-outline-variant/60 bg-light-surface dark:bg-dark-surface px-2 py-2 shrink-0 z-20">
        <div className="grid grid-cols-7 gap-1 max-w-4xl mx-auto">
          {weekDates.map((iso) => {
            const d = parseIsoDate(iso);
            const isActive = iso === selectedDate;
            const isDayToday = iso === TODAY_ISO;
            const summary = calculateDaySpoons(events, iso, dailyCapacity, tasks);
            const tone = getSpoonMeterTone(summary, dailyCapacity);

            return (
              <button
                key={iso}
                type="button"
                onClick={() => onSelectDate(iso)}
                aria-current={isActive ? 'date' : undefined}
                title={`${formatMonthDay(iso)} · ${tone.label}`}
                className={`py-1.5 px-1 rounded-md flex flex-col items-center gap-1 transition-colors ${
                  isActive
                    ? 'bg-light-surface-container-low dark:bg-dark-surface-container-low'
                    : 'hover:bg-light-surface-container-low/70 dark:hover:bg-dark-surface-container-low/70'
                }`}
              >
                <span
                  className={`font-label text-label-sm ${
                    isDayToday
                      ? 'text-light-tertiary dark:text-dark-tertiary font-semibold'
                      : d.getDay() === 0
                        ? 'text-light-error dark:text-dark-error'
                        : isActive
                          ? 'text-light-on-surface dark:text-dark-on-surface'
                          : 'text-light-on-surface-variant dark:text-dark-on-surface-variant'
                  }`}
                >
                  {WEEKDAY_LABELS[d.getDay()]}
                </span>
                <span
                  className={`font-title text-title-sm tabular-nums w-7 h-7 rounded-full flex items-center justify-center ${
                    isActive
                      ? 'bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink'
                      : isDayToday
                        ? 'ring-1 ring-light-tertiary dark:ring-dark-tertiary text-light-tertiary dark:text-dark-tertiary'
                        : d.getDay() === 0
                          ? 'text-light-error dark:text-dark-error'
                          : 'text-light-on-surface dark:text-dark-on-surface'
                  }`}
                >
                  {d.getDate()}
                </span>
                <div className="w-7 h-1.5 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high overflow-hidden">
                  <div
                    className={`h-full rounded-full transition-all duration-surface-enter ${tone.barGradientClass}`}
                    style={{ width: `${summary.percent}%` }}
                  />
                </div>
              </button>
            );
          })}
        </div>
      </div>

      {/* All-day strip if any all-day events exist */}
      {allDayEvents.length > 0 && (
        <div className="border-b border-light-outline-variant/50 dark:border-dark-outline-variant/60 bg-light-surface dark:bg-dark-surface px-3 py-1.5 flex items-center gap-2 shrink-0">
          <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant shrink-0">
            종일
          </span>
          <div className="flex flex-wrap gap-1.5 min-w-0">
            {allDayEvents.map((ev) => {
              const colorClasses = getEventColorClasses(ev);
              const sourceMeta = eventSourceMeta(ev);
              return (
                <button
                  key={ev.id}
                  type="button"
                  title={`${sourceMeta.label} · ${ev.title}`}
                  onClick={() => onSelectEvent(ev)}
                  className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-sm font-label text-label-sm truncate ${colorClasses.chip} ${sourceMeta.chipBorderClass}`}
                >
                  <span className="material-symbols-outlined text-[11px] leading-none shrink-0 opacity-80" aria-hidden="true">
                    {sourceMeta.icon}
                  </span>
                  <span className="truncate">{ev.title}</span>
                </button>
              );
            })}
          </div>
        </div>
      )}

      {/* 24-Hour Scrollable Day Grid */}
      <div ref={scrollRef} className="flex-1 overflow-y-auto pb-28">
        <div className="grid grid-cols-[64px_1fr] md:grid-cols-[72px_1fr] relative min-h-[1440px]">
          {/* Time Gutter (24h) */}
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

          {/* Active Day Event Column */}
          <div className="relative">
            {hours.map((hr) => (
              <button
                key={hr}
                type="button"
                aria-label={`${formatMonthDay(selectedDate)} ${formatHour12h(hr)}에 일정 추가`}
                onClick={() => onCreateAtSlot(selectedDate, hr)}
                className="block w-full h-[60px] border-b border-light-outline-variant/40 dark:border-dark-outline-variant/40 hover:bg-light-surface-container-low/40 dark:hover:bg-dark-surface-container-low/40 transition-colors"
              />
            ))}

            {/* Current Time Indicator (10:45 AM on Today) */}
            {isToday && (
              <div
                style={{ top: `${((10 * 60 + 45) / 60) * HOUR_HEIGHT}px` }}
                className="absolute left-0 right-0 z-10 flex items-center pointer-events-none"
              >
                <div className="w-2.5 h-2.5 rounded-full bg-light-tertiary dark:bg-dark-tertiary -ml-1.5" />
                <div className="flex-1 h-0.5 bg-light-tertiary dark:bg-dark-tertiary" />
              </div>
            )}

            {/* Day Events */}
            {dayEvents.map((ev) => {
              const startMins = timeToMinutes(ev.startTime);
              const endMins = timeToMinutes(ev.endTime);
              const rawDurationMins = Math.max(15, endMins - startMins);
              const topPx = (startMins / 60) * HOUR_HEIGHT;
              const heightPx = Math.max(22, (rawDurationMins / 60) * HOUR_HEIGHT - 2);
              const isMicro = rawDurationMins <= 35;
              const isCompact = !isMicro && heightPx < 54;
              const isSelected = ev.id === selectedEventId;

              const colorClasses = getEventColorClasses(ev);
              const sourceMeta = eventSourceMeta(ev);
              const ringClass = isSelected ? 'ring-2 ring-light-ink dark:ring-dark-ink' : '';
              const tooltip = `${sourceMeta.label} · ${ev.title} · ${formatTime12h(ev.startTime)} – ${formatTime12h(
                ev.endTime
              )} · ${formatSignedSpoons(ev.spoons)} 스푼`;

              return (
                <div
                  key={ev.id}
                  role="button"
                  tabIndex={0}
                  title={tooltip}
                  onClick={(e) => {
                    e.stopPropagation();
                    onSelectEvent(ev);
                  }}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter' || e.key === ' ') {
                      e.preventDefault();
                      onSelectEvent(ev);
                    }
                  }}
                  style={{ top: `${topPx}px`, height: `${heightPx}px` }}
                  className={`event-card absolute left-2 right-2 transition-all duration-state-change flex justify-between gap-2 cursor-pointer overflow-hidden ${
                    isMicro
                      ? `px-2.5 py-0 rounded-sm flex-row items-center ${colorClasses.compactCard}`
                      : isCompact
                        ? `px-3 py-0.5 rounded flex-row items-center ${colorClasses.card}`
                        : `px-3 py-1.5 rounded flex-col ${colorClasses.card}`
                  } ${ringClass}`}
                >
                  <span
                    className={`absolute left-0 top-0 bottom-0 w-[3px] ${sourceMeta.dotClass}`}
                    aria-hidden="true"
                  />
                  {isMicro ? (
                    <>
                      <div className="flex items-center gap-1.5 min-w-0">
                        <span className="material-symbols-outlined text-[14px] shrink-0 opacity-85" aria-hidden="true">
                          {ev.icon}
                        </span>
                        <span className="font-title text-[12px] leading-[1.3] font-semibold truncate">{ev.title}</span>
                      </div>
                      <span className="font-mono text-[11px] leading-[1.2] tabular-nums shrink-0 opacity-90 whitespace-nowrap">
                        {formatTime12h(ev.startTime)} · {formatSignedSpoons(ev.spoons)}
                      </span>
                    </>
                  ) : isCompact ? (
                    <>
                      <div className="flex items-center gap-2 min-w-0">
                        <span className="material-symbols-outlined text-[12px] shrink-0 opacity-80" aria-hidden="true">
                          {sourceMeta.icon}
                        </span>
                        <span className="material-symbols-outlined text-[15px] shrink-0 opacity-90" aria-hidden="true">
                          {ev.icon}
                        </span>
                        <span className="font-title text-[13px] leading-[1.3] font-semibold truncate">{ev.title}</span>
                      </div>
                      <span className="font-mono text-mono-sm leading-[1.2] tabular-nums shrink-0 opacity-95 whitespace-nowrap">
                        {formatTime12h(ev.startTime)} · {formatSignedSpoons(ev.spoons)}
                      </span>
                    </>
                  ) : (
                    <>
                      <div className="flex items-center justify-between gap-2 min-w-0">
                        <span className="flex items-center gap-1.5 min-w-0">
                          <span className="material-symbols-outlined text-[13px] shrink-0 opacity-80" aria-hidden="true">
                            {sourceMeta.icon}
                          </span>
                          <span className="font-title text-title-sm break-keep truncate">{ev.title}</span>
                        </span>
                        <span className="material-symbols-outlined text-[16px] shrink-0 opacity-90" aria-hidden="true">
                          {ev.icon}
                        </span>
                      </div>
                      <div className="flex items-center justify-between gap-2 min-w-0">
                        <span className="font-mono text-mono-sm tabular-nums opacity-90 truncate">
                          {formatTime12h(ev.startTime)} – {formatTime12h(ev.endTime)}
                        </span>
                        <span className="font-mono text-mono-sm tabular-nums opacity-95 shrink-0 whitespace-nowrap">
                          {formatSignedSpoons(ev.spoons)} 스푼
                        </span>
                      </div>
                    </>
                  )}
                </div>
              );
            })}

            {/* Suggested Recovery Ghost Card (Compact 20-min Strip Treatment) */}
            {showSuggestedWalk && (
              <button
                type="button"
                title="추천: 20분 산책 · 오후 3:30 – 오후 3:50 (-1.5 스푼)"
                onClick={(e) => {
                  e.stopPropagation();
                  onAcceptSuggestedWalk();
                }}
                style={{
                  top: `${(timeToMinutes(SUGGESTED_WALK_EVENT.startTime) / 60) * HOUR_HEIGHT}px`,
                  height: `${Math.max(
                    22,
                    ((timeToMinutes(SUGGESTED_WALK_EVENT.endTime) -
                      timeToMinutes(SUGGESTED_WALK_EVENT.startTime)) /
                      60) *
                      HOUR_HEIGHT -
                      2
                  )}px`,
                }}
                className="absolute left-2 right-2 pr-2.5 py-0 rounded-sm bg-light-surface-container-lowest dark:bg-dark-surface-container text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft border border-dashed border-light-tertiary dark:border-dark-tertiary hover:bg-light-tertiary-soft dark:hover:bg-dark-tertiary-soft transition-colors flex items-center justify-between gap-2 text-left overflow-hidden"
              >
                <div className="flex items-center gap-1.5 min-w-0 h-full">
                  <span className="w-[3px] self-stretch bg-light-tertiary dark:bg-dark-tertiary shrink-0" aria-hidden="true" />
                  <span className="material-symbols-outlined text-[14px] text-light-tertiary dark:text-dark-tertiary shrink-0" aria-hidden="true">
                    add_circle
                  </span>
                  <span className="font-title text-[12px] leading-[1.3] font-semibold text-light-tertiary dark:text-dark-tertiary truncate">
                    추천: 오후 20분 리프레시 산책
                  </span>
                </div>
                <span className="font-mono text-[11px] leading-[1.2] tabular-nums shrink-0 whitespace-nowrap">
                  오후 3:30 · -1.5 스푼
                </span>
              </button>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};
