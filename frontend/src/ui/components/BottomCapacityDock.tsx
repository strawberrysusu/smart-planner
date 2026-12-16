import React from 'react';
import { MossIcon } from './MossIcon';
import { type DaySpoonSummary } from '../types/calendar';
import { formatMonthDay, formatSpoonCount, getSpoonMeterTone } from '../utils/calendarUtils';
import { tr } from '../../i18n';

interface BottomCapacityDockProps {
  selectedDate: string;
  summary: DaySpoonSummary;
  dailyCapacity: number;
  onOpenPanel: (panel: 'kokedama' | 'shop') => void;
}

const menuButton =
  'shrink-0 inline-flex items-center justify-center gap-1.5 min-w-10 min-h-10 px-2 sm:px-3 rounded-full bg-light-surface-container dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant font-label text-label-md text-light-on-surface dark:text-dark-on-surface whitespace-nowrap hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-highest transition-colors';

export const BottomCapacityDock: React.FC<BottomCapacityDockProps> = ({
  selectedDate,
  summary,
  dailyCapacity,
  onOpenPanel,
}) => {
  const tone = getSpoonMeterTone(summary, dailyCapacity);

  const netStress = Math.round((summary.drain - summary.recovery) * 10) / 10;
  const ratioLabel =
    netStress < 0
      ? `-${formatSpoonCount(Math.abs(netStress))} / ${dailyCapacity}`
      : `${formatSpoonCount(summary.netLoad)} / ${dailyCapacity}`;

  return (
    <div className="min-w-0 flex-1 flex justify-center">
      <article className="w-full max-w-3xl px-2 py-1.5 md:py-2 rounded-full bg-light-surface-container-lowest dark:bg-dark-surface-container-high border border-light-outline-variant dark:border-dark-outline-variant shadow-lg flex items-center gap-2 md:gap-3">
        <button type="button" aria-label={tr('이끼풀')} title={tr('이끼풀')} onClick={() => onOpenPanel('kokedama')} className={menuButton}>
          <MossIcon className="size-7" />
          <span className="max-sm:hidden">{tr('이끼풀')}</span>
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

        <button type="button" aria-label={tr('상점')} title={tr('상점')} onClick={() => onOpenPanel('shop')} className={menuButton}>
          <span className="material-symbols-outlined text-[20px]" aria-hidden="true">
            storefront
          </span>
          <span className="max-sm:hidden">{tr('상점')}</span>
        </button>
      </article>
    </div>
  );
};
