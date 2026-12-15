import { useId, useLayoutEffect, useRef, useState } from 'react';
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
    <>
      <h1 className="font-headline text-title-md min-[830px]:text-headline-md lg:text-headline-lg tabular-nums whitespace-nowrap">
        <button ref={trigger} type="button" aria-haspopup="dialog" aria-expanded={open}
          aria-label={tr('{0}, 날짜 이동', label)} title={tr('날짜 이동')}
          className="inline-flex items-center gap-1 min-h-10 px-1 rounded-lg hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
          onClick={() => { onOpen(); setOpen(true); }}>
          {label}
          <span className="material-symbols-outlined text-[18px]" aria-hidden="true">expand_more</span>
        </button>
      </h1>
      {open && <DateJumpDialog selectedDate={selectedDate} onJumpDate={onJumpDate} onClose={() => {
        setOpen(false);
        trigger.current?.focus({ preventScroll: true });
      }} />}
    </>
  );
}

function DateJumpDialog({ selectedDate, onJumpDate, onClose }: Omit<DateJumpProps, 'onOpen'> & { onClose: () => void }) {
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
  // 다음 달의 0일은 이번 달의 마지막 날이에요. 31일에서 2월을 거쳐 3월로 바꾸면 다시 31일을 보여 줘요.
  const lastDay = validYear ? new Date(Date.UTC(Number(year), month, 0)).getUTCDate() : 31;
  const day = Math.min(preferredDay, lastDay);
  const iso = `${year}-${twoDigits(month)}-${twoDigits(day)}`;
  const nearbyYears = Array.from({ length: 11 }, (_, i) => Number(initialYear) + i - 5)
    .filter(value => value >= minYear && value <= maxYear);

  useLayoutEffect(() => {
    const el = dialog.current!;
    el.showModal(); // 브라우저가 배경 조작과 대화상자 밖으로 나가는 Tab 이동을 막아요.
    yearInput.current?.focus();
    yearInput.current?.select();
    return () => el.close();
  }, []);

  function dismiss() {
    dialog.current?.close();
    onClose();
  }

  return (
    <dialog ref={dialog} role="dialog" aria-modal="true" aria-labelledby={titleId}
      className="date-jump m-auto rounded-2xl shadow-xl bg-light-surface-container-lowest text-light-on-surface dark:bg-dark-surface-container-low dark:text-dark-on-surface dark:scheme-dark backdrop:bg-black/45"
      onCancel={e => { e.preventDefault(); dismiss(); }}
      onKeyDown={e => {
        e.stopPropagation();
        if (e.key === 'Escape') { e.preventDefault(); dismiss(); }
      }}
      onClick={e => { if (e.target === e.currentTarget) dismiss(); }}>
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
