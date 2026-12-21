// 이 파일 한눈에 보기: WeekTimeGrid.tsx
// 모든 화면의 '주' 보기에서 일주일 일정을 시간표로 그려요. PlannerApp.tsx에서 선택일과 표시할 일정을 받아요.
// 아침 6시부터 보이는 주에 09:30~10:30 회의가 있다면 어떻게 그릴까요?
// ① getWeekDates로 설정한 시작 요일부터 7개의 날짜를 만들어요(기본은 일요일).
// ② slicesForDay로 날짜마다 실제로 걸치는 구간을 골라요. 종일 일정은 별도의 맨 위 줄에 놓아요.
// ③ 세로 한 시간은 60픽셀이므로 06:00에서 210분 뒤인 09:30은 위에서 210픽셀 아래에 놓여요.
// ④ 빈 칸을 누르면 onCreateAtSlot이 날짜와 시를, 일정을 누르면 onSelectEvent가 원본과 날짜를 부모에게 알려요.
//
// 함수 본문 앞쪽은 날짜와 눈금을 계산하고 return 아래는 화면을 그려요.
// 태그 속 {값}은 자바스크립트의 계산 결과를 써요. 조건 && <태그>는 조건이 참일 때만 그려요.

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
import { suggestedWalk } from '../utils/suggestedWalk';
import { useCalendarClock } from './useSeoulClock';
import { type CalendarEvent, type EnergyLayer, type TaskItem } from '../types/calendar';
import { calculateDaySpoons, formatFullDate, formatHour12h, formatMonthDay, formatSignedSpoons, formatSpoonCount, formatEventSchedule, formatSliceTime, getEventColorClasses, getSpoonMeterTone, getWeekDates, parseIsoDate, timeToMinutes } from '../utils/calendarUtils';
import { lunarDateFor } from '../../lunarCalendar';
import { tr, weekdayLabel } from '../../i18n';

// 부모에게서 받는 입력의 모양이에요. props 이름이 on으로 시작하면 보통 클릭 등 특정 순간에 실행할 함수예요.
// events는 받은 일정 목록, visibleLayers는 집중·협업·회복을 보일지 정한 표예요.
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

