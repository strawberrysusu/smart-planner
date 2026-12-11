import React from 'react';
import { TODAY_ISO } from '../data/seedEvents';
import { type DaySpoonSummary } from '../types/calendar';
import { formatMonthDay, formatSpoonCount, getSpoonMeterTone } from '../utils/calendarUtils';

interface BottomCapacityDockProps {
  selectedDate: string;
  summary: DaySpoonSummary;
  dailyCapacity: number;
  sidebarOpen: boolean;
  rightPanelOpen: boolean;
  walkAdded: boolean;
  onAcceptSuggestedWalk: () => void;
  onQuickAddRecovery: () => void;
}

export const BottomCapacityDock: React.FC<BottomCapacityDockProps> = ({
  selectedDate,
  summary,
  dailyCapacity,
  sidebarOpen,
  rightPanelOpen,
  walkAdded,
  onAcceptSuggestedWalk,
  onQuickAddRecovery,
}) => {
  const isToday = selectedDate === TODAY_ISO;
  const dateTitle = isToday ? `오늘 · ${formatMonthDay(selectedDate)}` : formatMonthDay(selectedDate);
  const mobileDateTitle = formatMonthDay(selectedDate);
  const tone = getSpoonMeterTone(summary, dailyCapacity);

  let message = '회복을 위한 여유 시간이 충분한 날입니다.';
  if (isToday && !walkAdded) {
    message = '수요일 일정이 꽤 찼어요 — 오후 3시 30분에 20분 산책을 추가해 볼까요?';
  } else if (isToday && walkAdded) {
    message = '오후 3시 30분 20분 산책이 추가되어 수요일 페이스가 한결 균형 잡혔습니다.';
  } else if (tone.zone === 'overload') {
    message = '오늘 하루 스푼 여유분이 거의 찼습니다. 짧은 휴식 버퍼를 두세요.';
  } else if (tone.zone === 'caution') {
    message = '집중 및 협업 일정이 많은 날입니다. 오후에 숨 고를 틈을 남겨두세요.';
  } else if (tone.zone === 'balanced') {
    message = '오늘 집중과 회복의 균형이 알맞게 잡혀 있습니다.';
  } else if (summary.isRestOnly) {
    message = '휴식과 재충전 중심으로 구성된 차분한 날입니다.';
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
      {/* Mobile Bottom Capacity Pill */}
      <div className="md:hidden fixed bottom-3 left-3 right-3 z-20 pointer-events-none">
        <article className="pointer-events-auto px-3.5 py-2 rounded-full bg-light-surface-container-lowest dark:bg-dark-surface-container-high border border-light-outline-variant dark:border-dark-outline-variant shadow-lg flex items-center justify-between gap-2">
          <div className="flex items-center gap-2.5 min-w-0">
            <div className={`w-8 h-8 rounded-full flex items-center justify-center shrink-0 ${tone.badgeClass}`}>
              <span className="material-symbols-outlined material-symbols-filled text-[16px]" aria-hidden="true">
                {batteryIcon}
              </span>
            </div>
            <div className="flex flex-col min-w-0">
              <div className="flex items-center gap-1.5">
                <span className="font-title text-label-md text-light-on-surface dark:text-dark-on-surface tabular-nums whitespace-nowrap">
                  {mobileDateTitle}
                </span>
                <span className={`font-mono text-mono-sm tabular-nums whitespace-nowrap ${tone.textClass}`}>
                  {ratioLabel}
                </span>
              </div>
              <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant truncate">
                {isToday && !walkAdded ? '오후 3:30 산책을 추가할까요?' : `${tone.label} · ${message}`}
              </p>
            </div>
          </div>

          {isToday ? (
            <button
              type="button"
              disabled={walkAdded}
              onClick={onAcceptSuggestedWalk}
              className={`shrink-0 inline-flex items-center justify-center gap-1 px-3 py-1.5 min-h-[32px] rounded-full bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft border border-light-outline-variant dark:border-dark-outline-variant font-label text-label-sm whitespace-nowrap transition-colors ${
                walkAdded
                  ? 'opacity-60 cursor-default'
                  : 'hover:bg-light-tertiary dark:hover:bg-dark-tertiary hover:text-light-on-tertiary dark:hover:text-dark-on-tertiary'
              }`}
            >
              <span className="material-symbols-outlined text-[14px]" aria-hidden="true">
                directions_walk
              </span>
              <span>{walkAdded ? '추가됨' : '-1.5 산책'}</span>
            </button>
          ) : (
            <button
              type="button"
              onClick={onQuickAddRecovery}
              className="shrink-0 inline-flex items-center justify-center gap-1 px-3 py-1.5 min-h-[32px] rounded-full bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft border border-light-outline-variant dark:border-dark-outline-variant hover:bg-light-tertiary dark:hover:bg-dark-tertiary hover:text-light-on-tertiary dark:hover:text-dark-on-tertiary font-label text-label-sm whitespace-nowrap transition-colors"
            >
              <span className="material-symbols-outlined text-[14px]" aria-hidden="true">
                spa
              </span>
              <span>-회복</span>
            </button>
          )}
        </article>
      </div>

      {/* Tablet & Desktop Bottom-Dock Capacity Bar */}
      <div
        className={`hidden md:flex fixed bottom-4 z-20 justify-center pointer-events-none transition-[left,right] duration-300 ease-[cubic-bezier(0.2,0,0,1)] ${
          sidebarOpen ? 'left-[72px] lg:left-[272px]' : 'left-[72px]'
        } ${rightPanelOpen ? 'right-4 md:right-[72px] lg:right-[336px]' : 'right-4 md:right-[72px] lg:right-[72px]'}`}
      >
        <article className="pointer-events-auto w-full max-w-3xl px-4 py-2 rounded-full bg-light-surface-container-lowest dark:bg-dark-surface-container-high border border-light-outline-variant dark:border-dark-outline-variant shadow-lg flex items-center justify-between gap-3">
          <div className="flex items-center gap-gutter-sm lg:gap-gutter-md flex-1 min-w-0">
            <div className={`w-9 h-9 rounded-full flex items-center justify-center shrink-0 transition-colors ${tone.badgeClass}`}>
              <span className="material-symbols-outlined material-symbols-filled text-[18px]" aria-hidden="true">
                {batteryIcon}
              </span>
            </div>
            <div className="flex flex-col flex-1 min-w-0">
              <div className="flex items-center gap-2 lg:gap-gutter-sm min-w-0">
                <span className="font-title text-title-sm text-light-on-surface dark:text-dark-on-surface tabular-nums whitespace-nowrap shrink-0">
                  {dateTitle}
                </span>
                <div className="w-14 lg:w-16 h-2 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high overflow-hidden shrink-0">
                  <div
                    className={`h-full rounded-full transition-all duration-surface-enter ${tone.barGradientClass}`}
                    style={{ width: `${summary.percent}%` }}
                  />
                </div>
                <span className={`font-mono text-mono-md tabular-nums whitespace-nowrap shrink-0 ${tone.textClass}`}>
                  {ratioLabel} 스푼
                </span>
                <span className={`hidden lg:inline font-label text-label-sm whitespace-nowrap shrink-0 ${tone.textClass}`}>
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

          <div className="flex items-center gap-gutter-sm shrink-0">
            {isToday ? (
              <button
                type="button"
                disabled={walkAdded}
                onClick={onAcceptSuggestedWalk}
                className={`inline-flex items-center justify-center gap-1.5 lg:gap-gutter-xs px-4 lg:px-gutter-md py-1.5 lg:py-gutter-xs min-h-[34px] rounded-full bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft border border-light-outline-variant dark:border-dark-outline-variant font-label text-label-md whitespace-nowrap transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] ${
                  walkAdded
                    ? 'opacity-60 cursor-default'
                    : 'hover:bg-light-tertiary dark:hover:bg-dark-tertiary hover:text-light-on-tertiary dark:hover:text-dark-on-tertiary active:scale-[0.97] cursor-pointer'
                }`}
              >
                <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
                  directions_walk
                </span>
                <span>{walkAdded ? '산책 추가됨' : '20분 산책 추가 (-1.5)'}</span>
              </button>
            ) : (
              <button
                type="button"
                onClick={onQuickAddRecovery}
                className="inline-flex items-center justify-center gap-1.5 px-4 py-1.5 min-h-[34px] rounded-full bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft border border-light-outline-variant dark:border-dark-outline-variant hover:bg-light-tertiary dark:hover:bg-dark-tertiary hover:text-light-on-tertiary dark:hover:text-dark-on-tertiary font-label text-label-md whitespace-nowrap transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] active:scale-[0.97] cursor-pointer"
              >
                <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
                  spa
                </span>
                <span>회복 추가 (-1.5)</span>
              </button>
            )}
          </div>
        </article>
      </div>
    </>
  );
};
