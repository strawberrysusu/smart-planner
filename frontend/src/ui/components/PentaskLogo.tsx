import React from 'react';
import type { AppSection } from '../types/calendar';
import { tr } from '../../i18n';

interface PentaskLogoProps {
  className?: string;
}

export const PentaskLogo: React.FC<PentaskLogoProps> = ({ className = 'w-4 h-4' }) => {
  return (
    <svg viewBox="125 100 800 800" aria-hidden="true" className={className}>
      <path
        className="fill-[#000000] dark:fill-[#f4f7f6]"
        d="M472 206Q512 180 552 206L641 271Q628 335 648 407L680 430Q758 433 820 401L844 418Q881 446 867 493L758 830Q742 875 694 875H330Q282 875 266 830L157 493Q143 446 180 418Z"
      />
      <path
        className="fill-[#ffffff] dark:fill-[#171b19]"
        d="M648 407L680 430L500 712Q478 741 448 718L325 589Q315 577 325 565L348 541Q360 529 373 541L467 628Z"
      />
      <path
        className="fill-[#3e6b45] dark:fill-[#83cc91]"
        d="M677 372C641 195 792 141 895 126C907 261 851 397 701 395L809 232Q812 223 803 232Z"
      />
    </svg>
  );
};

interface PentaskHomeButtonProps {
  activeSection: AppSection;
  onClick: () => void;
  inDrawer?: boolean;
}

export function PentaskHomeButton({ activeSection, onClick, inDrawer = false }: PentaskHomeButtonProps) {
  const isCalendar = activeSection === 'calendar';
  return (
    <button
      type="button"
      aria-label={isCalendar ? tr('펜타스크 홈으로 새로고침') : tr('펜타스크 캘린더로 돌아가기')}
      title={isCalendar ? tr('새로고침하여 오늘 날짜로 이동') : tr('캘린더로 돌아가기')}
      onClick={onClick}
      className="inline-flex min-h-10 items-center gap-2 shrink-0 -mx-1.5 px-1.5 rounded-lg cursor-pointer text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high focus-visible:outline-2 focus-visible:outline-offset-2 active:scale-[0.97] transition-colors"
    >
      <PentaskLogo className={inDrawer ? 'w-7 h-7' : 'w-7 h-7 md:w-8 md:h-8 lg:w-9 lg:h-9'} />
      <span className={`font-headline text-headline-md tracking-tight whitespace-nowrap ${inDrawer ? '' : 'hidden xl:inline'}`}>
        pentask
      </span>
    </button>
  );
}