// React 컴포넌트는 전달받은 값들로 화면을 만드는 함수예요. 할 일을 따로 받지 않으면 빈 배열을 써요.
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
  const shortRange = weekDates.length < 7;
  const timetable = weekDates.length === 2 ? tr('2일 시간표') : weekDates.length === 3 ? tr('3일 시간표') : tr('주간 시간표');
  const columns = weekDates.length === 2
    ? 'grid-cols-[64px_repeat(2,minmax(0,1fr))]'
    : weekDates.length === 3
    ? 'grid-cols-[64px_repeat(3,minmax(0,1fr))]'
    : 'grid-cols-[38px_repeat(7,minmax(0,1fr))] md:grid-cols-[64px_repeat(7,minmax(0,1fr))] lg:grid-cols-[72px_repeat(7,minmax(0,1fr))]';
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

  // 작은 화면도 7일을 유지하고 선택한 열이 시간 눈금에 가려질 때만 가로로 이동해요.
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

  // filter로 켜 둔 분류만 남겨요. Map은 이름으로 값을 찾는 표예요. 날짜 글자를 열쇠로 그날의 구간 목록을 꺼낼 수 있어요.
  const visibleEvents = events.filter((ev) => visibleLayers[ev.layer]);
  const badges = customLabelsByDate(visibleEvents, dayLabels);
  const days = new Map(weekDates.map(iso => [iso, slicesForDay(visibleEvents, iso)]));
  // 기본 눈금은 06:00~23:30이에요. 일찍 시작하거나 늦게 끝나는 일정이 있으면 그 주의 눈금을 늘려요.
  // 오늘이 포함된 주는 새벽이나 밤 11시 반 이후에도 현재 시각선이 눈금 밖으로 나가지 않게 해요.
  const includesToday = weekDates.includes(today);
  let chartStart = includesToday && minuteOfDay < 360 ? 0 : 360;
  let chartEnd = includesToday && minuteOfDay >= 1410 ? 1440 : 1410;
  // 첫 반복문은 날짜별 목록을, 두 번째는 그 안의 구간 하나씩을 읽어요. 종일은 눈금을 늘릴 필요가 없어서 건너뛰어요.
  // 예를 들어 04:40이면 280분을 60으로 나눠 내림한 뒤 다시 60을 곱해 04:00부터 표시해요.
  for (const slices of days.values()) for (const slice of slices) {
    if (slice.event.isAllDay) continue;
    chartStart = Math.min(chartStart, Math.floor(slice.startMinute / 60) * 60);
    if (slice.endMinute > 1410 || slice.startMinute >= 1410) chartEnd = 1440;
  }
  // 첫 시각부터 23시까지 눈금을 만들어요. 예를 들어 6시부터면 24 - 6 = 18개예요.
  const startHour = chartStart / 60;
  const hours = Array.from({ length: 24 - startHour }, (_, i) => startHour + i);
  // 부모가 선택일에 저장하므로 추천도 그 날짜에만 표시하고 지난 시간과 기존 일정은 가리지 않아요.
  const walk = suggestedWalk(selectedDate, timeZone);
  const walkStart = timeToMinutes(walk.startTime);
  const walkEnd = timeToMinutes(walk.endTime);
  const showSuggestedWalk = !walkAdded && visibleLayers.recovery &&
    (selectedDate > today || (selectedDate === today && minuteOfDay < walkStart)) &&
    !days.get(selectedDate)!.some(s => !s.event.isAllDay && s.startMinute < walkEnd && s.endMinute > walkStart);

  return (
    <div ref={scroller} data-time-grid role="region" aria-label={timetable}
      // 종일 영역은 별도로 세로 스크롤되어, 그 안의 sticky 제목에 바깥 가로 이동량을 전달해요.
      onScroll={({ currentTarget }) => currentTarget.style.setProperty('--week-scroll-x', `${currentTarget.scrollLeft}px`)}
      className="flex-1 min-w-0 min-h-0 overflow-auto overscroll-contain bg-light-surface-container-lowest dark:bg-dark-surface-container-lowest">
      <div className={shortRange ? 'pb-2' : 'full-week pb-2'}>
        <div className="sticky top-0 z-40">
          <div className={`grid ${columns} border-b border-light-outline-variant/50 dark:border-dark-outline-variant/60 bg-light-surface dark:bg-dark-surface`}>
            <div className="week-axis sticky left-0 z-10 bg-light-surface dark:bg-dark-surface py-2 flex items-end justify-center border-r border-light-outline-variant/40 dark:border-dark-outline-variant/50">
              <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                {tr('시간')}
              </span>
            </div>

            {weekDates.map((iso, idx) => {
              // getDate()는 며칠인지, getDay()는 무슨 요일인지 알려 줘요. 요일은 일요일 0부터 시작해요.
              // 실제 오늘과 선택일을 구분하고 각 날짜의 공휴일·주말·예상 부담을 계산해요.
              const d = parseIsoDate(iso);
              const day = getCalendarDay(iso, showHolidays);
              const { holiday } = day;
              const toneClass = dateToneClass(day, saturdayBlue);
              const badge = badges.get(iso);
              const lunar = showLunar ? lunarDateFor(iso) : null;
              const dateLabel = [formatFullDate(iso), lunar?.fullLabel, holiday, badge?.name].filter(Boolean).join(' · ');
              const dayNum = d.getDate();
              const dayLabel = weekdayLabel(d.getDay());
              const isToday = iso === today;
              const isSelected = iso === selectedDate;
              const summary = calculateDaySpoons(events, iso, dailyCapacity, tasks);
              const tone = getSpoonMeterTone(summary, dailyCapacity);

              // 소모보다 회복 계획이 많으면 음수로 보여 줘요. 예를 들어 2 소모와 3 회복은 -1이에요.
              // 날짜와 숫자를 문장으로 합쳐 title과 화면 읽기 도구용 aria-label에 같이 써요.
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
                      className={`font-label text-label-sm ${isToday ? 'font-semibold' : ''} ${
                        toneClass || (isToday
                          ? 'text-light-tertiary dark:text-dark-tertiary'
                          : 'text-light-on-surface-variant dark:text-dark-on-surface-variant')
                      }`}
                    >
                      {dayLabel}
                    </span>
                    <span
                      className={`font-title text-title-sm lg:text-title-md tabular-nums ${
                        isToday
                          ? 'bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink px-2 py-0.5 rounded-full text-title-sm'
                          : isSelected
                            ? 'ring-2 ring-inset ring-light-tertiary dark:ring-dark-tertiary text-light-on-surface dark:text-dark-on-surface px-2 py-0.5 rounded-full text-title-sm'
                            : 'text-light-on-surface dark:text-dark-on-surface'
                      } ${dateToneClass(day, saturdayBlue, isToday)}`}
                    >
                      {dayNum}
                    </span>
                  </div>
                  {lunar && (
                    <span aria-hidden="true" title={lunar.fullLabel}
                      className="font-label text-[0.5rem] leading-none tabular-nums text-light-on-surface-variant dark:text-dark-on-surface-variant">
                      음 {lunar.label}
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

          <div className={`grid ${columns} border-b border-light-outline-variant/50 dark:border-dark-outline-variant/60 bg-light-surface dark:bg-dark-surface`}>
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

        <div className={`grid ${columns} relative min-h-[1050px]`}>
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
                {/* 빈 시간도 버튼이에요. 예를 들어 화요일 14시 줄을 누르면 화요일 날짜와 숫자 14로 일정 창을 열어 달라고 해요. */}
                {hours.map((hr, i) => (
                  <button
                    key={hr}
                    type="button"
                    aria-label={tr('{0} {1}에 일정 추가', formatMonthDay(iso), formatHour12h(hr))}
                    onClick={() => onCreateAtSlot(iso, hr)}
                    className={`block w-full text-left ${
                      i === hours.length - 1 && chartEnd === 1410 ? 'h-[30px]' : 'h-[60px]'
                    } border-b border-light-outline-variant/40 dark:border-dark-outline-variant/40 hover:bg-light-surface-container-low/40 dark:hover:bg-dark-surface-container-low/40 transition-colors`}
                  />
                ))}

                {/* 오늘 열에서만 첫 눈금부터 지난 분만큼 아래에 선의 중심을 맞춰요. */}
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

                {/* 하루치 구간마다 세로 위치와 높이를 계산해 카드를 올려요. 카드에는 짧은 일정도 선택할 수 있게 최소 높이를 둬요. */}
                {dayEvents.map(card => {
                  if ('slices' in card) {
                    return <WeekOverlapGroup key={card.slices[0].event.id} group={card}
                      chartStart={chartStart} chartEnd={chartEnd} selectedEventId={selectedEventId}
                      onSelectEvent={onSelectEvent} onOpenEventMenu={onOpenEventMenu} />;
                  }
                  const { slice, column, columns, limit } = card;
                  const { event: ev } = slice;
                  // 표시 범위를 넘는 부분을 잘라요. 실제 시작 분에서 첫 눈금의 분을 빼고 한 시간 높이로 환산한 게 topPx예요.
                  // 카드 사이에 2픽셀을 남기고 보통 최소 22픽셀을 보장해요. 맨 끝에서는 남은 높이를 넘지 않게 다시 제한해요.
                  const startMins = Math.max(chartStart, slice.startMinute);
                  const endMins = Math.min(chartEnd, slice.endMinute);
                  const rawDurationMins = Math.max(15, endMins - startMins);
                  const topPx = ((startMins - startHour * 60) / 60) * HOUR_HEIGHT;
                  const heightPx = Math.min((Math.min(limit, chartEnd) - startMins) / 60 * HOUR_HEIGHT, Math.max(22, ((endMins - startMins) / 60) * HOUR_HEIGHT - 2));

                  // 카드에 넣을 정보량을 고르는 네 가지 모양이에요. 첫 조건만 분 단위이고 나머지는 실제 높이를 봐요.
                  // micro는 35분까지예요. 제목과 숫자를 한 줄로 줄여요.
                  // short는 위 조건에서 빠진 카드 중 54픽셀 미만이에요. 시작 시각도 넣어요.
                  // standard는 54픽셀 이상 84픽셀 미만이에요. 스푼 단위까지 표시해요.
                  // tall은 84픽셀 이상이라 해당 날짜 구간의 시간 범위도 표시해요.
                  const tier: 'micro' | 'short' | 'standard' | 'tall' =
                    rawDurationMins <= 35
                      ? 'micro'
                      : heightPx < 54
                        ? 'short'
                        : heightPx < 84
                          ? 'standard'
                          : 'tall';

                  // 선택한 원본의 번호와 같으면 테두리를 둘러요. 여러 날짜리라도 부담은 오늘 해당하는 분량만 계산해요.
                  // 늦은 시각이나 오른쪽 열에서는 작은 설명 상자가 공간이 더 넓은 방향으로 열리도록 해요.
                  const isSelected = ev.id === selectedEventId;
                  const colorClasses = getEventColorClasses(ev);
                  const ringClass = isSelected ? 'ring-2 ring-light-ink dark:ring-dark-ink' : '';
                  const dailySpoons = spoonsForSlice(slice);
                  const tooltip = tr('{0} · {1} · 이날 {2} 이슬', ev.title, formatEventSchedule(ev), formatSignedSpoons(dailySpoons));
                  const openUpward = startMins >= 20 * 60;
                  const alignRight = idx >= weekDates.length - (shortRange ? 1 : 2);

                  return (
                    <div
                      key={ev.id}
                      style={{ ...laneInsets(column, columns), top: `${topPx}px`, height: `${heightPx}px` }}
                      className="absolute left-1 right-1 group/ev hover:z-30 focus-within:z-30"
                    >
                      {/* div를 버튼으로 쓰므로 role로 역할을 알리고, tabIndex로 키보드로도 갈 수 있게 해요.
                          클릭, Enter, 스페이스바가 모두 같은 원본과 같은 날짜를 부모에게 보내요. */}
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
                        {/* tier 값에 맞는 한 가지만 그려요. <>와 </>는 별도 상자를 만들지 않고 여러 요소를 묶는 문법이에요. */}
                        {columns > 1 ? (
                          <>
                            <span className="sticky top-0 text-[0.6875rem] font-semibold leading-tight break-all line-clamp-2">{ev.title}</span>
                            {heightPx >= 50 && <span className="font-mono text-[0.625rem] truncate">{formatSliceTime(slice)}</span>}
                          </>
                        ) : tier === 'micro' && (
                          <>
                            <span className="font-title text-[0.6875rem] leading-[1.3] font-semibold truncate flex-1 min-w-0">
                              {ev.title}
                            </span>
                            <span className="font-mono text-[0.625rem] leading-[1.2] tabular-nums opacity-80 shrink-0 hidden xl:inline">
                              {formatSignedSpoons(dailySpoons)}
                            </span>
                          </>
                        )}

                        {columns === 1 && tier === 'short' && (
                          <>
                            <div className="flex items-center justify-between gap-1 min-w-0">
                              <span className="font-title text-[0.7188rem] leading-[1.25] font-semibold truncate min-w-0">
                                {ev.title}
                              </span>
                              <span
                                className="material-symbols-outlined text-[12px] shrink-0 hidden lg:inline-block opacity-85"
                                aria-hidden="true"
                              >
                                {ev.icon}
                              </span>
                            </div>
                            <span className="font-mono text-[0.625rem] leading-[1.2] tabular-nums opacity-90 truncate">
                              {minuteClock(slice.startMinute)} · {formatSignedSpoons(dailySpoons)}
                            </span>
                          </>
                        )}

                        {columns === 1 && tier === 'standard' && (
                          <>
                            <div className="flex items-start justify-between gap-1 min-w-0">
                              <span className="font-title text-[0.75rem] leading-[0.9375rem] font-semibold break-keep line-clamp-2 min-w-0">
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
                              {tr('{0} · {1} 이슬', minuteClock(slice.startMinute), formatSignedSpoons(dailySpoons))}
                            </span>
                          </>
                        )}

                        {columns === 1 && tier === 'tall' && (
                          <>
                            <div className="sticky top-1 flex flex-col gap-0.5 min-w-0">
                              <div className="flex items-start justify-between gap-1 min-w-0">
                                <span className="font-title text-[0.7813rem] leading-[1rem] font-semibold break-keep line-clamp-2 min-w-0">
                                  {ev.title}
                                </span>
                                <span
                                  className="material-symbols-outlined text-[13px] shrink-0 hidden lg:inline-block opacity-85 mt-0.5"
                                  aria-hidden="true"
                                >
                                  {ev.icon}
                                </span>
                              </div>
                              <span className="font-mono text-[0.6563rem] leading-[0.875rem] tabular-nums opacity-90 truncate">
                                {formatSliceTime(slice)}
                              </span>
                            </div>
                            <span className="font-mono text-[10.5px] leading-[13px] tabular-nums opacity-95 truncate shrink-0">
                              {tr('{0} 이슬', formatSignedSpoons(dailySpoons))}
                            </span>
                          </>
                        )}
                      </div>

                      {/* 글자를 다 넣기 힘든 작은 카드에는 마우스를 올리거나 키보드로 선택하면 나타나는 보충 설명을 붙여요. */}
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
                              {ev.title}
                            </span>
                          </div>
                          <span className="font-mono text-[0.6563rem] text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                            {formatSliceTime(slice)}
                          </span>
                        </div>
                      )}
                    </div>
                  );
                })}

                {/* 산책 제안은 아직 저장된 일정이 아니에요. 버튼이 날짜 인수 없이 부모의 quickAddRecovery를 불러서 실제 저장은 현재 선택일을 사용해요. */}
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
                      title={timeZone !== 'Asia/Seoul' ? `${walk.startTime} ~ ${walk.endTime} · ${tr('20분 리프레시 산책')}` : tr('추천: 20분 산책 · {0} 오후 3:30 – 오후 3:50 (-1.5 이슬)', formatMonthDay(selectedDate))}
                      onClick={(e) => {
                        e.stopPropagation();
                        onAcceptSuggestedWalk();
                      }}
                      className="w-full h-full pr-1.5 py-0 rounded-sm bg-light-surface-container-lowest dark:bg-dark-surface-container text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft border border-dashed border-light-tertiary dark:border-dark-tertiary hover:bg-light-tertiary-soft dark:hover:bg-dark-tertiary-soft transition-colors duration-state-change flex items-center gap-1.5 text-left overflow-hidden"
                    >
                      <span className="w-[3px] self-stretch bg-light-tertiary dark:bg-dark-tertiary shrink-0" aria-hidden="true" />
                      <span className="font-title text-[11px] leading-[1.3] font-semibold text-light-tertiary dark:text-dark-tertiary truncate flex-1 min-w-0">
                        {tr('+ 20분 산책 추천')}
                      </span>
                      <span className="font-mono text-[0.625rem] leading-[1.2] text-light-tertiary dark:text-dark-tertiary tabular-nums shrink-0 hidden xl:inline">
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
                      <span className="font-mono text-[10.5px] text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                        {tr('오후 3:30 – 오후 3:50 · 클릭하여 추가')}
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
