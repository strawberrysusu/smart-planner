import React, { useLayoutEffect, useRef } from 'react';
import { tr } from '../../i18n';
import type { CalendarEvent } from '../types/calendar';
import { formatMonthDay, formatSliceTime } from '../utils/calendarUtils';
import { minuteClock } from '../utils/eventDay';
import type { WeekGroup } from '../utils/weekCards';
import { useEventQuickMenu, type OpenEventMenu } from './useEventQuickMenu';

interface Props {
  group: WeekGroup;
  chartStart: number;
  chartEnd: number;
  selectedEventId: string | null;
  onSelectEvent: (event: CalendarEvent, iso: string) => void;
  onOpenEventMenu?: OpenEventMenu;
}

export function WeekOverlapGroup({ group, chartStart, chartEnd, selectedEventId, onSelectEvent, onOpenEventMenu }: Props) {
  const { slices, end, limit } = group;
  const { date, startMinute } = slices[0];
  const count = tr('일정 {0}건', slices.length);
  const time = `${minuteClock(startMinute)} ~ ${minuteClock(end)}`;
  const label = `${formatMonthDay(date)} · ${time} · ${count}`;
  const height = Math.min(Math.min(limit, chartEnd) - startMinute, Math.max(24, end - startMinute - 2));
  const selected = slices.some(s => s.event.id === selectedEventId);
  const trigger = useRef<HTMLButtonElement>(null);
  const dialog = useRef<HTMLDialogElement>(null);
  const [open, setOpen] = React.useState(false);

  useLayoutEffect(() => {
    const modal = dialog.current;
    if (!modal) return;
    modal.showModal();
    return () => modal.close();
  }, [open]);

  function close() {
    dialog.current?.close();
    setOpen(false);
    trigger.current?.focus({ preventScroll: true });
  }

  const quickMenu = useEventQuickMenu(onOpenEventMenu && ((event, x, y) => {
    close();
    if (trigger.current) onOpenEventMenu(event, x, y, trigger.current);
  }));

  return <>
    <button ref={trigger} type="button" aria-haspopup="dialog" aria-expanded={open} aria-label={label}
      onClick={() => setOpen(true)} style={{ top: startMinute - chartStart, height }}
      className={`absolute inset-x-1 flex flex-col items-center justify-center rounded overflow-hidden bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft ${selected ? 'ring-2 ring-light-ink dark:ring-dark-ink' : ''}`}>
      <span className="week-group-count hidden text-[12px] font-medium" aria-hidden="true">×{slices.length}</span>
      <span className="week-group-detail text-[12px] font-medium">{count}</span>
      {height >= 42 && <span className="week-group-detail text-[12px] tabular-nums">{time}</span>}
    </button>
    {open && <dialog ref={dialog} aria-label={label} onCancel={close}
      onKeyDown={e => {
        e.stopPropagation();
        if (e.key === 'Escape' && !e.nativeEvent.isComposing) {
          e.preventDefault();
          close();
        }
      }}
      onClick={e => { if (e.target === e.currentTarget) close(); }}
      className="m-auto w-[min(26rem,92vw)] rounded-xl overflow-hidden shadow-xl backdrop:bg-black/40 bg-light-surface dark:bg-dark-surface text-light-on-surface dark:text-dark-on-surface">
      <div className="flex flex-col max-h-[80dvh] p-3 gap-2">
        <div className="flex items-center justify-between gap-2">
          <h2 className="text-sm font-semibold">{label}</h2>
          <button type="button" onClick={close} className="shrink-0 min-h-11 px-3 rounded text-sm">{tr('닫기')}</button>
        </div>
        <div className="overflow-y-auto overscroll-contain flex flex-col gap-1 p-1">
          {slices.map(slice => <button key={slice.event.id} type="button" {...quickMenu(slice.event)}
            onClick={() => { close(); onSelectEvent(slice.event, date); }}
            className="shrink-0 min-h-12 rounded-lg text-left px-3 py-2 bg-light-surface-container-low dark:bg-dark-surface-container-low">
            <span className="block text-sm font-semibold break-all">{slice.event.important && '★ '}{slice.event.title}</span>
            <span className="block text-xs tabular-nums">{formatSliceTime(slice)}</span>
          </button>)}
        </div>
      </div>
    </dialog>}
  </>;
}
