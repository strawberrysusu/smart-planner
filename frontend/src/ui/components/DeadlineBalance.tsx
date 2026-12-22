import React from 'react';
import { tr } from '../../i18n';
import type { CalendarEvent, TaskItem } from '../types/calendar';
import { addDays, calculateDaySpoons, formatMonthDay } from '../utils/calendarUtils';
import { activeTasks } from '../utils/taskArchive';

export interface BalanceProps {
  tasks: TaskItem[];
  events: CalendarEvent[];
  calendarMonth?: string;
  dailyCapacity: number;
  todayIso: string;
}

interface Props extends BalanceProps {
  dueDate: string;
  editingId?: string;
  spoons: number;
  onPick: (date: string) => void;
}

export const DeadlineBalance = React.memo(function DeadlineBalance({
  tasks, events, calendarMonth, dailyCapacity, todayIso, dueDate, editingId, spoons, onPick,
}: Props) {
  const others = activeTasks(tasks).filter(task => task.id !== editingId);
  const month = dueDate.slice(0, 7);
  const withCalendar = calendarMonth === month;
  const project = (date: string) => calculateDaySpoons(withCalendar ? events : [], date, dailyCapacity,
    [...others, { dueDate: date, completed: false, spoons }]).netLoad;

  const load = project(dueDate);
  const limit = dailyCapacity * 0.8;
  const busy = load >= limit;
  let suggestion;
  if (busy && spoons > 0) {
    const start = dueDate < todayIso ? addDays(todayIso, -1) : dueDate;
    for (let offset = 1; offset <= 7; offset++) {
      const date = addDays(start, offset);
      // 일정이 로드된 달과 할 일만 보이는 달은 같은 기준으로 비교할 수 없다.
      if (date > '2999-12-31' || (calendarMonth === date.slice(0, 7)) !== withCalendar) break;
      const next = project(date);
      if (next < limit) {
        suggestion = { date, load: next };
        break;
      }
    }
  }

  return (
    <div aria-live="polite" className="rounded-xl bg-light-surface dark:bg-dark-surface px-3 py-2 text-sm space-y-2">
      <div className="flex items-center justify-between gap-2">
        <span>{withCalendar ? tr('일정과 할 일') : tr('할 일만 반영')}</span>
        <strong className="tabular-nums">{tr('{0} / {1} 이슬', load, dailyCapacity)}</strong>
      </div>
      <div className="h-1.5 rounded-full bg-current/10 overflow-hidden">
        <div className={`h-full rounded-full ${busy ? 'bg-amber-500' : 'bg-light-primary dark:bg-dark-primary'}`}
          style={{ width: `${Math.min(100, load / dailyCapacity * 100)}%` }} />
      </div>
      {busy && <p>{tr('휴식할 여유를 남겨 보세요.')}</p>}
      {suggestion && (
        <button type="button" onClick={() => onPick(suggestion.date)}
          className="rounded-full px-3 py-1.5 bg-light-primary-soft dark:bg-dark-primary-soft text-light-on-primary-soft dark:text-dark-on-primary-soft">
          {tr('{0}로 변경 · {1} 이슬', formatMonthDay(suggestion.date), suggestion.load)}
        </button>
      )}
    </div>
  );
});
