// 이 파일 한눈에 보기: BottomCapacityDock.tsx
// 달력 아래에서 선택한 날의 부담을 스푼 단위로 보여 주고 산책을 추가할 수 있는 부분이에요.
// 예를 들어 하루 기준량이 10이고 5를 소모하고 2를 회복할 계획이라면 3 / 10과 30% 막대가 나와요.
// 합계는 PlannerApp.tsx가 ../utils/calendarUtils.ts의 calculateDaySpoons로 계산해 넘겨줘요.
// 이 파일은 그 숫자에 어울리는 색·문구·버튼을 골라요. 별도의 일정 저장 요청은 부모에게 맡겨요.

import React from 'react';
import { suggestedWalk } from '../utils/suggestedWalk';
import { useCalendarClock } from './useSeoulClock';
import { type DaySpoonSummary } from '../types/calendar';
import { formatMonthDay, formatSpoonCount, getSpoonMeterTone, timeToMinutes } from '../utils/calendarUtils';
import { tr } from '../../i18n';

// props는 부모가 넘기는 값과 함수예요. summary에 계산 결과, dailyCapacity에 하루 기준량이 들어와요.
// 버튼에 연결할 () => void는 누를 때 입력 없이 실행할 함수예요.
interface BottomCapacityDockProps {
  selectedDate: string;
  summary: DaySpoonSummary;
  dailyCapacity: number;
  walkAdded: boolean;
  onAcceptSuggestedWalk: () => void;
  onQuickAddRecovery: () => void;
}

// 부모가 <BottomCapacityDock ... />을 그릴 때 아래 함수가 그 순간의 값으로 표시할 내용을 정해요.
export const BottomCapacityDock: React.FC<BottomCapacityDockProps> = ({
  selectedDate,
  summary,
  dailyCapacity,
  walkAdded,
  onAcceptSuggestedWalk,
  onQuickAddRecovery,
}) => {
  const { date: today, minuteOfDay, timeZone } = useCalendarClock();
  const walk = suggestedWalk(selectedDate, timeZone);
  const isToday = selectedDate === today;
  const suggestWalk = isToday && !walkAdded && minuteOfDay < timeToMinutes(walk.startTime);
  const walkTitle = timeZone !== 'Asia/Seoul' ? `${formatMonthDay(selectedDate)} ${walk.startTime} ~ ${walk.endTime} · ${tr('20분 리프레시 산책')}` : tr('{0} 오후 3:30 ~ 3:50 산책', formatMonthDay(selectedDate));
  const dateTitle = isToday ? tr('오늘 · {0}', formatMonthDay(selectedDate)) : formatMonthDay(selectedDate);
  const mobileDateTitle = formatMonthDay(selectedDate);
  const tone = getSpoonMeterTone(summary, dailyCapacity);

  // 지난 시간을 앞으로 할 산책처럼 추천하지 않아요. 날짜와 요일은 위의 선택일 제목에 표시해요.
  let message = tr('회복을 위한 여유 시간이 충분한 날입니다.');
  if (suggestWalk) {
    message = timeZone === 'Asia/Seoul' ? tr('오후 3시 30분에 20분 산책을 추가해 볼까요?') : walkTitle;
  } else if (walkAdded) {
    message = timeZone === 'Asia/Seoul' ? tr('오후 3시 30분에 20분 산책을 추가했어요.') : `${walk.startTime} · ${tr('산책 추가됨')}`;
  } else if (tone.zone === 'overload') {
    message = tr('하루 스푼 여유분이 거의 찼습니다. 짧은 휴식 버퍼를 두세요.');
  } else if (tone.zone === 'caution') {
    message = tr('집중 및 협업 일정이 많은 날입니다. 오후에 숨 고를 틈을 남겨두세요.');
  } else if (tone.zone === 'balanced') {
    message = tr('집중과 회복의 균형이 알맞게 잡혀 있습니다.');
  } else if (summary.isRestOnly) {
    message = tr('휴식과 재충전 중심으로 구성된 차분한 날입니다.');
  }

  // 소모에서 회복을 빼고 소수 첫째 자리까지 반올림해요. 회복이 더 크면 -를 붙여 '회복이 얼마나 더 큰가'도 보여 줘요.
  const netStress = Math.round((summary.drain - summary.recovery) * 10) / 10;
  const ratioLabel =
    netStress < 0
      ? `-${formatSpoonCount(Math.abs(netStress))} / ${dailyCapacity}`
      : `${formatSpoonCount(summary.netLoad)} / ${dailyCapacity}`;

  // 남은 부담이 큰 구간부터 배터리 모양을 정해요. 문자열은 아이콘 글꼴이 어떤 그림을 보여 줄지 정하는 이름이에요.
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
      {/* 좁은 화면에는 날짜와 수치, 버튼을 한 줄에 맞춰요. 아래 넓은 화면에서도 같은 tone과 ratioLabel을 사용해요. */}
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
                {suggestWalk ? tr('오후 3:30 산책을 추가할까요?') : `${tone.label} · ${message}`}
              </p>
            </div>
          </div>

          {/* 선택한 날에 산책이 이미 있으면 다시 추가할 수 없게 해요. */}
          {isToday || walkAdded ? (
            <button
              type="button"
              disabled={walkAdded}
              title={walkTitle}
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
              <span>{walkAdded ? tr('추가됨') : tr('-1.5 산책')}</span>
            </button>
          ) : (
            <button
              type="button"
              title={walkTitle}
              onClick={onQuickAddRecovery}
              className="shrink-0 inline-flex items-center justify-center gap-1 px-3 py-1.5 min-h-[32px] rounded-full bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft border border-light-outline-variant dark:border-dark-outline-variant hover:bg-light-tertiary dark:hover:bg-dark-tertiary hover:text-light-on-tertiary dark:hover:text-dark-on-tertiary font-label text-label-sm whitespace-nowrap transition-colors"
            >
              <span className="material-symbols-outlined text-[14px]" aria-hidden="true">
                spa
              </span>
              <span>{tr('-회복')}</span>
            </button>
          )}
        </article>
      </div>

      {/* 달력과 같은 너비를 쓰면 양옆 메뉴를 접거나 펼칠 때 함께 맞춰져요. */}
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

          <div className="flex items-center gap-gutter-sm shrink-0">
            {/* 두 종류의 버튼 모두 현재 PlannerApp에서는 quickAddRecovery로 이어져요. 선택한 날 15:30~15:50 일정을 만들어요.
                버튼에 적힌 -1.5는 고정 안내예요. 등록 후 계산되는 부담은 실제 날짜 라벨과 시간의 영향을 받아요. */}
            {isToday || walkAdded ? (
              <button
                type="button"
                disabled={walkAdded}
                title={walkTitle}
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
                <span>{walkAdded ? tr('산책 추가됨') : tr('20분 산책 추가 (-1.5)')}</span>
              </button>
            ) : (
              <button
                type="button"
                title={walkTitle}
                onClick={onQuickAddRecovery}
                className="inline-flex items-center justify-center gap-1.5 px-4 py-1.5 min-h-[34px] rounded-full bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft border border-light-outline-variant dark:border-dark-outline-variant hover:bg-light-tertiary dark:hover:bg-dark-tertiary hover:text-light-on-tertiary dark:hover:text-dark-on-tertiary font-label text-label-md whitespace-nowrap transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] active:scale-[0.97] cursor-pointer"
              >
                <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
                  spa
                </span>
                <span>{tr('회복 추가 (-1.5)')}</span>
              </button>
            )}
          </div>
        </article>
      </div>
    </>
  );
};
