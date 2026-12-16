import React from 'react';
import { suggestedWalk } from '../utils/suggestedWalk';
import { MossIcon } from './MossIcon';
import { useCalendarClock } from './useSeoulClock';
import { type DaySpoonSummary } from '../types/calendar';
import { formatMonthDay, formatSpoonCount, getSpoonMeterTone } from '../utils/calendarUtils';
import { tr } from '../../i18n';

interface BottomCapacityDockProps {
  selectedDate: string;
  summary: DaySpoonSummary;
  dailyCapacity: number;
  walkAdded: boolean;
  onAcceptSuggestedWalk: () => void;
  onOpenPanel: (panel: 'kokedama' | 'shop') => void;
}

const menuButton =
  'shrink-0 inline-flex items-center justify-center gap-1.5 min-w-10 min-h-10 px-2 sm:px-3 rounded-full bg-light-surface-container dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant font-label text-label-md text-light-on-surface dark:text-dark-on-surface whitespace-nowrap hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-highest transition-colors';

export const BottomCapacityDock: React.FC<BottomCapacityDockProps> = ({
  selectedDate,
  summary,
  dailyCapacity,
  walkAdded,
  onAcceptSuggestedWalk,
  onOpenPanel,
}) => {
  const { date: today, timeZone } = useCalendarClock();
  const walk = suggestedWalk(selectedDate, timeZone);
  const walkTitle = timeZone !== 'Asia/Seoul' ? `${formatMonthDay(selectedDate)} ${walk.startTime} ~ ${walk.endTime} · ${tr('20분 리프레시 산책')}` : tr('{0} 오후 3:30 ~ 3:50 산책', formatMonthDay(selectedDate));
  const walkLabel = walkAdded ? tr('산책 추가됨') : selectedDate === today ? tr('20분 산책 추가 (-1.5)') : tr('회복 추가 (-1.5)');
  const tone = getSpoonMeterTone(summary, dailyCapacity);

  const netStress = Math.round((summary.drain - summary.recovery) * 10) / 10;
  const ratioLabel =
    netStress < 0
      ? `-${formatSpoonCount(Math.abs(netStress))} / ${dailyCapacity}`
      : `${formatSpoonCount(summary.netLoad)} / ${dailyCapacity}`;

  return (
    <div className="min-w-0 flex-1 flex justify-center">
      <article className="w-full max-w-3xl px-2 py-1.5 md:py-2 rounded-full bg-light-surface-container-lowest dark:bg-dark-surface-container-high border border-light-outline-variant dark:border-dark-outline-variant shadow-lg flex items-center gap-2 md:gap-3">
        <button type="button" aria-label={tr('상점')} title={tr('상점')} onClick={() => onOpenPanel('shop')} className={menuButton}>
          <span className="material-symbols-outlined text-[20px]" aria-hidden="true">
            storefront
          </span>
          <span className="max-sm:hidden">{tr('상점')}</span>
        </button>

        <div className="flex flex-col flex-1 min-w-0">
          {/* 어느 날의 스푼인지는 달력 위에 이미 보여서, 여기서는 마우스를 올렸을 때만 알려요. */}
          <span title={formatMonthDay(selectedDate)} className={`font-mono text-mono-sm md:text-mono-md tabular-nums whitespace-nowrap ${tone.textClass}`}>
            {tr('{0} 스푼', ratioLabel)}
          </span>
          <p className="font-body text-body-sm leading-tight text-light-on-surface-variant dark:text-dark-on-surface-variant line-clamp-2">
            {tr('스푼을 모아 이끼풀을 키워보세요!')}
          </p>
        </div>

        <button
          type="button"
          disabled={walkAdded}
          aria-label={walkLabel}
          title={walkTitle}
          onClick={onAcceptSuggestedWalk}
          className="shrink-0 inline-flex items-center justify-center gap-1.5 min-w-10 min-h-10 px-2 md:px-3 rounded-full bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft border border-light-outline-variant dark:border-dark-outline-variant font-label text-label-md whitespace-nowrap transition-colors enabled:hover:bg-light-tertiary dark:enabled:hover:bg-dark-tertiary enabled:hover:text-light-on-tertiary dark:enabled:hover:text-dark-on-tertiary disabled:opacity-60 disabled:cursor-default"
        >
          <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
            {walkAdded || selectedDate === today ? 'directions_walk' : 'spa'}
          </span>
          <span className="max-md:hidden">{walkLabel}</span>
        </button>

        <button type="button" aria-label={tr('이끼풀')} title={tr('이끼풀')} onClick={() => onOpenPanel('kokedama')} className={menuButton}>
          <MossIcon className="size-7" />
          <span className="max-sm:hidden">{tr('이끼풀')}</span>
        </button>
      </article>
    </div>
  );
};
