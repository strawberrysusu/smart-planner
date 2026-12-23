import { minuteClock, slicesForDay } from '../utils/eventDay';
import React from 'react';
import { getCalendarDay, dateToneClass } from '../../holidayStore';
import { usePhoto, usePhotoFrame } from '../../calendarPhoto';
import { useSettingsPreferences } from '../../settingsPreferences';
import type { DayLabel } from '../../types';
import { customLabelsByDate } from '../data/serverEvents';
import { useEventQuickMenu, type OpenEventMenu } from './useEventQuickMenu';
import { CalendarBands } from './CalendarBands';
import { monthMemberLabels } from '../utils/monthMemberLabels';
import { calendarBands } from '../utils/calendarBands';
import { useCalendarToday } from './useSeoulClock';
import { type CalendarEvent, type MemberConfig, type TaskItem } from '../types/calendar';
import { dueTasksForDay, calculateDaySpoons, formatFullDate, formatSpoonCount, formatEventSchedule, getEventColorClasses, getMonthGridDates, getWeekdayLabels, isoWeekNumber, weekdayClass, getPrimaryMemberConfig, getSpoonMeterTone, parseIsoDate } from '../utils/calendarUtils';
import { lunarDisplay } from '../../lunarCalendar';
import { tr } from '../../i18n';

interface MonthViewProps {
  selectedDate: string;
  onSelectDate: (iso: string) => void;
  events: CalendarEvent[];
  dayLabels?: DayLabel[];
  tasks?: TaskItem[];
  onEditTask?: (task: TaskItem) => void;
  showHolidays?: boolean;
  dailyCapacity: number;
  selectedEventId: string | null;
  onSelectEvent: (event: CalendarEvent, iso: string) => void;
  onOpenEventMenu?: OpenEventMenu;
  createOnClick?: boolean;
  onCreateOnDate: (iso: string) => void;
  teamMembers?: MemberConfig[];
  onOpenScheduleForDate?: (iso: string) => void;
  floatingAdd?: boolean;
  flushBottom?: boolean;
  preview?: boolean;
}

