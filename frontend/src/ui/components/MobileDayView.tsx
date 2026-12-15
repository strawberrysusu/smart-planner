// 이 파일 한눈에 보기: MobileDayView.tsx
// 하루 일정을 위에서 아래로 펼치는 시간표예요. 작은 화면에서는 월간을 제외한 보기에,
// 넓은 화면에서는 일간 보기에 이 컴포넌트를 써요. 어떤 화면에서 불리는지는 PlannerApp.tsx에서 찾아보세요.
//
// '화요일 밤 10시~수요일 오전 7시'를 수요일에 본다고 해 볼게요.
// ../utils/eventDay.ts의 slicesForDay가 수요일의 00:00~07:00 구간을 돌려줘요.
// 이 구간으로 카드 위치를 정해요. 카드를 누르면 원래의 화요일 일정과 내가 누른 수요일 날짜가 함께 전달돼요.
// 종일은 시간표 위로, 빈 시각을 누른 동작은 새 일정 창으로 각각 연결돼요.

import { minuteClock, slicesForDay, spoonsForSlice } from '../utils/eventDay';
import { laneInsets, timeLanes } from '../utils/timeLanes';
import React, { useEffect, useRef } from 'react';
import { getCalendarDay, dateToneClass } from '../../holidayStore';
import { useSettingsPreferences } from '../../settingsPreferences';
import type { DayLabel } from '../../types';
import { customLabelsByDate } from '../data/serverEvents';
import { useEventQuickMenu, type OpenEventMenu } from './useEventQuickMenu';
import { CustomDayBadge } from './CustomDayBadge';
import { suggestedWalk } from '../utils/suggestedWalk';
import { useCalendarClock } from './useSeoulClock';
import { type CalendarEvent, type EnergyLayer, type TaskItem } from '../types/calendar';
import { calculateDaySpoons, formatFullDate, formatHour12h, formatMonthDay, formatSignedSpoons, formatEventSchedule, formatSliceTime, getEventColorClasses, getSpoonMeterTone, getWeekDates, parseIsoDate, timeToMinutes } from '../utils/calendarUtils';
import { lunarDateFor } from '../../lunarCalendar';
import { tr, weekdayLabel } from '../../i18n';

// props는 이 화면을 불러낸 쪽에서 넘겨준 값과 함수예요. 예를 들어 (iso: string) => void는
// '2026-12-12' 같은 글자를 받아 실행하고 결과값은 돌려줄 필요가 없다는 뜻이에요.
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

// 한 시간 60픽셀로 두면 1분이 세로 1픽셀에 해당해요. 위치와 크기를 계산할 때 공통으로 써요.
const HOUR_HEIGHT = 60;

