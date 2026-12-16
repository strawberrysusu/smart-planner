import React from 'react';
import { useCalendarClock } from './useSeoulClock';
import { type DaySpoonSummary } from '../types/calendar';
import { formatMonthDay, formatSpoonCount, getSpoonMeterTone } from '../utils/calendarUtils';
import { tr } from '../../i18n';

interface BottomCapacityDockProps {
  selectedDate: string;
  summary: DaySpoonSummary;
  dailyCapacity: number;
}

export const BottomCapacityDock: React.FC<BottomCapacityDockProps> = ({
  selectedDate,
  summary,
  dailyCapacity,
}) => {
  const { date: today } = useCalendarClock();
  const isToday = selectedDate === today;
  const dateTitle = isToday ? tr('오늘 · {0}', formatMonthDay(selectedDate)) : formatMonthDay(selectedDate);
  const mobileDateTitle = formatMonthDay(selectedDate);
  const tone = getSpoonMeterTone(summary, dailyCapacity);

  let message = tr('회복을 위한 여유 시간이 충분한 날입니다.');
  if (tone.zone === 'overload') {
    message = tr('하루 스푼 여유분이 거의 찼습니다.');
  } else if (tone.zone === 'caution') {
    message = tr('집중 및 협업 일정이 많은 날입니다.');
  } else if (tone.zone === 'balanced') {
    message = tr('집중과 회복의 균형이 알맞게 잡혀 있습니다.');
  } else if (summary.isRestOnly) {
    message = tr('휴식과 재충전 중심으로 구성된 차분한 날입니다.');
  }

  const netStress = Math.round((summary.drain - summary.recovery) * 10) / 10;
  const ratioLabel =
    netStress < 0
      ? `-${formatSpoonCount(Math.abs(netStress))} / ${dailyCapacity}`
      : `${formatSpoonCount(summary.netLoad)} / ${dailyCapacity}`;

  const batteryIcon =
    tone.zone === 'overload'
      ? 'battery_alert'
      : tone.zone === 'caution'
        ? 'battery_charging_80'
        : tone.zone === 'balanced'
          ? 'battery_charging_60'
          : 'battery_charging_full';

  return (
    <>
      <div className="md:hidden min-w-0 flex-1">
        <article className="px-2 sm:px-3.5 py-2 rounded-full bg-light-surface-container-lowest dark:bg-dark-surface-container-high border border-light-outline-variant dark:border-dark-outline-variant shadow-lg flex items-center justify-between gap-2">
          <div className="flex items-center gap-1.5 min-w-0">
            <div className={`hidden min-[430px]:flex w-8 h-8 rounded-full items-center justify-center shrink-0 ${tone.badgeClass}`}>
              <span className="material-symbols-outlined material-symbols-filled text-[16px]" aria-hidden="true">
                {batteryIcon}
              </span>
            </div>
            <div className="flex flex-col min-w-0">
              <div className="flex items-center gap-1.5">
                <span className="font-title text-label-md text-light-on-surface dark:text-dark-on-surface tabular-nums whitespace-nowrap max-[410px]:hidden">
                  {mobileDateTitle}
                </span>
                <span className={`font-mono text-mono-sm tabular-nums whitespace-nowrap ${tone.textClass}`}>
                  {ratioLabel}<span className="min-[410px]:hidden">{tr(' 스푼')}</span>
                </span>
              </div>
              <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant truncate">
                {`${tone.label} · ${message}`}
              </p>
            </div>
          </div>
        </article>
      </div>

      <div className="hidden md:flex w-full justify-center">
        <article className="w-full max-w-3xl px-4 py-2 rounded-full bg-light-surface-container-lowest dark:bg-dark-surface-container-high border border-light-outline-variant dark:border-dark-outline-variant shadow-lg flex items-center justify-between gap-3">
          <div className="flex items-center gap-gutter-sm lg:gap-gutter-md flex-1 min-w-0">
            <div className={`w-9 h-9 rounded-full flex items-center justify-center shrink-0 transition-colors ${tone.badgeClass}`}>
              <span className="material-symbols-outlined material-symbols-filled text-[18px]" aria-hidden="true">
                {batteryIcon}
              </span>
            </div>
            <div className="flex flex-col flex-1 min-w-0">
              <div className="flex items-center gap-2 lg:gap-gutter-sm min-w-0 overflow-hidden">
                <span className="font-title text-title-sm text-light-on-surface dark:text-dark-on-surface tabular-nums whitespace-nowrap shrink-0">
                  {dateTitle}
                </span>
                <div className="hidden xl:block w-14 lg:w-16 h-2 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high overflow-hidden shrink-0">
                  <div
                    className={`h-full rounded-full transition-all duration-surface-enter ${tone.barGradientClass}`}
                    style={{ width: `${summary.percent}%` }}
                  />
                </div>
                <span className={`font-mono text-mono-md tabular-nums whitespace-nowrap shrink-0 ${tone.textClass}`}>
                  {tr('{0} 스푼', ratioLabel)}
                </span>
                <span className={`hidden xl:inline font-label text-label-sm whitespace-nowrap shrink-0 ${tone.textClass}`}>
                  · {tone.label}
                </span>
              </div>
              <p
                title={message}
                className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant truncate"
              >
                {message}
              </p>
            </div>
          </div>
        </article>
      </div>
    </>
  );
};
