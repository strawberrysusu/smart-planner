import React, { useEffect, useLayoutEffect, useRef, useState } from 'react';
import { tr } from '../../i18n';
import type { TaskSort } from '../utils/taskSort';

export function TaskSortMenu({ title, order, onChange }: {
  title: string;
  order: TaskSort;
  onChange: (order: TaskSort) => void;
}): React.JSX.Element | null {
  const [open, setOpen] = useState(false);
  const group = React.useId();
  const trigger = useRef<HTMLButtonElement>(null);
  const menu = useRef<HTMLFieldSetElement>(null);
  const choices: Record<TaskSort, string> = {
    manual: tr('내 순서'), date: tr('생성일'), deadline: tr('마감일'), starred: tr('최근 중요 표시순'), title: tr('제목순'),
  };
  useLayoutEffect(() => {
    if (!open) return;
    const box = menu.current!;
    const position = () => {
      const rect = trigger.current!.getBoundingClientRect();
      box.style.left = Math.max(8, rect.right - box.offsetWidth) + 'px';
      box.style.top = Math.max(8, Math.min(rect.bottom + 4, window.innerHeight - box.offsetHeight - 8)) + 'px';
    };
    position();
    box.querySelector<HTMLInputElement>('input:checked')?.focus({ preventScroll: true });
    window.addEventListener('resize', position);
    window.addEventListener('scroll', position, true);
    return () => {
      window.removeEventListener('resize', position);
      window.removeEventListener('scroll', position, true);
    };
  }, [open]);
  useEffect(() => {
    if (!open) return;
    function outside(e: Event) {
      if (!menu.current?.contains(e.target as Node) && !trigger.current?.contains(e.target as Node)) setOpen(false);
    }
    document.addEventListener('pointerdown', outside);
    document.addEventListener('focusin', outside);
    return () => {
      document.removeEventListener('pointerdown', outside);
      document.removeEventListener('focusin', outside);
    };
  }, [open]);
  function close() {
    setOpen(false);
    trigger.current?.focus();
  }
  return <>
    <button ref={trigger} type="button" aria-expanded={open} aria-label={title + ' · ' + tr('정렬 기준')}
      className="size-8 rounded-full text-xl hover:bg-black/10 dark:hover:bg-white/10" onClick={() => setOpen(!open)}>
      <span aria-hidden="true">⋮</span>
    </button>
    {open && <fieldset ref={menu} aria-label={tr('정렬 기준')} onKeyDown={e => {
      if (e.key === 'Escape') { e.stopPropagation(); close(); }
    }} className="fixed z-40 w-52 max-h-[calc(100dvh-16px)] overflow-auto rounded-xl shadow-xl border border-black/10 bg-light-surface-container-lowest dark:bg-dark-surface-container-high py-2">
      <div className="px-4 py-1 text-sm font-medium opacity-75">{tr('정렬 기준')}</div>
      {(Object.keys(choices) as TaskSort[]).map(key =>
        <label key={key} className="flex items-center gap-3 px-4 py-2 text-sm cursor-pointer hover:bg-black/5 dark:hover:bg-white/10 focus-within:bg-light-primary-soft dark:focus-within:bg-dark-primary-soft">
          <input type="radio" className="sr-only" name={group} checked={key === order}
            onChange={() => onChange(key)} onClick={close}
            onKeyDown={event => { if (event.key === 'Enter') close(); }} />
          <span aria-hidden="true" className="w-4">{key === order ? '✓' : ''}</span>{choices[key]}
        </label>)}
    </fieldset>}
  </>;
}
