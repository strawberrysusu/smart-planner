import React, { useEffect, useMemo, useRef, useState } from 'react';
import { eventSourceMeta } from '../data/eventSource';
import { type AppSection, type CalendarEvent, type TaskItem, type TaskList } from '../types/calendar';
import { formatMonthDay, formatSignedSpoons, formatTime12h, getCalendarLabel, getEventColorClasses } from '../utils/calendarUtils';

interface SearchModalProps {
  isOpen: boolean;
  activeSection: AppSection;
  events: CalendarEvent[];
  tasks: TaskItem[];
  taskLists: TaskList[];
  onClose: () => void;
  onSelectResult: (event: CalendarEvent) => void;
  onSelectTask: (task: TaskItem) => void;
  onCreateFromQuery: (query: string) => void;
  onCreateTaskFromQuery: (query: string) => void;
}

type SearchScope = 'all' | 'events' | 'tasks';

export const SearchModal: React.FC<SearchModalProps> = ({
  isOpen,
  activeSection,
  events,
  tasks,
  taskLists,
  onClose,
  onSelectResult,
  onSelectTask,
  onCreateFromQuery,
  onCreateTaskFromQuery,
}) => {
  const [query, setQuery] = useState('');
  const [scope, setScope] = useState<SearchScope>('all');
  const inputRef = useRef<HTMLInputElement | null>(null);

  useEffect(() => {
    if (!isOpen) return;
    const timer = window.setTimeout(() => {
      inputRef.current?.focus();
    }, 30);
    return () => window.clearTimeout(timer);
  }, [isOpen]);

  useEffect(() => {
    if (!isOpen) {
      setQuery('');
      setScope('all');
    }
  }, [isOpen]);

  const listMap = useMemo(() => {
    const map = new Map<string, TaskList>();
    taskLists.forEach((l) => map.set(l.id, l));
    return map;
  }, [taskLists]);

  const filteredEvents = useMemo(() => {
    if (scope === 'tasks') return [];
    const q = query.trim().toLowerCase();
    return [...events]
      .filter((ev) => {
        if (!q) return true;
        const dateLabel = formatMonthDay(ev.date).toLowerCase();
        const calLabel = getCalendarLabel(ev).toLowerCase();
        const colorName = getEventColorClasses(ev).labelName.toLowerCase();
        return (
          ev.title.toLowerCase().includes(q) ||
          ev.notes.toLowerCase().includes(q) ||
          ev.date.includes(q) ||
          dateLabel.includes(q) ||
          calLabel.includes(q) ||
          colorName.includes(q)
        );
      })
      .sort((a, b) => {
        if (a.date !== b.date) return a.date.localeCompare(b.date);
        if (Boolean(a.isAllDay) !== Boolean(b.isAllDay)) return a.isAllDay ? -1 : 1;
        return a.startTime.localeCompare(b.startTime);
      });
  }, [events, query, scope]);

  const filteredTasks = useMemo(() => {
    if (scope === 'events') return [];
    const q = query.trim().toLowerCase();
    return [...tasks]
      .filter((task) => {
        if (!q) return true;
        const listTitle = listMap.get(task.listId)?.title.toLowerCase() ?? '';
        const dueLabel = task.dueDate ? formatMonthDay(task.dueDate).toLowerCase() : '';
        const layerLabel =
          task.layer === 'focus' ? '개인 집중' : task.layer === 'collab' ? '팀 협업' : '회복 웰니스';
        const subMatch = task.subtasks.some((st) => st.title.toLowerCase().includes(q));
        return (
          task.title.toLowerCase().includes(q) ||
          task.notes.toLowerCase().includes(q) ||
          listTitle.includes(q) ||
          (task.dueDate?.includes(q) ?? false) ||
          dueLabel.includes(q) ||
          layerLabel.includes(q) ||
          subMatch
        );
      })
      .sort((a, b) => Number(a.completed) - Number(b.completed) || a.createdAt - b.createdAt);
  }, [tasks, listMap, query, scope]);

  const totalResults = filteredEvents.length + filteredTasks.length;

  if (!isOpen) return null;

  const createAsTask = scope === 'tasks' || (scope === 'all' && activeSection === 'tasks');

  return (
    <div
      onClick={onClose}
      className="fixed inset-0 z-50 bg-light-on-surface/40 dark:bg-black/60 flex items-start justify-center p-4 pt-12 md:pt-20 animate-backdrop-enter"
    >
      <div
        onClick={(e) => e.stopPropagation()}
        role="dialog"
        aria-modal="true"
        aria-label="캘린더, 일정 및 할 일 검색"
        className="w-full max-w-xl rounded-lg bg-light-surface dark:bg-dark-surface border border-light-outline-variant dark:border-dark-outline-variant shadow-xl overflow-hidden flex flex-col max-h-[78vh] animate-modal-enter"
      >
        {/* Search Input Header */}
        <div className="px-4 py-3 border-b border-light-outline-variant/60 dark:border-dark-outline-variant/60 flex items-center gap-3 bg-light-surface-container-lowest dark:bg-dark-surface-container-low">
          <span
            className="material-symbols-outlined text-[20px] text-light-primary dark:text-dark-primary shrink-0"
            aria-hidden="true"
          >
            search
          </span>
          <input
            ref={inputRef}
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="목록, 할 일, 일정 또는 날짜로 검색 (예: 12월 9일)..."
            className="flex-1 bg-transparent text-light-on-surface dark:text-dark-on-surface placeholder:text-light-on-surface-variant/70 dark:placeholder:text-dark-on-surface-variant/70 font-body text-body-md focus:outline-none"
          />
          {query && (
            <button
              type="button"
              onClick={() => setQuery('')}
              aria-label="검색어 지우기"
              className="w-7 h-7 rounded-full flex items-center justify-center text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
            >
              <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
                close
              </span>
            </button>
          )}
          <button
            type="button"
            onClick={onClose}
            aria-label="검색 닫기"
            className="px-2.5 py-1 rounded border border-light-outline-variant dark:border-dark-outline-variant font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-high whitespace-nowrap shrink-0"
          >
            ESC
          </button>
        </div>

        {/* Scope Segmented Tabs */}
        <div className="px-4 py-2.5 border-b border-light-outline-variant/40 dark:border-dark-outline-variant/40 flex items-center justify-between gap-2 overflow-x-auto bg-light-surface dark:bg-dark-surface">
          <div className="flex items-center gap-1 p-0.5 rounded-lg bg-light-surface-container dark:bg-dark-surface-container shrink-0">
            {(
              [
                { id: 'all', label: '전체' },
                { id: 'tasks', label: '할 일' },
                { id: 'events', label: '일정' },
              ] as { id: SearchScope; label: string }[]
            ).map((tab) => {
              const active = scope === tab.id;
              return (
                <button
                  key={tab.id}
                  type="button"
                  onClick={() => setScope(tab.id)}
                  className={`px-3 py-1 rounded-md font-label text-label-md whitespace-nowrap transition-colors ${
                    active
                      ? 'bg-light-surface-container-lowest dark:bg-dark-surface-container-high text-light-on-surface dark:text-dark-on-surface shadow-sm'
                      : 'text-light-on-surface-variant dark:text-dark-on-surface-variant hover:text-light-on-surface dark:hover:text-dark-on-surface'
                  }`}
                >
                  {tab.label}
                </button>
              );
            })}
          </div>
          <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums whitespace-nowrap shrink-0">
            {totalResults}건
          </span>
        </div>

        {/* Results List */}
        <div className="flex-1 overflow-y-auto divide-y divide-light-outline-variant/30 dark:divide-dark-outline-variant/30">
          {totalResults === 0 ? (
            <div className="py-12 px-6 flex flex-col items-center justify-center text-center gap-3">
              <span
                className="material-symbols-outlined text-[32px] text-light-on-surface-variant/60 dark:text-dark-on-surface-variant/60"
                aria-hidden="true"
              >
                event_busy
              </span>
              <div className="flex flex-col gap-1">
                <p className="font-title text-title-md text-light-on-surface dark:text-dark-on-surface">
                  일치하는 항목이 없습니다
                </p>
                <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                  다른 검색어를 입력하거나 아래에서 새 항목을 바로 추가해 보세요.
                </p>
              </div>
              {query.trim() && (
                <button
                  type="button"
                  onClick={() =>
                    createAsTask
                      ? onCreateTaskFromQuery(query.trim())
                      : onCreateFromQuery(query.trim())
                  }
                  className="mt-1 inline-flex items-center gap-1.5 px-4 py-2 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-md hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover transition-colors whitespace-nowrap"
                >
                  <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
                    add
                  </span>
                  <span>
                    {createAsTask ? `새 할 일 "${query.trim()}"` : `새 일정 "${query.trim()}"`}
                  </span>
                </button>
              )}
            </div>
          ) : (
            <>
              {/* Tasks Results */}
              {filteredTasks.map((task) => {
                const listTitle = listMap.get(task.listId)?.title ?? '할 일';
                const subDone = task.subtasks.filter((s) => s.completed).length;
                const subTotal = task.subtasks.length;
                return (
                  <button
                    key={`task-${task.id}`}
                    type="button"
                    onClick={() => {
                      onSelectTask(task);
                      onClose();
                    }}
                    className="w-full px-4 py-3 text-left hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-low transition-colors flex items-start gap-3"
                  >
                    <div
                      className={`w-9 h-9 rounded-md flex items-center justify-center shrink-0 mt-0.5 ${
                        task.completed
                          ? 'bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-tertiary dark:text-dark-tertiary'
                          : 'bg-light-primary-soft dark:bg-dark-primary-soft text-light-primary dark:text-dark-primary'
                      }`}
                    >
                      <span
                        className={`material-symbols-outlined text-[18px] ${
                          task.completed ? 'material-symbols-filled' : ''
                        }`}
                        aria-hidden="true"
                      >
                        {task.completed ? 'check_circle' : 'task_alt'}
                      </span>
                    </div>
                    <div className="flex-1 min-w-0 flex flex-col gap-0.5">
                      <div className="flex items-center justify-between gap-2">
                        <span
                          className={`font-title text-title-md truncate ${
                            task.completed
                              ? 'line-through text-light-on-surface-variant dark:text-dark-on-surface-variant'
                              : 'text-light-on-surface dark:text-dark-on-surface'
                          }`}
                        >
                          {task.title}
                        </span>
                        <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums whitespace-nowrap shrink-0">
                          {formatSignedSpoons(task.spoons)} 스푼
                        </span>
                      </div>
                      <div className="flex items-center flex-wrap gap-1.5 font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                        <span className="font-body text-light-primary dark:text-dark-primary">할 일</span>
                        <span aria-hidden="true">·</span>
                        <span className="font-body">{listTitle}</span>
                        {task.dueDate && (
                          <>
                            <span aria-hidden="true">·</span>
                            <span>{formatMonthDay(task.dueDate)}</span>
                          </>
                        )}
                        {subTotal > 0 && (
                          <>
                            <span aria-hidden="true">·</span>
                            <span>단계 {subDone}/{subTotal}</span>
                          </>
                        )}
                      </div>
                      {task.notes && (
                        <p className="font-body text-body-sm text-light-on-surface-variant/85 dark:text-dark-on-surface-variant/85 truncate mt-0.5">
                          {task.notes}
                        </p>
                      )}
                    </div>
                  </button>
                );
              })}

              {/* Calendar Event Results */}
              {filteredEvents.map((ev) => {
                const colorClasses = getEventColorClasses(ev);
                const sourceMeta = eventSourceMeta(ev);
                const calLabel = getCalendarLabel(ev);

                return (
                  <button
                    key={`ev-${ev.id}`}
                    type="button"
                    onClick={() => {
                      onSelectResult(ev);
                      onClose();
                    }}
                    className="w-full px-4 py-3 text-left hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-low transition-colors flex items-start gap-3"
                  >
                    <div className={`w-9 h-9 rounded-md flex items-center justify-center shrink-0 mt-0.5 ${colorClasses.badge}`}>
                      <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                        {ev.icon}
                      </span>
                    </div>
                    <div className="flex-1 min-w-0 flex flex-col gap-0.5">
                      <div className="flex items-center justify-between gap-2">
                        <span className="flex items-center gap-1 min-w-0">
                          <span className="material-symbols-outlined text-[14px] shrink-0 text-light-on-surface-variant dark:text-dark-on-surface-variant" aria-hidden="true">
                            {sourceMeta.icon}
                          </span>
                          <span className="font-title text-title-md text-light-on-surface dark:text-dark-on-surface truncate">
                            {ev.title}
                          </span>
                        </span>
                        <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums whitespace-nowrap shrink-0">
                          {ev.isAllDay ? '종일' : `${formatSignedSpoons(ev.spoons)} 스푼`}
                        </span>
                      </div>
                      <div className="flex items-center gap-1.5 font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                        <span className="font-body">일정</span>
                        <span aria-hidden="true">·</span>
                        <span>{formatMonthDay(ev.date)}</span>
                        <span aria-hidden="true">·</span>
                        <span>{ev.isAllDay ? '종일' : `${formatTime12h(ev.startTime)} – ${formatTime12h(ev.endTime)}`}</span>
                        <span aria-hidden="true">·</span>
                        <span className="font-body">
                          {sourceMeta.label} · {calLabel}
                        </span>
                      </div>
                      {ev.notes && (
                        <p className="font-body text-body-sm text-light-on-surface-variant/85 dark:text-dark-on-surface-variant/85 truncate mt-0.5">
                          {ev.notes}
                        </p>
                      )}
                    </div>
                  </button>
                );
              })}
            </>
          )}
        </div>
      </div>
    </div>
  );
};
