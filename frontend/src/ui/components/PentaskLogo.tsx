import React from 'react';
import type { AppSection } from '../types/calendar';
import { tr } from '../../i18n';

interface PentaskLogoProps {
  className?: string;
}

export const PentaskLogo: React.FC<PentaskLogoProps> = ({ className = 'w-4 h-4' }) => {
  return (
    <svg
      viewBox="0 0 24 24"
      fill="none"
      aria-hidden="true"
      className={className}
    >
      <polygon
        points="12,2.5 21,9.2 17.5,20 6.5,20 3,9.2"
        stroke="currentColor"
        strokeWidth="2"
        strokeLinejoin="round"
      />
      <path
        d="M8.5 12.2L11 14.7L15.8 9.6"
        stroke="#6DB89C"
        strokeWidth="2.2"
        strokeLinecap="round"
        strokeLinejoin="round"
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
      <span className={`w-7 h-7 rounded-md bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink flex items-center justify-center ${inDrawer ? '' : 'md:w-8 md:h-8 lg:w-9 lg:h-9 shadow-xs'}`}>
        <PentaskLogo className={inDrawer ? 'w-4 h-4' : 'w-4 h-4 md:w-[18px] md:h-[18px] lg:w-5 lg:h-5'} />
      </span>
      <span className={`font-headline text-headline-md tracking-tight whitespace-nowrap ${inDrawer ? '' : 'hidden xl:inline'}`}>
        pentask
      </span>
    </button>
  );
}
