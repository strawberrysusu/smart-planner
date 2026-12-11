import { matchesOccupiedDate } from '../utils/eventDay';
import { api } from '../../api';
import React, { useEffect, useMemo, useRef, useState } from 'react';
import { type AppSection, type CalendarEvent, type TaskItem, type TaskList } from '../types/calendar';
import { formatMonthDay, formatSignedSpoons, getCalendarLabel, getEventColorClasses, formatEventSchedule } from '../utils/calendarUtils';

type CalendarScope = 'personal' | 'team';
interface SearchHit {
  id: number | null;
  ownerId: number;
  title: string;
  date: string;
  matchDate: string;
  startTime: string;
}
type SearchPage = { items: SearchHit[]; hasNext: boolean };

interface SearchModalProps {
  isOpen: boolean;
  activeSection: AppSection;
  calendarScope: CalendarScope;
  calendarYear: string;
  events: CalendarEvent[];
  onSelectCurrent: (event: CalendarEvent, date: string) => void;
  teamMembers?: { id: number; nickname: string }[];
  tasks: TaskItem[];
  taskLists: TaskList[];
  onClose: () => void;
  onSelectResult: (event: SearchHit, calendar: CalendarScope) => void;
  onSelectTask: (task: TaskItem) => void;
  onCreateFromQuery: (query: string) => void;
  onCreateTaskFromQuery: (query: string) => void;
}

type SearchScope = 'all' | 'events' | 'tasks';

export function SearchModal(props: SearchModalProps) {
  // 닫으면 입력·페이지·응답을 함께 버린다. 팀이 바뀐 뒤 예전 팀 결과를 재사용하지 않는다.
  return props.isOpen ? <OpenSearch key={props.calendarScope + ':' + (props.teamMembers?.map(m => m.id).join(',') ?? '')} {...props} /> : null;
}

