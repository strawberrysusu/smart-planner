import { memo, useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import { currentLanguage, tr } from '../../i18n';
import { useOverlayBack, type OverlayHistory } from '../../useOverlayBack';
import type { ViewMode } from '../types/calendar';
import { formatMonthName, formatYearMonth } from '../utils/calendarUtils';
import { MiniCalendar } from './MiniCalendar';

interface Props {
  selectedDate: string;
  showHolidays: boolean;
  viewMode?: ViewMode;
  onJumpDate: (date: string) => void;
  onToday: () => void;
  overlay?: OverlayHistory;
}

const minYear = 1900;
const maxYear = 2999;
const twoDigits = (n: number) => String(n).padStart(2, '0');

export function MobileMonthPicker({ selectedDate, showHolidays, viewMode = 'month', onJumpDate, onToday, overlay }: Props) {
  const dialog = useRef<HTMLDialogElement>(null);
  const trigger = useRef<HTMLButtonElement>(null);
  const [open, setOpen] = useState(false);
  const back = useOverlayBack(overlay, () => dialog.current?.close());
  const isCalendarSheet = viewMode !== 'month';
  const openDialog = () => {
    if (!dialog.current || dialog.current.open) return;
    dialog.current.showModal();
    setOpen(true);
    back.opened();
  };

  const month = formatMonthName(selectedDate);
  const label = tr('{0}, 날짜 이동', formatYearMonth(selectedDate));

  return (
    <>
      <h1 className="min-w-0 font-headline text-headline-md">
        <button ref={trigger} type="button" aria-haspopup="dialog" aria-label={label} aria-expanded={open}
          className="flex max-w-full min-h-11 items-center gap-1 px-1"
          onClick={openDialog}>
          <span className="truncate">{month}</span>
          <span aria-hidden="true" className="material-symbols-outlined text-[18px]">expand_more</span>
        </button>
      </h1>
      <dialog ref={dialog} aria-label={label} onClose={() => {
        setOpen(false);
        back.close();
        trigger.current?.focus({ preventScroll: true });
      }}
        onClick={e => { if (e.target === e.currentTarget) back.close(); }}
        className={isCalendarSheet
          ? 'fixed inset-x-0 top-0 m-0 w-full max-w-none h-[60dvh] max-h-[90dvh] rounded-b-2xl shadow-xl bg-light-surface dark:bg-dark-surface text-light-on-surface dark:text-dark-on-surface backdrop:bg-black/40 overflow-hidden'
          : 'fixed inset-0 m-0 h-dvh w-full max-w-none bg-transparent p-0 text-light-on-surface dark:text-dark-on-surface backdrop:bg-transparent overflow-hidden'}>
        {open && (isCalendarSheet ? (
          <div className="flex h-full min-h-0 flex-col p-3">
            <MiniCalendar expanded selectedDate={selectedDate} showHolidays={showHolidays}
              onHeaderClick={back.close}
              onToday={() => { onToday(); back.close(); }}
              onSelectDate={date => { onJumpDate(date); back.close(); }} />
          </div>
        ) : (
          <div className="mx-3 mt-[max(0.75rem,env(safe-area-inset-top))] rounded-[1.75rem] border border-light-outline-variant/70 bg-light-surface-container-low/95 p-2 shadow-[0_16px_40px_rgba(0,0,0,0.16)] backdrop-blur-xl dark:border-white/10 dark:bg-[#2c2c2e]/95 dark:shadow-[0_16px_40px_rgba(0,0,0,0.5)]">
            <MonthYearWheelForm selectedDate={selectedDate} onChange={onJumpDate} />
          </div>
        ))}
      </dialog>
    </>
  );
}

interface YearItem {
  value: number;
  label: string;
}

const WHEEL_ITEM_REM = 3;
const WHEEL_VISIBLE_ITEMS = 5;
const WHEEL_HEIGHT = `${WHEEL_ITEM_REM * WHEEL_VISIBLE_ITEMS}rem`;
const WHEEL_PADDING = `${WHEEL_ITEM_REM * Math.floor(WHEEL_VISIBLE_ITEMS / 2)}rem`;
// 글자 크기 설정에 따라 한 칸의 높이가 달라진다.
const wheelItemHeight = () => WHEEL_ITEM_REM * (parseFloat(window.getComputedStyle(document.documentElement).fontSize) || 16);
const WHEEL_MASK = 'linear-gradient(to bottom, transparent 0%, rgba(0,0,0,0.4) 14%, black 32%, black 68%, rgba(0,0,0,0.4) 86%, transparent 100%)';

function optionTone(distance: number) {
  return distance === 0 ? 'opacity-100' : distance === 1 ? 'opacity-50' : distance === 2 ? 'opacity-30' : 'opacity-15';
}

function useWheelScroll() {
  const listRef = useRef<HTMLDivElement>(null);
  const scrollTimerRef = useRef<number | undefined>(undefined);
  const animationTimerRef = useRef<number | undefined>(undefined);
  const animatingRef = useRef(false);
  const scrollToIndex = useCallback((index: number, smooth: boolean) => {
    const el = listRef.current;
    if (!el) return;
    const top = index * wheelItemHeight();
    const reduceMotion = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? false;
    if (!smooth || reduceMotion) {
      el.scrollTop = top;
      return;
    }
    animatingRef.current = true;
    window.clearTimeout(animationTimerRef.current);
    animationTimerRef.current = window.setTimeout(() => { animatingRef.current = false; }, 400);
    try {
      if (typeof el.scrollTo === 'function') el.scrollTo({ top, behavior: 'smooth' });
      else el.scrollTop = top;
    } catch {
      el.scrollTop = top;
    }
  }, []);
  useEffect(() => () => {
    window.clearTimeout(scrollTimerRef.current);
    window.clearTimeout(animationTimerRef.current);
  }, []);
  return { listRef, scrollTimerRef, animatingRef, scrollToIndex };
}

const WheelColumn = memo(function WheelColumn({ label, items, value, onChange }: {
  label: string;
  items: YearItem[];
  value: number;
  onChange: (value: number) => void;
}) {
  const { listRef, scrollTimerRef, animatingRef, scrollToIndex } = useWheelScroll();
  const lastValue = useRef<number | null>(null);
  const fromScroll = useRef(false);
  const selectedIndex = Math.max(0, items.findIndex(item => item.value === value));

  useLayoutEffect(() => {
    const el = listRef.current;
    if (!el || lastValue.current === value) return;
    const first = lastValue.current === null;
    lastValue.current = value;
    if (first || fromScroll.current) {
      fromScroll.current = false;
      el.scrollTop = selectedIndex * wheelItemHeight();
    } else {
      scrollToIndex(selectedIndex, true);
    }
  }, [selectedIndex, value, scrollToIndex, listRef]);

  return (
    <div className="relative min-w-0">
      <div aria-hidden="true"
        className="pointer-events-none absolute inset-x-2 top-1/2 h-12 -translate-y-1/2 rounded-full bg-light-surface-container-highest/80 dark:bg-white/10" />
      <div ref={listRef} role="listbox" aria-label={label}
        className="relative snap-y snap-mandatory overflow-y-auto overscroll-contain [scrollbar-width:none] [-webkit-overflow-scrolling:touch] [&::-webkit-scrollbar]:hidden"
        style={{ height: WHEEL_HEIGHT, paddingTop: WHEEL_PADDING, paddingBottom: WHEEL_PADDING, maskImage: WHEEL_MASK, WebkitMaskImage: WHEEL_MASK }}
        onScroll={() => {
          if (animatingRef.current) return;
          window.clearTimeout(scrollTimerRef.current);
          scrollTimerRef.current = window.setTimeout(() => {
            const el = listRef.current;
            if (!el) return;
            const index = Math.max(0, Math.min(items.length - 1, Math.round(el.scrollTop / wheelItemHeight())));
            const next = items[index]?.value;
            if (next !== undefined && next !== value) {
              fromScroll.current = true;
              onChange(next);
            }
          }, 90);
        }}>
        {items.map((item, index) => {
          const selected = item.value === value;
          return (
            <button key={item.value} type="button" role="option" aria-selected={selected}
              onClick={() => {
                animatingRef.current = false;
                if (selected) scrollToIndex(index, true);
                else {
                  scrollToIndex(index, true);
                  onChange(item.value);
                }
              }}
              className={`flex h-12 w-full snap-center items-center justify-center px-3 text-[1.375rem] leading-none tabular-nums transition-opacity duration-200 ${optionTone(Math.abs(index - selectedIndex))} ${
                selected
                  ? 'font-medium text-light-on-surface dark:text-white'
                  : 'font-normal text-light-on-surface dark:text-white'
              }`}>
              {item.label}
            </button>
          );
        })}
      </div>
    </div>
  );
});

const MONTH_WINDOW = 49;
const MONTH_HALF = 24;
const MONTH_SAFE = 8;
const minMonthAbsolute = minYear * 12;
const maxMonthAbsolute = maxYear * 12 + 11;
const clampMonthBase = (absolute: number) =>
  Math.min(Math.max(absolute - MONTH_HALF, minMonthAbsolute), maxMonthAbsolute - (MONTH_WINDOW - 1));

const MonthWheelColumn = memo(function MonthWheelColumn({ label, year, month, language, onSelect }: {
  label: string;
  year: number;
  month: number;
  language: ReturnType<typeof currentLanguage>;
  onSelect: (year: number, month: number) => void;
}) {
  const absolute = year * 12 + (month - 1);
  const [monthWindow, setMonthWindow] = useState(() => ({
    base: clampMonthBase(absolute), absolute,
  }));
  const baseAbs = monthWindow.base;
  const { listRef, scrollTimerRef, animatingRef, scrollToIndex } = useWheelScroll();
  const previous = useRef<{ absolute: number; base: number } | null>(null);
  const fromScroll = useRef(false);
  const tapped = useRef(false);
  const labels = useMemo(() => Array.from({ length: 12 }, (_, index) =>
    new Intl.DateTimeFormat(language, { month: 'long', timeZone: 'UTC' })
      .format(new Date(Date.UTC(2026, index, 1)))), [language]);
  const selectedIndex = Math.max(0, Math.min(MONTH_WINDOW - 1, absolute - baseAbs));

  // 레이아웃 효과에서 상태를 다시 변경하지 않도록 렌더링 중에 표시 범위를 맞춘다.
  if (monthWindow.absolute !== absolute) {
    let nextBase = monthWindow.base;
    if (Math.floor(monthWindow.absolute / 12) !== Math.floor(absolute / 12)) {
      nextBase = clampMonthBase(absolute);
    } else {
      const index = absolute - monthWindow.base;
      if (index < 0 || index >= MONTH_WINDOW) nextBase = clampMonthBase(absolute);
    }
    setMonthWindow({ base: nextBase, absolute });
  }

  useLayoutEffect(() => {
    const el = listRef.current;
    if (!el) return;
    const prev = previous.current;
    if (!prev) {
      previous.current = { absolute, base: baseAbs };
      el.scrollTop = Math.max(0, absolute - baseAbs) * wheelItemHeight();
      return;
    }
    if (prev.absolute === absolute && prev.base === baseAbs) return;
    previous.current = { absolute, base: baseAbs };
    if (prev.base !== baseAbs) {
      el.scrollTop = Math.max(0, absolute - baseAbs) * wheelItemHeight();
      fromScroll.current = false;
      tapped.current = false;
      animatingRef.current = false;
      return;
    }
    if (prev.absolute % 12 !== absolute % 12) {
      const index = absolute - baseAbs;
      const scrolled = fromScroll.current;
      const clicked = tapped.current;
      fromScroll.current = false;
      tapped.current = false;
      if (index < 0 || index >= MONTH_WINDOW ||
        ((scrolled || clicked) && (index < MONTH_SAFE || index > MONTH_WINDOW - 1 - MONTH_SAFE))) {
        return;
      }
      if (scrolled) el.scrollTop = index * wheelItemHeight();
      return;
    }
    el.scrollTop = Math.max(0, absolute - baseAbs) * wheelItemHeight();
  // oxlint-disable-next-line react-hooks/exhaustive-deps
  }, [absolute, baseAbs]);

  const selectAbsolute = (targetAbsolute: number) => {
    const nextYear = Math.floor(targetAbsolute / 12);
    const nextMonth = (targetAbsolute % 12) + 1;
    onSelect(nextYear, nextMonth);
  };

  return (
    <div className="relative min-w-0">
      <div aria-hidden="true"
        className="pointer-events-none absolute inset-x-2 top-1/2 h-12 -translate-y-1/2 rounded-full bg-light-surface-container-highest/80 dark:bg-white/10" />
      <div ref={listRef} role="listbox" aria-label={label}
        className="relative snap-y snap-mandatory overflow-y-auto overscroll-contain [scrollbar-width:none] [-webkit-overflow-scrolling:touch] [&::-webkit-scrollbar]:hidden"
        style={{ height: WHEEL_HEIGHT, paddingTop: WHEEL_PADDING, paddingBottom: WHEEL_PADDING, maskImage: WHEEL_MASK, WebkitMaskImage: WHEEL_MASK }}
        onScroll={() => {
          if (animatingRef.current) return;
          window.clearTimeout(scrollTimerRef.current);
          scrollTimerRef.current = window.setTimeout(() => {
            const el = listRef.current;
            if (!el) return;
            const index = Math.max(0, Math.min(MONTH_WINDOW - 1, Math.round(el.scrollTop / wheelItemHeight())));
            const targetAbsolute = baseAbs + index;
            if (targetAbsolute !== absolute) {
              if (index < MONTH_SAFE || index > MONTH_WINDOW - 1 - MONTH_SAFE) {
                setMonthWindow(prev => ({ ...prev, base: clampMonthBase(targetAbsolute) }));
              }
              fromScroll.current = true;
              selectAbsolute(targetAbsolute);
            }
          }, 90);
        }}>
        {Array.from({ length: MONTH_WINDOW }, (_, index) => {
          const itemAbsolute = baseAbs + index;
          const selected = itemAbsolute === absolute;
          const labelText = labels[((itemAbsolute % 12) + 12) % 12];
          return (
            <button key={index} type="button" role="option" aria-selected={selected}
              onClick={() => {
                animatingRef.current = false;
                if (selected) scrollToIndex(index, true);
                else {
                  tapped.current = true;
                  if (index < MONTH_SAFE || index > MONTH_WINDOW - 1 - MONTH_SAFE) {
                    setMonthWindow(prev => ({ ...prev, base: clampMonthBase(itemAbsolute) }));
                  }
                  scrollToIndex(index, true);
                  selectAbsolute(itemAbsolute);
                }
              }}
              className={`flex h-12 w-full snap-center items-center justify-center px-3 text-[1.375rem] leading-none transition-opacity duration-200 ${optionTone(Math.abs(index - selectedIndex))} ${
                selected
                  ? 'font-medium text-light-on-surface dark:text-white'
                  : 'font-normal text-light-on-surface dark:text-white'
              }`}>
              {labelText}
            </button>
          );
        })}
      </div>
    </div>
  );
});

function MonthYearWheelForm({ selectedDate, onChange }: {
  selectedDate: string;
  onChange: (iso: string) => void;
}) {
  const [initial] = useState(() => selectedDate.split('-').map(Number));
  const [year, setYear] = useState(initial[0]);
  const [month, setMonth] = useState(initial[1]);
  const preferredDay = initial[2];
  const language = currentLanguage();
  const yearFirst = language === 'ko' || language === 'ja';

  const years: YearItem[] = useMemo(() => Array.from({ length: maxYear - minYear + 1 }, (_, index) => {
    const value = minYear + index;
    return { value, label: String(value) };
  }), []);

  const emit = (nextYear: number, nextMonth: number) => {
    const lastDay = new Date(Date.UTC(nextYear, nextMonth, 0)).getUTCDate();
    const day = Math.min(preferredDay, lastDay);
    onChange(`${nextYear}-${twoDigits(nextMonth)}-${twoDigits(day)}`);
  };
  const changeYear = (nextYear: number) => {
    setYear(nextYear);
    emit(nextYear, month);
  };
  const changeMonth = (nextYear: number, nextMonth: number) => {
    setYear(nextYear);
    setMonth(nextMonth);
    emit(nextYear, nextMonth);
  };
  const yearColumn = <WheelColumn key="year" label={tr('연도')} items={years} value={year} onChange={changeYear} />;
  const monthColumn = <MonthWheelColumn key="month" label={tr('월')} year={year} month={month}
    language={language} onSelect={changeMonth} />;

  return (
    <div className="grid grid-cols-2 gap-2" role="group" aria-label={tr('날짜 이동')}>
      {yearFirst ? [yearColumn, monthColumn] : [monthColumn, yearColumn]}
    </div>
  );
}
