import React, { useEffect, useLayoutEffect, useRef, useState } from 'react';
import type { DayCustomization } from '../../dayLabelChoices';
import { tr } from '../../i18n';
import type { DayLabel } from '../../types';
import { labelTheme } from '../data/calendarConfig';
import type { CalendarCategoryConfig } from '../types/calendar';
import { OtherLabelEditor, type CreateLabel } from './OtherLabelEditor';

interface DayLabelPickerProps {
  categories: CalendarCategoryConfig[];
  recentLabelIds?: string[];
  day?: DayLabel;
  dayLabelId: string | null;
  onPickLabel: (categoryId: string, other?: DayCustomization) => void;
  onCreateLabel?: CreateLabel;
}

export function DayLabelPicker({ categories, recentLabelIds = [], day, dayLabelId, onPickLabel, onCreateLabel }: DayLabelPickerProps) {
  const id = React.useId();
  const trigger = useRef<HTMLButtonElement>(null);
  const dialog = useRef<HTMLDialogElement>(null);
  const other = useRef<HTMLButtonElement>(null);
  const [open, setOpen] = useState(false);
  const [draft, setDraft] = useState<DayCustomization | null>(null);
  const active = categories.find(c => c.id === dayLabelId || (dayLabelId === '-1' && OtherLabelEditor.matches(c)));
  const regular = categories.filter(c => c.id !== 'none' && !OtherLabelEditor.matches(c));
  const recent = recentLabelIds.flatMap(id => regular.filter(c => c.id === id));
  const shortcuts = [...new Set([...recent, ...regular])].slice(0, 3);
  const savedOther = active && OtherLabelEditor.matches(active);
  const original = OtherLabelEditor.draft(day);
  const dirty = draft !== null && (draft.customName !== original.customName || draft.customColor !== original.customColor);
  const editing = draft !== null;

  useEffect(() => {
    if (!dirty) return;
    const warn = (event: BeforeUnloadEvent) => event.preventDefault();
    window.addEventListener('beforeunload', warn);
    return () => window.removeEventListener('beforeunload', warn);
  }, [dirty]);

  useLayoutEffect(() => {
    if (!open) return;
    const el = dialog.current!;
    el.showModal();
    (el.querySelector<HTMLButtonElement>('[aria-pressed="true"]') ?? el.querySelector<HTMLButtonElement>('[aria-pressed]'))?.focus();
    return () => el.close();
  }, [open]);

  useLayoutEffect(() => {
    if (editing) dialog.current?.querySelector('input')?.focus();
  }, [editing]);

  function dismiss() {
    dialog.current?.close();
    setOpen(false);
    setDraft(null);
    trigger.current?.focus({ preventScroll: true });
  }

  function name(category: CalendarCategoryConfig) {
    return category === active && savedOther && day?.customName ? day.customName : category.label;
  }

  function label(category: CalendarCategoryConfig, chip = false) {
    const custom = category === active && savedOther;
    return <>
      <span aria-hidden="true" className={`${chip ? 'size-3' : 'size-2'} shrink-0 rounded-full ${custom && day?.customColor ? labelTheme(day.customColor).swatchClass : category.swatchClass}`} />
      <span className={chip ? 'truncate text-base font-semibold' : 'truncate'}>{custom && !chip && day?.customName && `${category.label} · `}{name(category)}</span>
    </>;
  }

  const chip = 'inline-flex min-h-[44px] min-w-[44px] items-center justify-center rounded-full border border-light-outline-variant bg-light-surface-container-lowest hover:bg-light-surface-container-high dark:border-dark-outline-variant dark:bg-dark-surface-container dark:hover:bg-dark-surface-container-high';
  return <>
    <div role="group" aria-label={tr('날짜 라벨')} className="flex min-w-0 shrink-0 items-center gap-1 font-label text-label-sm tracking-normal">
      {!active && shortcuts.map(category => (
        <button key={category.id} type="button" aria-label={category.label} title={category.label}
          className={`${chip} flex-auto gap-1 px-0.5`}
          onClick={() => { trigger.current?.focus({ preventScroll: true }); onPickLabel(category.id); }}>
          {label(category)}
        </button>
      ))}
      <button ref={trigger} type="button" aria-haspopup="dialog" aria-expanded={open} aria-controls={id}
        aria-label={`${tr('날짜 라벨')}: ${active ? name(active) : `${tr('더보기')}, ${tr('라벨 없음')}`}`}
        onClick={() => setOpen(true)}
        className={`${chip} ${active ? 'max-w-full gap-2 px-4' : 'gap-0.5 px-1 text-light-primary dark:text-dark-primary'}`}>
        {active ? <>
          {label(active, true)}
          <span aria-hidden="true" className="material-symbols-outlined shrink-0 text-[18px]">expand_more</span>
        </> : <><span aria-hidden="true" lang="ko" className="text-base [:lang(ja)_&]:[font-family:'Malgun_Gothic','Apple_SD_Gothic_Neo',sans-serif]">⋯</span><span className="truncate">{tr('더보기')}</span></>}
      </button>
    </div>
    <dialog ref={dialog} id={id} aria-modal="true" inert={!open} aria-labelledby={`${id}-title`} aria-describedby={`${id}-hint`}
      className="m-auto max-h-[85dvh] w-[min(24rem,94vw)] max-w-none overflow-y-auto overscroll-contain rounded-2xl bg-light-surface-container-lowest p-0 text-light-on-surface shadow-xl backdrop:bg-black/45 dark:bg-dark-surface-container-low dark:text-dark-on-surface dark:scheme-dark"
      onCancel={e => { e.preventDefault(); dismiss(); }}
      onClick={e => { e.stopPropagation(); if (e.target === e.currentTarget) dismiss(); }}
      onKeyDown={e => {
        e.stopPropagation();
        if (e.defaultPrevented || e.nativeEvent.isComposing) return;
        if (e.key === 'Escape') { e.preventDefault(); dismiss(); }
        if (e.key === 'Tab') {
          const controls = e.currentTarget.querySelectorAll<HTMLElement>('button:not(:disabled), input:not([type=radio]), input:checked');
          const first = controls[0];
          const last = controls[controls.length - 1];
          if (document.activeElement === (e.shiftKey ? first : last)) {
            e.preventDefault();
            (e.shiftKey ? last : first).focus();
          }
        }
      }}>
      <div className="flex flex-col gap-3 p-4">
        <div className="flex items-center justify-between">
          <h3 id={`${id}-title`} className="font-title text-title-md">{tr('날짜 라벨')}</h3>
          <button type="button" aria-label={tr('닫기')} onClick={dismiss}
            className="grid size-[44px] place-items-center rounded-full hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high">
            <span className="material-symbols-outlined" aria-hidden="true">close</span>
          </button>
        </div>
        <p id={`${id}-hint`} className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
          {tr('이 날짜의 기본 라벨이에요. 라벨을 따로 정한 일정은 바뀌지 않아요. 기타는 눌러서 편집하고, 다른 라벨은 다시 누르면 해제돼요.')}
        </p>
        <div className="flex flex-wrap gap-2">
          {categories.map(category => {
            const isOther = OtherLabelEditor.matches(category);
            const selected = category === active;
            return <button key={category.id} ref={isOther ? other : undefined} type="button" aria-pressed={selected}
              aria-expanded={isOther ? editing : undefined}
              onClick={() => {
                if (isOther) {
                  if (editing) dialog.current?.querySelector('input')?.focus();
                  else setDraft(original);
                } else { onPickLabel(category.id); dismiss(); }
              }}
              className={`inline-flex min-h-[44px] min-w-[44px] max-w-full items-center gap-2 rounded-full border px-3 font-label text-label-md ${selected
                ? 'border-light-ink bg-light-ink text-light-on-ink dark:border-dark-ink dark:bg-dark-ink dark:text-dark-on-ink'
                : 'border-light-outline-variant hover:bg-light-surface-container-high dark:border-dark-outline-variant dark:hover:bg-dark-surface-container-high'}`}>
              {label(category)}
            </button>;
          })}
        </div>
        {draft && <div className="[&_button]:min-h-[44px] [&_button]:min-w-[44px] [&_input[type=text]]:min-h-[44px] [&_fieldset>div]:grid-cols-[repeat(auto-fit,minmax(44px,1fr))]">
          <OtherLabelEditor value={draft} onChange={setDraft}
            onCancel={() => { setDraft(null); other.current?.focus(); }}
            onCreateLabel={onCreateLabel && (async value => {
              const result = await onCreateLabel(value);
              if (typeof result === 'number') setDraft(null);
              return result;
            })}
            onApply={value => { onPickLabel('-1', value); dismiss(); }}
            onRemove={savedOther && dayLabelId ? () => { onPickLabel(dayLabelId); dismiss(); } : undefined} />
        </div>}
      </div>
    </dialog>
  </>;
}