export const MonthView: React.FC<MonthViewProps> = ({
  selectedDate,
  onSelectDate,
  events,
  dayLabels,
  tasks = [],
  onEditTask,
  showHolidays = true,
  dailyCapacity,
  selectedEventId,
  onSelectEvent,
  onOpenEventMenu,
  createOnClick,
  onCreateOnDate,
  onOpenScheduleForDate,
  teamMembers,
  floatingAdd = false,
  flushBottom = false,
  preview = false,
}) => {
  const { preferences } = useSettingsPreferences();
  const { saturdayBlue, lunarCalendar: showLunar, language } = preferences;
  const photo = usePhoto(floatingAdd);
  const { fit, zoom, x, y } = usePhotoFrame(floatingAdd);
  const contain = photo && fit === 'contain';
  const position = `${x}% ${y}%`;
  const media = React.useMemo(() => typeof window === 'undefined' ? null : window.matchMedia('(max-width: 767px)'), []);
  const [compact, setCompact] = React.useState(media?.matches ?? false);
  React.useEffect(() => {
    const update = () => setCompact(media?.matches ?? false);
    media?.addEventListener('change', update);
    return () => media?.removeEventListener('change', update);
  }, [media]);
  const memberLabels = React.useMemo(() => compact && teamMembers ? monthMemberLabels(teamMembers) : null, [compact, teamMembers]);
  const slots = compact && !preview ? [0] : [0, 1, 2];
  const [detail, setDetail] = React.useState<{ iso: string; memberId?: string } | null>(null);
  const dialog = React.useRef<HTMLDialogElement>(null);
  React.useEffect(() => {
    if (detail && teamMembers && !dialog.current?.open) dialog.current?.showModal();
  }, [detail, teamMembers]);
  const detailMember = teamMembers?.find(member => member.id === detail?.memberId);
  const detailEvents = detail && teamMembers ? slicesForDay(events, detail.iso)
    .filter(({ event }) => !detail.memberId || event.members?.includes(detail.memberId)) : [];
  const today = useCalendarToday();
  const quickMenu = useEventQuickMenu(onOpenEventMenu);
  const weekStartsOn = preferences.weekStartsOn;
  const anchor = parseIsoDate(selectedDate);
  const cells = getMonthGridDates(anchor.getFullYear(), anchor.getMonth(), weekStartsOn, preview ? 5 : 6);
  const badges = customLabelsByDate(events, dayLabels);
  const sixWeeks = !preview && cells[35].inMonth;
  // 팀 페이지에는 이달 날짜가 없는 여섯째 주를 그리지 않는다.
  const weeks = teamMembers && !floatingAdd && !preview && !sixWeeks ? 5 : cells.length / 7;
  const scroller = React.useRef<HTMLDivElement>(null);
  const [below, setBelow] = React.useState(false);
  React.useLayoutEffect(() => {
    const box = scroller.current;
    if (!sixWeeks || !box) return;
    const measure = () => setBelow(box.scrollHeight - box.clientHeight - box.scrollTop > 40);
    measure();
    box.addEventListener('scroll', measure, { passive: true });
    const observer = typeof ResizeObserver === 'undefined' ? null : new ResizeObserver(measure);
    observer?.observe(box);
    return () => {
      box.removeEventListener('scroll', measure);
      observer?.disconnect();
    };
  }, [sixWeeks, contain]);

  const rows = contain ? 'h-full overflow-y-auto auto-rows-[1fr]' : preview ? '' : 'auto-rows-fr';
  const grid = (
      <div ref={contain ? scroller : undefined} className={`grid grow shrink-0 ${rows} ${photo && !contain ? 'with-backdrop' : ''} ${floatingAdd ? 'month-with-add' : ''}`}>
        {photo && !contain && <div className="absolute inset-0 -z-10 overflow-hidden pointer-events-none">
          <img src={photo} alt="" className="size-full object-cover" style={{
            opacity: (100 - preferences.photoShade) / 100, objectPosition: position,
            transformOrigin: position, transform: `scale(${zoom / 100})`,
          }} />
        </div>}
        {Array.from({ length: weeks }, (_, row) => {
          const week = cells.slice(row * 7, row * 7 + 7);
          const dates = week.map(cell => cell.iso);
          const bands = teamMembers ? [] : calendarBands(events, dates, 'month').bands.filter(b => b.lane < slots.length);
          return <div className="month-week" key={dates[0]} data-six-weeks={sixWeeks || undefined} data-extra-week={(row === 5 && !week[0].inMonth) || undefined}>
            {week.map((cell, idx) => {
              const isToday = cell.iso === today;
              const isSelected = cell.iso === selectedDate;
              const day = getCalendarDay(cell.iso, showHolidays);
              const { holiday } = day;
              const badge = badges.get(cell.iso);
              const lunar = showLunar ? lunarDisplay(cell.iso, language) : null;
              const dateLabel = [formatFullDate(cell.iso), lunar?.fullLabel, holiday, badge?.name].filter(Boolean).join(', ');
              const dayEvents = slicesForDay(events, cell.iso);
              const occupied = bands.filter(b => b.first <= idx && idx <= b.last);
              const free = slots.filter(slot => !occupied.some(b => b.lane === slot));
              const singles = teamMembers ? [] : dayEvents
                .filter(({ event }) => !occupied.some(b => b.event.id === event.id)).slice(0, free.length);
              const groups = new Map<string, { name: string; color: string; count: number }>();
              if (teamMembers) {
                for (const { event } of dayEvents) {
                  const member = getPrimaryMemberConfig(event, teamMembers);
                  if (!member) continue;
                  const group = groups.get(member.id);
                  if (group) group.count++;
                  else groups.set(member.id, { name: member.name, color: member.badgeClass, count: 1 });
                }
              }
              const dueTasks = !teamMembers && onEditTask ? dueTasksForDay(tasks, cell.iso) : [];
              const visibleTasks = dueTasks.slice(0, free.length - singles.length);
              const hidden = teamMembers ? groups.size - slots.length : dayEvents.length - occupied.length - singles.length + dueTasks.length - visibleTasks.length;
              const more = teamMembers ? tr('+{0}명의 팀원', hidden) : tr('+{0}개 더 있어요', hidden);
              const short = `+${hidden}${teamMembers ? tr('명') : tr('개')}`;
              const summary = calculateDaySpoons(events, cell.iso, dailyCapacity, tasks);
              const tone = getSpoonMeterTone(summary, dailyCapacity);
              const balance = summary.drain - summary.recovery;
              const load = formatSpoonCount(balance);
              const meter = (
                <div className="month-load" role="img"
                  aria-label={balance < 0 ? tr('{0} 점', load) : tr('{0} / {1} 점', load, dailyCapacity)}>
                  <div className="month-load-track">
                    <div className={tone.barGradientClass} style={{ width: `${summary.percent}%` }} />
                  </div>
                </div>
              );

              return (
                <div
                  key={cell.iso}
                  data-restore-date={teamMembers ? undefined : cell.iso}
                  onClick={() => {
                    onSelectDate(cell.iso);
                    if (createOnClick) onCreateOnDate(cell.iso);
                  }}
                  onDoubleClick={teamMembers || createOnClick ? undefined : () => onCreateOnDate(cell.iso)}
                  style={{ gridColumn: idx + 1 }}
                  className={`month-cell border-b border-r border-light-outline-variant/70 dark:border-dark-outline-variant/70 cursor-pointer transition-colors ${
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
                  <div className="min-w-0 px-1 pt-1 max-sm:px-0.5">
                    <div className="flex max-md:flex-wrap items-center justify-between gap-1 max-md:gap-0.5">
                      <div className="flex shrink-0 items-center">
                        {idx === 0 && !preview && preferences.weekNumbers && (
                          <span className="month-week-number font-label tabular-nums" title={tr('{0}주차', isoWeekNumber(dates))}>
                            <span className="sr-only">{tr('{0}주차', isoWeekNumber(dates))}</span>
                            <span aria-hidden="true">{isoWeekNumber(dates)}</span>
                          </span>
                        )}
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            onSelectDate(cell.iso);
                          }}
                          aria-label={dateLabel}
                          title={holiday || lunar ? dateLabel : undefined}
                          aria-pressed={isSelected}
                          data-outside-month={!cell.inMonth || undefined}
                          aria-current={isToday ? 'date' : undefined}
                          className={`font-title text-label-sm lg:text-title-sm tabular-nums w-6 h-6 rounded-full flex items-center justify-center shrink-0 ${
                            isToday
                              ? 'bg-light-primary dark:bg-dark-primary text-light-on-primary dark:text-dark-on-primary'
                              : isSelected
                                ? 'bg-light-tertiary-container dark:bg-dark-tertiary text-light-on-tertiary dark:text-dark-on-tertiary'
                                : 'text-light-on-surface dark:text-dark-on-surface'
                          } ${dateToneClass(day, saturdayBlue, isToday || isSelected)}`}
                        >
                          {cell.dayNum}
                        </button>
                        {lunar && (!compact || lunar.mark) && (
                          <span aria-hidden="true" title={lunar.fullLabel}
                            className={`month-lunar font-label tabular-nums ${dateToneClass(day, saturdayBlue)}`}>
                            {lunar.label}
                          </span>
                        )}
                      </div>
                      {holiday && (
                        <span aria-hidden="true" title={holiday} className="month-holiday kr-red-date min-w-0 flex-1 font-label text-[0.625rem]"
                          style={{ '--two-letters': holiday.length > 2 ? '2.7em' : '2em' } as React.CSSProperties}>
                          <span className="truncate">{holiday}</span>
                        </span>
                      )}
                      {preview && (summary.drain > 0 || summary.recovery > 0) && meter}
                    </div>
                  </div>
                  <div className="month-entries">
                    {teamMembers && Array.from(groups).slice(0, slots.length).map(([id, group]) => {
                      const label = tr('{0}: {1}개 일정', group.name, group.count);
                      return <button key={id} type="button" title={label} aria-label={label}
                        className={`month-member truncate rounded-sm text-left font-label ${group.color}`}
                        onDoubleClick={e => e.stopPropagation()}
                        onClick={e => {
                          e.stopPropagation();
                          setDetail({ iso: cell.iso, memberId: id });
                        }}>
                        {compact ? memberLabels?.get(id) + ':' + group.count : label}
                      </button>;
                    })}
                    {singles.map(({ event: ev, startMinute }, index) => {
                      const colorClasses = getEventColorClasses(ev);
                      const member = getPrimaryMemberConfig(ev);
                      const isFocused = ev.id === selectedEventId;
                      return (
                        <div key={ev.id} className="month-single" style={{ gridRow: free[index] + 1 }}>
                          {ev.isAllDay ? <span aria-hidden="true" className="month-day-tag text-[12px] shrink-0">{tr('종일')}</span> : (
                            <span className="month-time font-mono text-[12px] leading-none tabular-nums text-light-on-surface-variant dark:text-dark-on-surface-variant">
                              {minuteClock(startMinute)}
                            </span>
                          )}
                          <button
                            type="button"
                            {...quickMenu(ev)}
                            aria-pressed={preview ? isFocused : undefined}
                            onClick={(e) => {
                              e.stopPropagation();
                              onSelectDate(cell.iso);
                              onSelectEvent(ev, cell.iso);
                            }}
                            title={`${ev.title} · ${formatEventSchedule(ev)}`}
                            aria-label={ev.isAllDay ? tr('{0} · 종일', ev.title) : undefined}
                            className={`${ev.isAllDay ? 'month-all-day' : ''} min-w-0 h-full flex-1 text-left px-1 max-sm:px-0.5 rounded-sm font-label text-[12px] leading-tight flex items-center justify-between gap-1 hover:opacity-90 transition-opacity ${colorClasses.chip} ${
                              isFocused ? 'ring-1 ring-light-ink dark:ring-dark-ink' : ''
                            }`}
                          >
                            {preview ? <>{minuteClock(startMinute)}<span className="sr-only truncate"> {ev.title}</span></> : <span className="min-w-0 truncate">{ev.title}</span>}
                            {member?.avatarText && (
                              <span
                                title={member.name}
                                className={`hidden sm:inline-flex items-center justify-center size-4 rounded-full font-label text-[0.5625rem] leading-none shrink-0 ${member.badgeClass}`}
                              >
                                {member.avatarText}
                              </span>
                            )}
                          </button>
                        </div>
                      );
                    })}
                    {visibleTasks.map((task, index) => (
                      <div key={task.id} className="month-single" style={{ gridRow: free[singles.length + index] + 1 }}>
                        <button type="button" title={task.title}
                          className="min-w-0 h-full flex-1 flex items-center gap-1 px-1 rounded-sm bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft hover:brightness-95"
                          onDoubleClick={e => e.stopPropagation()}
                          onClick={e => { e.stopPropagation(); onEditTask?.(task); }}>
                          <span aria-hidden="true" className="material-symbols-outlined shrink-0">{task.layer === 'recovery' ? 'spa' : 'task_alt'}</span>
                          <span className="truncate">{task.title}</span>
                        </button>
                      </div>
                    ))}
                  </div>
                  {hidden > 0 && (
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        if (teamMembers) setDetail({ iso: cell.iso });
                        else {
                          onSelectDate(cell.iso);
                          onOpenScheduleForDate?.(cell.iso);
                        }
                      }}
                      title={more} aria-label={more} data-short={short} onDoubleClick={e => e.stopPropagation()}
                      className="month-more text-left font-label text-[0.6875rem] text-light-on-surface-variant dark:text-dark-on-surface-variant hover:text-light-primary dark:hover:text-dark-primary px-1"
                    >
                      <span>{compact ? short : more}</span>
                    </button>
                  )}
                  {!preview && meter}
                </div>
              );
            })}
            <CalendarBands dates={dates} bands={bands} selectedEventId={selectedEventId}
              quickMenu={quickMenu} onSelectEvent={(event, iso) => {
                onSelectDate(iso);
                onSelectEvent(event, iso);
              }} />
          </div>;
        })}
      </div>
  );

  return (
    <div
      ref={contain ? undefined : scroller}
      className={`flex-1 flex flex-col min-w-0 min-h-0 bg-light-surface-container-lowest dark:bg-dark-surface-container-lowest overflow-y-auto ${
        flushBottom ? '' : floatingAdd ? 'md:pb-2' : 'pb-2'
      }`}
    >
      <div className="month-weekdays grid grid-cols-7 border-b border-light-outline-variant dark:border-dark-outline-variant bg-light-surface dark:bg-dark-surface sticky top-0 z-10 shrink-0">
        {getWeekdayLabels(weekStartsOn).map((day, idx) => (
          <div key={day} className={`py-2 text-center font-label text-label-sm font-medium uppercase border-r last:border-r-0 border-light-outline-variant/60 dark:border-dark-outline-variant/60 ${weekdayClass(idx, weekStartsOn, saturdayBlue)}`}>
            {day}
          </div>
        ))}
      </div>

      {contain ? <div className="with-backdrop flex-1 min-h-0">
        <div aria-hidden="true" className="absolute inset-0 -z-10 overflow-hidden pointer-events-none"
          style={{ opacity: (100 - preferences.photoShade) / 100 }}>
          <img src={photo} alt="" className="absolute inset-0 size-full scale-110 object-cover blur-xl" />
          <img src={photo} alt="" className="relative size-full object-contain" />
        </div>
        {grid}
      </div> : grid}
      {sixWeeks && below && (
        <div className="hidden md:flex sticky bottom-0 z-10 h-0 shrink-0 justify-center">
          <button type="button" onClick={() => scroller.current?.scrollTo({ top: scroller.current.scrollHeight, behavior: 'smooth' })}
            className="absolute bottom-2 inline-flex min-h-8 items-center gap-1 rounded-full px-3 font-label text-label-sm shadow-md bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink">
            {tr('아래에 날짜가 더 있어요')}
            <span aria-hidden="true" className="material-symbols-outlined text-[16px]">expand_more</span>
          </button>
        </div>
      )}
      {teamMembers && detail && (
        <dialog ref={dialog} aria-labelledby="month-member-heading" onClose={() => setDetail(null)}
          className="m-auto w-[min(92vw,420px)] max-h-[80dvh] rounded-xl p-4 shadow-xl bg-light-surface dark:bg-dark-surface text-light-on-surface dark:text-dark-on-surface backdrop:bg-black/40">
          <div className="flex items-center justify-between gap-2 mb-3">
            <h3 id="month-member-heading" className="font-semibold break-all">
              {formatFullDate(detail.iso)} · {detailMember?.name ?? tr('팀 전체')} ({detailEvents.length})
            </h3>
            <button type="button" className="shrink-0 p-2" onClick={() => dialog.current?.close()}>{tr('닫기')}</button>
          </div>
          {detailEvents.map(({ event }) => (
            <button type="button" key={event.id} className="block w-full text-left p-3 border-t break-all hover:underline"
              onClick={() => {
                dialog.current?.close();
                onSelectDate(detail.iso);
                onSelectEvent(event, detail.iso);
              }}>
              <span className="block text-xs">{getPrimaryMemberConfig(event, teamMembers)?.name} · {formatEventSchedule(event)}</span>
              {event.title}
            </button>
          ))}
        </dialog>
      )}
    </div>
  );
};
