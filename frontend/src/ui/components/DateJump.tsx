import { type RefObject, useEffect, useId, useLayoutEffect, useRef, useState } from 'react';
import { formatFullDate, formatYearMonth } from '../utils/calendarUtils';
import './DateJump.css';
import { tr } from '../../i18n';

interface DateJumpProps {
  selectedDate: string;
  onJumpDate: (iso: string) => void;
  onOpen: () => void;
}

const minYear = 1900;
const maxYear = 2999;
const twoDigits = (n: number) => String(n).padStart(2, '0');

export function DateJump({ selectedDate, onJumpDate, onOpen }: DateJumpProps) {
  const [open, setOpen] = useState(false);
  const trigger = useRef<HTMLButtonElement>(null);
  const label = formatYearMonth(selectedDate);

  return (
    <div className="relative">
      <h1 className="font-headline text-headline-md tabular-nums whitespace-nowrap">
        <button ref={trigger} type="button" aria-haspopup="dialog" aria-expanded={open}
          aria-label={tr('{0}, 날짜 이동', label)} title={tr('날짜 이동')}
          className="inline-flex items-center gap-1 min-h-10 px-1 rounded-lg hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
          onClick={() => {
            if (open) setOpen(false);
            else { onOpen(); setOpen(true); }
          }}>
          {label}
          <span className="max-lg:hidden! material-symbols-outlined text-[18px]" aria-hidden="true">expand_more</span>
        </button>
      </h1>
      {open && <DateJumpDialog selectedDate={selectedDate} onJumpDate={onJumpDate} trigger={trigger} onClose={() => {
        setOpen(false);
        trigger.current?.focus({ preventScroll: true });
      }} />}
    </div>
  );
}

function DateJumpDialog({ selectedDate, onJumpDate, trigger, onClose }: Omit<DateJumpProps, 'onOpen'> & {
  trigger: RefObject<HTMLButtonElement | null>;
  onClose: () => void;
}) {
  const dialog = useRef<HTMLDialogElement>(null);
  const yearInput = useRef<HTMLInputElement>(null);
  const titleId = useId();
  const hintId = useId();
  const yearsId = useId();
  const [initialYear, initialMonth, initialDay] = selectedDate.split('-');
  const [year, setYear] = useState(initialYear);
  const [month, setMonth] = useState(Number(initialMonth));
  const [preferredDay, setPreferredDay] = useState(Number(initialDay));
  const validYear = /^\d{4}$/.test(year) && Number(year) >= minYear && Number(year) <= maxYear;
  const lastDay = validYear ? new Date(Date.UTC(Number(year), month, 0)).getUTCDate() : 31;
  const day = Math.min(preferredDay, lastDay);
  const iso = `${year}-${twoDigits(month)}-${twoDigits(day)}`;
  const nearbyYears = Array.from({ length: 11 }, (_, i) => Number(initialYear) + i - 5)
    .filter(value => value >= minYear && value <= maxYear);

  useLayoutEffect(() => {
    const el = dialog.current!;
    el.show();
    yearInput.current?.focus();
    yearInput.current?.select();
    return () => el.close();
  }, []);

  useEffect(() => {
    const handlePointer = (e: MouseEvent) => {
      const target = e.target as Node;
      if (!dialog.current?.contains(target) && !trigger.current?.contains(target)) dismiss();
    };
    document.addEventListener('mousedown', handlePointer);
    return () => document.removeEventListener('mousedown', handlePointer);
  // oxlint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  function dismiss() {
    dialog.current?.close();
    onClose();
  }

  return (
    <dialog ref={dialog} role="dialog" aria-labelledby={titleId}
      className="date-jump absolute left-0 top-full z-50 m-0 mt-2 rounded-[1.75rem] border border-light-outline-variant/70 bg-light-surface-container-low/95 p-0 text-light-on-surface shadow-[0_16px_40px_rgba(0,0,0,0.16)] backdrop-blur-xl dark:border-white/10 dark:bg-[#2c2c2e]/95 dark:text-dark-on-surface dark:shadow-[0_16px_40px_rgba(0,0,0,0.5)]"
      onKeyDown={e => {
        e.stopPropagation();
        if (e.key === 'Escape') { e.preventDefault(); dismiss(); }
      }}>
      <form className="p-4 sm:p-5" noValidate onSubmit={e => {
        e.preventDefault();
        if (!validYear) { yearInput.current?.focus(); return; }
        dismiss();
        onJumpDate(iso);
      }}>
        <h2 id={titleId} className="text-title-md font-semibold">{tr('날짜 이동')}</h2>
        <div className="mt-3 grid grid-cols-[1.35fr_1fr_1fr] gap-2 text-label-md">
          <label>{tr('연도')}
            <input ref={yearInput} type="text" inputMode="numeric" autoComplete="off" required
              aria-invalid={!validYear} aria-describedby={hintId} list={yearsId}
              value={year} onChange={e => setYear(e.target.value)} />
          </label>
          <datalist id={yearsId}>{nearbyYears.map(value => <option key={value} value={value} />)}</datalist>
          <label>{tr('월')}
            <select value={month} onChange={e => setMonth(Number(e.target.value))}>
              {Array.from({ length: 12 }, (_, i) => <option key={i} value={i + 1}>{i + 1}</option>)}
            </select>
          </label>
          <label>{tr('일')}
            <select value={day} disabled={!validYear} onChange={e => setPreferredDay(Number(e.target.value))}>
              {Array.from({ length: lastDay }, (_, i) => <option key={i} value={i + 1}>{i + 1}</option>)}
            </select>
          </label>
        </div>
        <p id={hintId} aria-live="polite" aria-atomic="true" className={`mt-2 text-body-sm ${validYear ? 'text-light-on-surface-variant dark:text-dark-on-surface-variant' : 'text-light-error dark:text-dark-error'}`}>
          {validYear ? formatFullDate(iso) : tr('{0}~{1} 사이의 연도를 입력해 주세요.', minYear, maxYear)}
        </p>
        <div className="mt-4 flex justify-end gap-2 text-label-md">
          <button type="button" onClick={dismiss} className="min-h-11 px-5 rounded-full hover:bg-light-surface-container dark:hover:bg-dark-surface-container-high">{tr('취소')}</button>
          <button type="submit" disabled={!validYear} className="min-h-11 px-6 rounded-full bg-light-ink text-light-on-ink dark:bg-dark-ink dark:text-dark-on-ink">{tr('이동')}</button>
        </div>
      </form>
    </dialog>
  );
}
