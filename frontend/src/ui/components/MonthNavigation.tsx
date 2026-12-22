import { tr } from '../../i18n';
import { DateJump } from './DateJump';

interface MonthNavigationProps {
  selectedDate: string;
  onToday: () => void;
  onPrev: () => void;
  onNext: () => void;
  onJumpDate: (iso: string) => void;
  onOpen?: () => void;
  prevLabel?: string;
  nextLabel?: string;
  preview?: boolean;
}

export function MonthNavigation({
  selectedDate,
  onToday,
  onPrev,
  onNext,
  onJumpDate,
  onOpen = () => {},
  prevLabel = tr('이전 {0}', tr('달')),
  nextLabel = tr('다음 {0}', tr('달')),
  preview = false,
}: MonthNavigationProps) {
  return (
    <div className="flex items-center gap-1 lg:gap-gutter-sm shrink-0">
      <button
        type="button"
        onClick={onToday}
        className={`${preview ? 'inline-flex' : 'hidden md:inline-flex'} items-center justify-center px-3 lg:px-gutter-md py-gutter-xs min-h-[36px] rounded-full bg-light-surface-container-lowest dark:bg-dark-surface-container-low text-light-on-surface dark:text-dark-on-surface border border-light-outline-variant dark:border-dark-outline-variant font-label text-label-md hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-high transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] active:scale-[0.97] whitespace-nowrap shrink-0`}
      >
        {preview ? tr('오늘') : tr('Today')}
      </button>

      <div className={`month-nav-arrows ${preview ? 'flex' : 'hidden md:flex'} items-center gap-0.5 lg:gap-gutter-xs`}>
        <button
          type="button"
          onClick={onPrev}
          aria-label={prevLabel}
          className="inline-flex items-center justify-center w-9 h-9 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high hover:text-light-on-surface dark:hover:text-dark-on-surface transition-all duration-200 active:scale-95"
        >
          <span className="material-symbols-outlined text-[18px] lg:text-[20px]" aria-hidden="true">
            chevron_left
          </span>
        </button>
        <button
          type="button"
          onClick={onNext}
          aria-label={nextLabel}
          className="inline-flex items-center justify-center w-9 h-9 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high hover:text-light-on-surface dark:hover:text-dark-on-surface transition-all duration-200 active:scale-95"
        >
          <span className="material-symbols-outlined text-[18px] lg:text-[20px]" aria-hidden="true">
            chevron_right
          </span>
        </button>
      </div>

      <DateJump selectedDate={selectedDate} onJumpDate={onJumpDate} onOpen={onOpen} />
    </div>
  );
}
