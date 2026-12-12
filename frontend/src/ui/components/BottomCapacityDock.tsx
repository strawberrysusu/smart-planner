// 이 파일 한눈에 보기: BottomCapacityDock.tsx
// 달력 아래에서 선택한 날의 부담을 스푼 단위로 보여 주고 산책을 추가할 수 있는 부분이에요.
// 예를 들어 하루 기준량이 10이고 5를 소모하고 2를 회복할 계획이라면 3 / 10과 30% 막대가 나와요.
// 합계는 PlannerApp.tsx가 ../utils/calendarUtils.ts의 calculateDaySpoons로 계산해 넘겨줘요.
// 이 파일은 그 숫자에 어울리는 색·문구·버튼을 골라요. 별도의 일정 저장 요청은 부모에게 맡겨요.

import React from 'react';
import { TODAY_ISO } from '../data/seedEvents';
import { type DaySpoonSummary } from '../types/calendar';
import { formatMonthDay, formatSpoonCount, getSpoonMeterTone } from '../utils/calendarUtils';

// props는 부모가 넘기는 값과 함수예요. summary에 계산 결과, dailyCapacity에 하루 기준량이 들어와요.
// 버튼에 연결할 () => void는 누를 때 입력 없이 실행할 함수예요.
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

// 부모가 <BottomCapacityDock ... />을 그릴 때 아래 함수가 그 순간의 값으로 표시할 내용을 정해요.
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
  // 선택일과 화면을 불러올 때 계산한 오늘 날짜를 비교해요. 조건 ? A : B는 조건이 참이면 A, 거짓이면 B를 써요.
  const isToday = selectedDate === TODAY_ISO;
  const dateTitle = isToday ? `오늘 · ${formatMonthDay(selectedDate)}` : formatMonthDay(selectedDate);
  const mobileDateTitle = formatMonthDay(selectedDate);
  const tone = getSpoonMeterTone(summary, dailyCapacity);

  // if와 else if 중 처음 맞는 경우의 문구를 써요. 오늘이면 산책 추가 여부를 가장 먼저 봐요.
  // 두 문구의 '수요일'은 예시로 적힌 고정 글자예요. 실제 요일 또는 남은 양을 검사해 고르는 문구는 아니에요.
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

          {/* 오늘은 산책을 이미 추가했으면 버튼을 잠가요. 다른 날은 회복 추가 버튼을 보여 줘요. walkAdded는 현재 브라우저에 저장한 표시예요. */}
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

      {/* 큰 화면에서는 양옆 메뉴의 열림 여부에 맞춰 위치를 조절해요. summary.percent에 %를 붙인 값이 막대의 너비예요. */}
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
            {/* 두 종류의 버튼 모두 현재 PlannerApp에서는 quickAddRecovery로 이어져요. 선택한 날 15:30~15:50 일정을 만들어요.
                버튼에 적힌 -1.5는 고정 안내예요. 등록 후 계산되는 부담은 실제 날짜 라벨과 시간의 영향을 받아요. */}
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