// React가 호출하면 아래에서 화면을 만들어 반환해요. 값이 안 온 경우 공휴일은 표시하고 할 일은 빈 목록으로 시작해요.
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
  const quickMenu = useEventQuickMenu(onOpenEventMenu);
  const { date: today, minuteOfDay, timeZone } = useCalendarClock();
  // useRef는 실제 화면에 만들어진 요소를 가리킬 수 있어요. 아래 ref={scrollRef}인 시간표를 찾으면 연결점이 보여요.
  // 한 주의 날짜는 위쪽 버튼에 쓰고 0~23의 숫자 목록은 24시간 눈금에 써요.
  const scrollRef = useRef<HTMLDivElement | null>(null);
  const weekDates = getWeekDates(selectedDate, preferences.weekStartsOn);
  const hours = Array.from({ length: 24 }, (_, i) => i);

  // 처음 화면에 붙은 뒤 위에서 420픽셀(7시간) 아래로 스크롤해요. 끝의 빈 배열 [] 덕분에 날짜를 고를 때마다 위치를 되돌리지 않아요.
  useEffect(() => {
    if (scrollRef.current) {
      scrollRef.current.scrollTop = 420;
    }
  }, []);

  // filter는 조건에 맞는 것만 뽑아요. 표시할 분류를 고른 다음 오늘 구간을 구하고 종일·시간 지정을 나눠요.
  const visibleEvents = events.filter((ev) => visibleLayers[ev.layer]);
  const slices = slicesForDay(visibleEvents, selectedDate);
  const allDayEvents = slices.filter(({ event }) => event.isAllDay);
  const dayEvents = timeLanes(slices);
  // 부모가 선택일에 저장하므로 추천도 그 날짜에만 표시하고 지난 시간과 기존 일정은 가리지 않아요.
  const walk = suggestedWalk(selectedDate, timeZone);
  const walkStart = timeToMinutes(walk.startTime);
  const walkEnd = timeToMinutes(walk.endTime);
  const showSuggestedWalk = !walkAdded && visibleLayers.recovery &&
    (selectedDate > today || (selectedDate === today && minuteOfDay < walkStart)) &&
    !dayEvents.some(({ slice }) => slice.startMinute < walkEnd && slice.endMinute > walkStart);
  const isToday = selectedDate === today;
  const selectedHoliday = getCalendarDay(selectedDate, showHolidays).holiday;
  const badge = customLabelsByDate(visibleEvents, dayLabels).get(selectedDate);

  return (
    <div className="flex-1 flex flex-col min-h-0 bg-light-surface-container-lowest dark:bg-dark-surface-container-lowest relative">
      {/* 일주일 날짜 버튼이에요. map은 배열에서 한 항목씩 꺼내 날짜마다 버튼 하나를 만들어요. */}
      <div className="border-b border-light-outline-variant/50 dark:border-dark-outline-variant/60 bg-light-surface dark:bg-dark-surface px-2 py-2 shrink-0 z-20">
        <div className="grid grid-cols-7 gap-1 max-w-4xl mx-auto">
          {weekDates.map((iso) => {
            const d = parseIsoDate(iso);
            const day = getCalendarDay(iso, showHolidays);
            const { holiday } = day;
            const toneClass = dateToneClass(day, saturdayBlue);
            const lunar = showLunar ? lunarDateFor(iso) : null;
            const dateLabel = [formatFullDate(iso), lunar?.fullLabel, holiday].filter(Boolean).join(' · ');
            // 선택일은 눌림 상태(aria-pressed), 오늘은 현재 날짜(aria-current)로 표시해요. 오늘과 선택일은 다를 수 있어요.
            const isActive = iso === selectedDate;
            const isDayToday = iso === today;
            // 하루 부담을 숫자로 구한 뒤 문구와 색을 골라요. 예를 들어 percent가 40이면 막대는 칸 너비의 40%예요.
            const summary = calculateDaySpoons(events, iso, dailyCapacity, tasks);
            const tone = getSpoonMeterTone(summary, dailyCapacity);

            return (
              <button
                key={iso}
                type="button"
                onClick={() => onSelectDate(iso)}
                aria-current={isDayToday ? 'date' : undefined}
                aria-pressed={isActive}
                aria-label={`${dateLabel} · ${tone.label}`}
                title={`${dateLabel} · ${tone.label}`}
                className={`py-1.5 px-1 rounded-md flex flex-col items-center gap-1 transition-colors ${
                  isActive
                    ? 'bg-light-surface-container-low dark:bg-dark-surface-container-low'
                    : 'hover:bg-light-surface-container-low/70 dark:hover:bg-dark-surface-container-low/70'
                }`}
              >
                <span
                  className={`font-label text-label-sm ${isDayToday ? 'font-semibold' : ''} ${
                    toneClass || (isDayToday
                      ? 'text-light-tertiary dark:text-dark-tertiary'
                      : isActive
                        ? 'text-light-on-surface dark:text-dark-on-surface'
                        : 'text-light-on-surface-variant dark:text-dark-on-surface-variant')
                  }`}
                >
                  {weekdayLabel(d.getDay())}
                </span>
                <span
                  className={`font-title text-title-sm tabular-nums w-7 h-7 rounded-full flex items-center justify-center ${
                    isDayToday
                      ? 'bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink'
                      : 'text-light-on-surface dark:text-dark-on-surface'
                  } ${dateToneClass(day, saturdayBlue, isDayToday)} ${
                    isActive && !isDayToday ? 'ring-2 ring-inset ring-light-tertiary dark:ring-dark-tertiary' : ''
                  }`}
                >
                  {d.getDate()}
                </span>
                {lunar && (
                  <span aria-hidden="true" title={lunar.fullLabel}
                    className="font-label text-[0.5rem] leading-none tabular-nums text-light-on-surface-variant dark:text-dark-on-surface-variant">
                    음 {lunar.label}
                  </span>
                )}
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
        {badge && (
          <div className="max-w-4xl mx-auto mt-1.5 px-1">
            <CustomDayBadge label={badge} />
          </div>
        )}
        {/* 선택한 날짜에 표시할 공휴일 이름이 있으면 글자로 알려 줘요. 주말의 빨간색과 공휴일 이름은 별도로 결정해요. */}
        {selectedHoliday && (
          <p className="max-w-4xl mx-auto mt-1.5 px-1 font-label text-label-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
            {tr('선택한 공휴일: {0}', selectedHoliday)}
          </p>
        )}
      </div>

      {/* 종일 일정이 한 건이라도 있을 때만 이 줄을 만들어요. 눌렀을 때 원본을 넘길 수 있도록 구간 안의 event를 꺼내요. */}
      {allDayEvents.length > 0 && (
        <div className="border-b border-light-outline-variant/50 dark:border-dark-outline-variant/60 bg-light-surface dark:bg-dark-surface px-3 py-1.5 flex items-center gap-2 shrink-0">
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
                  className={`px-2 py-0.5 rounded-sm font-label text-label-sm truncate ${colorClasses.chip}`}
                >
                  {ev.title}
                </button>
              );
            })}
          </div>
        </div>
      )}

      {/* 스크롤할 수 있는 시간표 영역이에요. 위의 scrollRef가 이 div를 가리켜요. */}
      <div ref={scrollRef} className="flex-1 overflow-y-auto pb-2">
        <div className="grid grid-cols-[64px_1fr] md:grid-cols-[72px_1fr] relative min-h-[1440px]">
          {/* 왼쪽 시각 눈금이에요. 숫자 13을 formatHour12h로 '오후 1시'처럼 표시해요. */}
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

          {/* 오른쪽 시간표의 비어 보이는 칸도 버튼이에요. 해당 시각(hr)과 날짜를 부모에게 보내 입력 창에 미리 채워요. */}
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

            {/* 오늘에만 자정부터 지난 분만큼 아래에 선의 중심을 맞춰요. */}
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

            {/* 카드 하나당 이 계산을 한 번씩 해요. 원본은 ev로, 당일 시작과 끝은 분 단위로 꺼내요. */}
            {dayEvents.map(({ slice, column, columns, limit }) => {
              const { event: ev, startMinute: startMins, endMinute: endMins } = slice;
              // 09:30이라면 시작은 570분이라 위에서 570픽셀 내려가요. 한 시간짜리는 간격 2픽셀을 빼서 58픽셀이에요.
              // 짧은 일정은 누르기 쉽게 높이를 확보하되 자정 아래로는 넘치지 않게 Math.min으로 제한해요.
              const rawDurationMins = Math.max(15, endMins - startMins);
              const topPx = (startMins / 60) * HOUR_HEIGHT;
              const heightPx = Math.min((limit - startMins) / 60 * HOUR_HEIGHT, Math.max(22, ((endMins - startMins) / 60) * HOUR_HEIGHT - 2));
              // 35분 이하, 그보다 길지만 높이가 54픽셀 미만, 나머지로 나눠 카드에 들어갈 내용을 조절해요.
              const isMicro = rawDurationMins <= 35;
              const isCompact = !isMicro && heightPx < 54;
              const isSelected = ev.id === selectedEventId;
              const menu = quickMenu(ev);

              // 테두리는 선택 여부를, 색은 라벨을 나타내요. 도움말은 원본 일정 전체의 기간과 오늘에 해당하는 부담을 함께 보여 줘요.
              const colorClasses = getEventColorClasses(ev);
              const ringClass = isSelected ? 'ring-2 ring-light-ink dark:ring-dark-ink' : '';
              const dailySpoons = spoonsForSlice(slice);
              const tooltip = tr('{0} · {1} · 이날 {2} 스푼', ev.title, formatEventSchedule(ev), formatSignedSpoons(dailySpoons));

              // div에 버튼 역할과 키보드 초점을 주고 Enter와 스페이스바를 클릭과 연결해요.
              // stopPropagation은 바깥으로 클릭이 번지는 걸, preventDefault는 스페이스바로 페이지가 내려가는 걸 막아요.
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
                  {/* 작은 카드는 시작 시각과 부담량을 한 줄에 넣어요. 공간이 큰 카드는 formatSliceTime으로 오늘 구간의 시간 범위까지 보여 줘요. */}
                  {columns > 1 ? (
                    <>
                      <span className="sticky top-0 text-[0.75rem] font-semibold leading-tight truncate">{ev.title}</span>
                      {heightPx >= 50 && <span className="font-mono text-[0.6875rem] truncate">{formatSliceTime(slice)}</span>}
                    </>
                  ) : isMicro ? (
                    <>
                      <div className="flex items-center gap-1.5 min-w-0">
                        <span className="material-symbols-outlined text-[14px] shrink-0 opacity-85" aria-hidden="true">
                          {ev.icon}
                        </span>
                        <span className="font-title text-[0.75rem] leading-[1.3] font-semibold truncate">{ev.title}</span>
                      </div>
                      <span className="font-mono text-[0.6875rem] leading-[1.2] tabular-nums shrink-0 opacity-90 whitespace-nowrap">
                        {minuteClock(slice.startMinute)} · {formatSignedSpoons(dailySpoons)}
                      </span>
                    </>
                  ) : isCompact ? (
                    <>
                      <div className="flex items-center gap-2 min-w-0">
                        <span className="material-symbols-outlined text-[15px] shrink-0 opacity-90" aria-hidden="true">
                          {ev.icon}
                        </span>
                        <span className="font-title text-[0.8125rem] leading-[1.3] font-semibold truncate">{ev.title}</span>
                      </div>
                      <span className="font-mono text-mono-sm leading-[1.2] tabular-nums shrink-0 opacity-95 whitespace-nowrap">
                        {minuteClock(slice.startMinute)} · {formatSignedSpoons(dailySpoons)}
                      </span>
                    </>
                  ) : (
                    <>
                      <div className="sticky top-1 flex items-center justify-between gap-2 min-w-0">
                        <span className="font-title text-title-sm break-keep truncate">{ev.title}</span>
                        <span className="material-symbols-outlined text-[16px] shrink-0 opacity-90" aria-hidden="true">
                          {ev.icon}
                        </span>
                      </div>
                      <div className="flex items-center justify-between gap-2 min-w-0">
                        <span className="font-mono text-mono-sm tabular-nums opacity-90 truncate">
                          {formatSliceTime(slice)}
                        </span>
                        <span className="font-mono text-mono-sm tabular-nums opacity-95 shrink-0 whitespace-nowrap">
                          {tr('{0} 스푼', formatSignedSpoons(dailySpoons))}
                        </span>
                      </div>
                    </>
                  )}
                </div>
              );
            })}

            {/* 제안은 눌러야 실제 등록이 시작돼요. 부모의 quickAddRecovery가 서버 응답을 확인한 뒤 추가 여부를 바꿔요. */}
            {showSuggestedWalk && (
              <button
                type="button"
                title={timeZone !== 'Asia/Seoul' ? `${walk.startTime} ~ ${walk.endTime} · ${tr('20분 리프레시 산책')}` : tr('추천: 20분 산책 · {0} 오후 3:30 – 오후 3:50 (-1.5 스푼)', formatMonthDay(selectedDate))}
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
                  <span className="font-title text-[12px] leading-[1.3] font-semibold text-light-tertiary dark:text-dark-tertiary truncate">
                    {timeZone === 'Asia/Seoul' ? tr('추천: 오후 20분 리프레시 산책') : tr('20분 리프레시 산책')}
                  </span>
                </div>
                <span className="font-mono text-[11px] leading-[1.2] tabular-nums shrink-0 whitespace-nowrap">
                  {tr('오후 3:30 · -1.5 스푼')}
                </span>
              </button>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};