const OpenSearch: React.FC<SearchModalProps> = ({
  activeSection,
  calendarScope,
  calendarYear,
  events,
  onSelectCurrent,
  teamMembers,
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
  const [period, setPeriod] = useState<'global' | 'month'>('global');
  const [calendar, setCalendar] = useState<CalendarScope>(calendarScope === 'team' && teamMembers ? 'team' : 'personal');
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [page, setPage] = useState(0);
  const [retry, setRetry] = useState(0);
  const [reply, setReply] = useState<{ key: string; data: SearchPage | null; error: string } | null>(null);
  const invalidRange = Boolean(from && to && from > to);
  // 기존 '12월 12일' 입력은 보고 있던 연도를 기준으로 한 날짜다. 현재 월에 결과를 가두지는 않는다.
  const term = query.trim();
  const koreanDay = /^(?:(\d{4})년\s*)?(\d{1,2})월\s*(\d{1,2})일$/.exec(term);
  const eventTerm = koreanDay ? [koreanDay[1] ?? calendarYear, koreanDay[2].padStart(2, '0'), koreanDay[3].padStart(2, '0')].join('-') : term;
  const params = new URLSearchParams({ scope: calendar, q: eventTerm, page: String(page), size: '20' });
  if (from) params.set('from', from);
  if (to) params.set('to', to);
  const endpoint = '/api/calendar/search?' + params.toString();
  const wantsEvents = scope !== 'tasks' && period === 'global';
  const monthly = useMemo(() => {
    if (period !== 'month' || scope === 'tasks') return [];
    const q = term.toLowerCase();
    return events.filter(ev => {
      const masked = ev.id.includes('-hidden-');
      const fields = [ev.title, ev.date, formatMonthDay(ev.date)];
      if (!masked) {
        fields.push(ev.notes, getCalendarLabel(ev), getEventColorClasses(ev).labelName);
        if (calendarScope === 'personal' && 'legacyLocalNote' in ev && typeof ev.legacyLocalNote === 'string') fields.push(ev.legacyLocalNote);
      }
      return fields.some(v => v.toLowerCase().includes(q)) || matchesOccupiedDate(ev, eventTerm);
    }).sort((a,b) => a.date.localeCompare(b.date) || Number(Boolean(b.isAllDay)) - Number(Boolean(a.isAllDay)) || a.startTime.localeCompare(b.startTime));
  }, [events, period, scope, term, eventTerm, calendarScope]);
  useEffect(() => {
    if (!wantsEvents || invalidRange) return;
    let current = true;
    const timer = window.setTimeout(async () => {
      const result = await api<SearchPage>('GET', endpoint);
      if (current) setReply({ key: endpoint, data: result.ok ? result.data : null, error: result.ok ? '' : (result.message || '일정 검색에 실패했습니다.') });
    }, 200);
    return () => { current = false; window.clearTimeout(timer); };
  }, [wantsEvents, endpoint, invalidRange, retry]);
  const response = wantsEvents && !invalidRange && reply?.key === endpoint ? reply : null;
  const filteredEvents = response?.data?.items ?? [];
  const loading = wantsEvents && !invalidRange && !response;
  const problem = wantsEvents && (invalidRange ? '종료일은 시작일보다 빠를 수 없습니다.' : response?.error);
  const inputRef = useRef<HTMLInputElement | null>(null);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      inputRef.current?.focus();
    }, 30);
    return () => window.clearTimeout(timer);
  }, []);

  const listMap = useMemo(() => {
    const map = new Map<string, TaskList>();
    taskLists.forEach((l) => map.set(l.id, l));
    return map;
  }, [taskLists]);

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

  const totalResults = filteredEvents.length + filteredTasks.length + monthly.length;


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
            maxLength={100}
            aria-label="검색어"
            onChange={(e) => { setQuery(e.target.value); setPage(0); }}
            placeholder="제목 또는 날짜 (예: 2027-03-15)"
            className="flex-1 bg-transparent text-light-on-surface dark:text-dark-on-surface placeholder:text-light-on-surface-variant/70 dark:placeholder:text-dark-on-surface-variant/70 font-body text-body-md focus:outline-none"
          />
          {query && (
            <button
              type="button"
              onClick={() => { setQuery(''); setPage(0); }}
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
                  aria-pressed={active}
                  onClick={() => { setScope(tab.id); setPage(0); }}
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
            {scope === 'tasks' ? `할 일 ${filteredTasks.length}건` : period === 'month' ? `일정 ${monthly.length}건` : `일정 ${page + 1}페이지`}
          </span>
        </div>

        {scope !== 'tasks' && <div className="px-4 pt-2 flex flex-wrap items-center gap-3 text-body-sm">
          <label>검색 기간 <select aria-label="검색 기간" className="bg-light-surface dark:bg-dark-surface" value={period} onChange={e => { setPeriod(e.target.value as 'global' | 'month'); setPage(0); }}>
            <option value="global">전체 기간</option><option value="month">현재 달</option>
          </select></label>
          {period === 'month' && <span>{calendarScope === 'team' ? '팀' : '개인'} 화면 · 제목·날짜·메모·라벨·색</span>}
        </div>}
        {wantsEvents && (
          <div className="px-4 py-3 space-y-2 border-b border-light-outline-variant/40 text-light-on-surface dark:text-dark-on-surface">
            <div className="flex flex-wrap items-center gap-2 font-body text-body-sm">
              <label>캘린더 <select aria-label="검색할 캘린더" className="bg-light-surface dark:bg-dark-surface" value={calendar} onChange={e => { setCalendar(e.target.value as CalendarScope); setPage(0); }}>
                <option value="personal">개인</option>
                {teamMembers && <option value="team">팀</option>}
              </select></label>
              <span className="text-light-on-surface-variant dark:text-dark-on-surface-variant">일정 제목·날짜 검색 (메모·장소 제외)</span>
            </div>
            {koreanDay && <p className="text-body-sm">검색 날짜: {eventTerm}</p>}
            <div className="flex flex-wrap items-center gap-2 font-body text-body-sm">
              <label>시작일 <input className="bg-transparent" type="date" min="1900-01-01" max="2999-12-31" value={from} onChange={e => { setFrom(e.target.value); setPage(0); }} /></label>
              <label>종료일 <input className="bg-transparent" type="date" min="1900-01-01" max="2999-12-31" value={to} onChange={e => { setTo(e.target.value); setPage(0); }} /></label>
              {from || to ? <button type="button" className="underline" onClick={() => { setFrom(''); setTo(''); setPage(0); }}>기간 초기화</button> : <span>전 기간</span>}
            </div>
          </div>
        )}

        {/* Results List */}
        <div className="flex-1 overflow-y-auto divide-y divide-light-outline-variant/30 dark:divide-dark-outline-variant/30">
          {loading && <p role="status" className="p-3">일정을 검색하고 있습니다.</p>}
          {problem && <p role="alert" className="p-3">{problem} {!invalidRange && <button type="button" className="underline" onClick={() => { setReply(null); setRetry(r => r + 1); }}>다시 시도</button>}</p>}
          {totalResults === 0 && !loading && !problem ? (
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
              {monthly.map(ev => <button key={ev.id} type="button" className="block w-full px-4 py-3 text-left hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-low"
                onClick={() => { onSelectCurrent(ev, matchesOccupiedDate(ev, eventTerm) ? eventTerm : ev.date); onClose(); }}>
                <span className="block font-title">{ev.title}</span><span className="block text-body-sm">{formatEventSchedule(ev)}{!ev.id.includes('-hidden-') && ' · ' + getCalendarLabel(ev)}</span>
                {!ev.id.includes('-hidden-') && ev.notes && <span className="block truncate text-body-sm">{ev.notes}</span>}
              </button>)}
              {filteredEvents.map((ev, index) => (
                <button key={ev.id ?? 'masked-' + index} type="button"
                  onClick={() => { onSelectResult(ev, calendar); onClose(); }}
                  className="w-full px-4 py-3 text-left hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-low flex items-start gap-3">
                  <span aria-hidden="true" className="material-symbols-outlined text-light-primary dark:text-dark-primary">{ev.id === null ? 'lock' : 'event'}</span>
                  <span className="flex-1 min-w-0">
                    <span className="block truncate font-title text-title-md text-light-on-surface dark:text-dark-on-surface">{ev.title}</span>
                    <span className="block text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                      {ev.matchDate} · {calendar === 'team' ? (teamMembers?.find(m => m.id === ev.ownerId)?.nickname ?? '팀원') : '개인 일정'} · {ev.date === ev.matchDate ? ev.startTime + ' 시작' : ev.date + '부터 진행 중'}
                    </span>
                  </span>
                </button>
              ))}
            </>
          )}
        </div>
        {wantsEvents && (page > 0 || response?.data?.hasNext) && (
          <nav aria-label="일정 검색 페이지" className="flex items-center justify-center gap-4 px-3 py-2 border-t text-body-sm">
            <button type="button" className="disabled:opacity-40" disabled={!page} onClick={() => setPage(p => p - 1)}>이전</button>
            <span>{page + 1}페이지</span>
            <button type="button" className="disabled:opacity-40" disabled={!response?.data?.hasNext} onClick={() => setPage(p => p + 1)}>다음</button>
          </nav>
        )}
      </div>
    </div>
  );
};
