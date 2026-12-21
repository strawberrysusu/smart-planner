import { storageZone, wallInstant, zonedClock } from '../utils/calendarTimeZone';
import { useSettingsPreferences } from '../../settingsPreferences';

// 이 파일 한눈에 보기: SearchModal.tsx
// 상단 돋보기나 Ctrl+K(맥은 ⌘K)로 여는 검색 창이에요. '면접'을 정확히 어디서 찾는지 세 갈래로 나눠 보세요.
// ① 일정·전체 기간은 서버의 /api/calendar/search에 제목·메모·장소나 날짜를 물어봐요. 한 번에 최대 20건을 요청해요.
// ② 일정·현재 달은 PlannerApp.tsx에서 이미 받은 일정으로 월 안의 메모·라벨·색 이름도 찾아요.
// ③ 할 일은 서버에서 받아 둔 자료에서 제목·메모·작은 일 등을 찾아요. 아래 filteredTasks를 보세요.
//
// 결과를 눌렀을 때 이동하는 위치는 PlannerApp에 있는 <SearchModal ... />의 onSelect... 함수가 결정해요.

import { isMonthQuery, matchesOccupiedDate, occupiedMonthDate } from '../utils/eventDay';
import { api } from '../../api';
import React, { useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import { type AppSection, type CalendarEvent, type TaskItem, type TaskList } from '../types/calendar';
import { formatMonthDay, formatSignedSpoons, getCalendarLabel, getEventColorClasses, formatEventSchedule } from '../utils/calendarUtils';
import { tr } from '../../i18n';

// '개인'과 '팀' 중 한 곳을 골라요. SearchHit는 서버에서 찾은 일정 한 건의 모양이에요.
// 예를 들어 11~13일 여행을 12일로 찾으면 date는 시작일 11일, matchDate는 검색에 걸린 12일이에요.
// 가려진 팀 일정은 번호가 없을 수 있어요. hasNext는 다음 결과 묶음이 더 남았다는 표시예요.
type CalendarScope = 'personal' | 'team';
interface SearchHit {
  id: number | null;
  ownerId: number;
  title: string;
  date: string;
  matchDate: string;
  startTime: string;
  allDay?: boolean;
}
type SearchPage = { items: SearchHit[]; hasNext: boolean };

// 현재 화면의 정보와 결과를 눌렀을 때 실행할 함수들을 부모에게서 받아요.
// onSelectCurrent는 이미 가진 원본을, onSelectResult는 서버에서 찾은 요약과 달력 종류를 받아요.
interface SearchModalProps {
  isOpen: boolean;
  mobile?: boolean;
  activeSection: AppSection;
  calendarScope: CalendarScope;
  calendarYear: string;
  events: CalendarEvent[];
  onSelectCurrent: (event: CalendarEvent, date: string) => void;
  teamMembers?: { id: number; nickname: string }[];
  tasks: TaskItem[];
  taskLists: TaskList[];
  // 주소의 ?search= 값으로 처음 검색어를 채우고, 입력할 때마다 부모가 주소를 맞춰요.
  initialQuery?: string;
  onQueryChange?: (query: string) => void;
  onClose: () => void;
  onSelectResult: (event: SearchHit, calendar: CalendarScope) => void;
  onSelectTask: (task: TaskItem) => void;
  onCreateFromQuery: (query: string) => void;
  onCreateTaskFromQuery: (query: string) => void;
}

// 이 scope는 전체·일정·할 일 중 무엇을 찾을지예요. 개인·팀 선택과는 별개예요.
type SearchScope = 'all' | 'events' | 'tasks';

// 닫혀 있으면 null을 돌려줘요. 열려 있어도 달력 종류나 팀원 번호 목록으로 만든 key가 달라지면 새 창으로 시작해요.
export function SearchModal(props: SearchModalProps) {
  // 닫으면 입력·페이지·응답을 함께 버린다. 팀이 바뀐 뒤 예전 팀 결과를 재사용하지 않는다.
  return props.isOpen ? <OpenSearch key={props.calendarScope + ':' + (props.teamMembers?.map(m => m.id).join(',') ?? '')} {...props} /> : null;
}

// 실제로 검색 입력을 기억할 컴포넌트예요. {...props}로 전달받은 값들을 이름별로 꺼내 써요.
const OpenSearch: React.FC<SearchModalProps> = ({
  mobile = false,
  activeSection,
  calendarScope,
  calendarYear,
  events,
  onSelectCurrent,
  teamMembers,
  tasks,
  taskLists,
  initialQuery,
  onQueryChange,
  onClose,
  onSelectResult,
  onSelectTask,
  onCreateFromQuery,
  onCreateTaskFromQuery,
}) => {
  // useState는 현재 값과 그 값을 바꾸는 함수를 한 쌍으로 줘요. 먼저 검색어, 검색 종류, 기간, 대상 달력을 기억해요.
  const [query, setQuery] = useState(initialQuery ?? '');
  const [scope, setScope] = useState<SearchScope>('all');
  const [period, setPeriod] = useState<'global' | 'month'>('global');
  const [calendar, setCalendar] = useState<CalendarScope>(calendarScope === 'team' && teamMembers ? 'team' : 'personal');
  // from과 to는 날짜 조건이에요. page는 0번이 첫 페이지예요. retry는 같은 검색을 다시 할 때 바꾸는 숫자예요.
  // reply에는 어떤 요청의 답인지 확인할 주소와 결과 또는 오류를 함께 저장해요.
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [page, setPage] = useState(0);
  const [retry, setRetry] = useState(0);
  const [reply, setReply] = useState<{ key: string; data: SearchPage | null; error: string } | null>(null);
  const invalidRange = Boolean(from && to && from > to);
  // 기존 '12월 12일' 입력은 보고 있던 연도를 기준으로 한 날짜다. 현재 월에 결과를 가두지는 않는다.
  // trim으로 앞뒤 공백을 떼요. 아래 정규식은 '3월 9일'과 '2026년 3월 9일'(일본어 3月9日도)에서 숫자 부분을 꺼내요.
  // 연도를 생략하면 보고 있던 달력의 연도를 써요. padStart로 3을 03으로 바꾸고 -로 이어 '2026-03-09'를 만들어요.
  const term = query.trim();
  const koreanDay = /^(?:(\d{4})[년年]\s*)?(\d{1,2})[월月]\s*(\d{1,2})[일日]$/.exec(term);
  const eventTerm = koreanDay ? [koreanDay[1] ?? calendarYear, koreanDay[2].padStart(2, '0'), koreanDay[3].padStart(2, '0')].join('-') : term;
  const monthQuery = isMonthQuery(eventTerm);
  // URLSearchParams는 한글·공백·&가 섞여도 주소에 담을 수 있게 조건들을 변환해요. 입력한 시작일과 종료일만 포함해요.
  const params = new URLSearchParams({ scope: calendar, q: eventTerm, page: String(page), size: '20' });
  if (from) params.set('from', from);
  if (to) params.set('to', to);
  const endpoint = '/api/calendar/search?' + params.toString();
  const showResults = !mobile || term.length > 0;
  const wantsEvents = showResults && scope !== 'tasks' && period === 'global';
  // [현재 달] useMemo는 아래 대괄호 안의 입력이 같으면 지난 계산을 재사용할 수 있게 해요.
  // 여기서는 새 요청 없이 events에서 골라요. 영문 대소문자를 무시하려고 검색어와 비교할 값을 모두 소문자로 만들어요.
  const monthly = useMemo(() => {
    if (period !== 'month' || scope === 'tasks') return [];
    const q = term.toLowerCase();
    return events.filter(ev => {
      if (monthQuery) return occupiedMonthDate(ev, eventTerm) !== null;
      // 팀의 가려진 카드는 제공된 제목과 날짜만 검색해요. 개인 달력의 옛 메모는 사용자 브라우저의 값이므로 개인 보기에서만 찾아요.
      const masked = ev.id.includes('-hidden-');
      const fields = [ev.title, ev.date, formatMonthDay(ev.date)];
      if (!masked) {
        fields.push(ev.notes, ev.address ?? '', getCalendarLabel(ev), getEventColorClasses(ev).labelName);
        if (calendarScope === 'personal' && 'legacyLocalNote' in ev && typeof ev.legacyLocalNote === 'string') fields.push(ev.legacyLocalNote);
      }
      // some은 한 칸이라도 검색어를 포함하면 참이에요. 여러 날 일정의 중간 날짜도 matchesOccupiedDate로 검사해요.
      // 결과는 시작 날짜, 종일 여부, 시각 순으로 정렬해요. 앞 조건이 같아 0이 되면 || 뒤의 다음 비교를 실행해요.
      return fields.some(v => v.toLowerCase().includes(q)) || matchesOccupiedDate(ev, eventTerm);
    }).sort((a,b) => a.date.localeCompare(b.date) || Number(Boolean(b.isAllDay)) - Number(Boolean(a.isAllDay)) || a.startTime.localeCompare(b.startTime));
  }, [events, period, scope, term, eventTerm, calendarScope, monthQuery]);
  // [전체 기간] useEffect는 화면을 그린 뒤 서버에 보낼 일이 있을 때 실행해요. 잘못된 기간은 요청 전에 걸러요.
  // 200밀리초를 기다려 빠르게 이어 치는 글자마다 요청하는 일을 줄여요. api.ts가 요청을 보내고 응답을 정리해요.
  useEffect(() => {
    if (!wantsEvents || invalidRange) return;
    let current = true;
    const timer = window.setTimeout(async () => {
      const result = await api<SearchPage>('GET', endpoint);
      if (current) setReply({ key: endpoint, data: result.ok ? result.data : null, error: result.ok ? '' : (result.message || tr('일정 검색에 실패했습니다.')) });
    }, 200);
    // 조건이 바뀌면 이전 예약을 취소하고 current를 꺼요. 이미 보낸 요청은 늦게 도착해도 결과에 반영하지 않아요.
    return () => { current = false; window.clearTimeout(timer); };
  }, [wantsEvents, endpoint, invalidRange, retry]);
  // 답의 주소가 지금 검색 조건과 같을 때만 써요. 답을 기다리는 중, 결과가 0건인 경우, 실패를 구별해요.
  const response = wantsEvents && !invalidRange && reply?.key === endpoint ? reply : null;
  const { timeZone } = useSettingsPreferences().preferences;
  const filteredEvents = response?.data?.items ?? [];
  function displayHit(hit: SearchHit) {
    if (hit.allDay || timeZone === storageZone) return hit;
    const start = wallInstant(hit.date, hit.startTime, storageZone);
    if (start === null) return hit;
    const local = zonedClock(start, timeZone);
    const date = local.slice(0, 10);
    return { ...hit, date, startTime: local.slice(11, 16), matchDate: hit.matchDate === hit.date ? date : hit.matchDate };
  }
  const loading = wantsEvents && !invalidRange && !response;
  const problem = wantsEvents && (invalidRange ? tr('종료일은 시작일보다 빠를 수 없습니다.') : response?.error);
  const inputRef = useRef<HTMLInputElement | null>(null);
  useLayoutEffect(() => {
    inputRef.current?.focus();
  }, []);

  // 목록 번호로 이름을 빨리 꺼낼 수 있게 Map을 만들어요. 같은 목록의 할 일이 많아도 매번 목록 전체를 훑을 필요가 없어요.
  const listMap = useMemo(() => {
    const map = new Map<string, TaskList>();
    taskLists.forEach((l) => map.set(l.id, l));
    return map;
  }, [taskLists]);

  // [할 일] 일정만 볼 때는 건너뛰어요. 검색어가 비었으면 모두 포함해요. 빈 제목만 따로 찾는 기능은 아니에요.
  const filteredTasks = useMemo(() => {
    if (scope === 'events') return [];
    const q = query.trim().toLowerCase();
    return [...tasks]
      .filter((task) => {
        if (!q) return true;
        const listTitle = listMap.get(task.listId)?.title.toLowerCase() ?? '';
        const dueLabel = task.dueDate ? formatMonthDay(task.dueDate).toLowerCase() : '';
        const layerLabel =
          task.layer === 'focus' ? tr('개인 집중') : task.layer === 'collab' ? tr('팀 협업') : tr('회복 웰니스');
        // 작은 일의 제목도 비교해요. 예를 들어 큰 일은 '취업 준비'여도 그 안의 '면접 복장'으로 찾을 수 있어요.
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
      // 완료 여부를 숫자로 바꾸면 미완료가 0, 완료가 1이에요. 미완료를 먼저 놓고 같으면 만든 시각으로 비교해요.
      .sort((a, b) => Number(a.completed) - Number(b.completed) || a.createdAt - b.createdAt);
  }, [tasks, listMap, query, scope]);

  // 현재 보여 줄 개수예요. 서버의 다음 페이지까지 모두 더한 값은 아니에요.
  const totalResults = filteredEvents.length + filteredTasks.length + monthly.length;


  // 일치하는 결과가 없을 때 새 할 일이나 새 일정을 만들 수 있어요. '전체'라면 어느 탭에서 검색을 열었는지도 봐요.
  const createAsTask = scope === 'tasks' || (scope === 'all' && activeSection === 'tasks');

  // 바깥 배경은 닫기, 안쪽은 stopPropagation으로 클릭이 바깥까지 이어지지 않게 해요.
  return (
    <div
      onClick={onClose}
      className={mobile ? 'dark fixed inset-0 z-50 bg-[#202124] text-white scheme-dark' : "fixed inset-0 z-50 bg-light-on-surface/40 dark:bg-black/60 flex items-start justify-center p-4 pt-12 md:pt-20 animate-backdrop-enter"}
    >
      <div
        onClick={(e) => e.stopPropagation()}
        role="dialog"
        aria-modal="true"
        aria-label={tr('캘린더, 일정 및 할 일 검색')}
        className={mobile ? 'flex h-dvh w-full flex-col overflow-hidden' : "w-full max-w-xl rounded-lg bg-light-surface dark:bg-dark-surface border border-light-outline-variant dark:border-dark-outline-variant shadow-xl overflow-hidden flex flex-col max-h-[78vh] animate-modal-enter"}
      >
        <div className={mobile ? 'flex shrink-0 items-center gap-3 bg-[#303134] px-4 py-3' : "px-4 py-3 border-b border-light-outline-variant/60 dark:border-dark-outline-variant/60 flex items-center gap-3 bg-light-surface-container-lowest dark:bg-dark-surface-container-low"}>
          {mobile ? (
            <button type="button" onClick={onClose} aria-label={tr('검색 닫기')}
              className="grid size-11 shrink-0 place-items-center rounded-full bg-white/10 ring-1 ring-inset ring-white/10">
              <span className="material-symbols-outlined text-[28px]" aria-hidden="true">chevron_left</span>
            </button>
          ) : (
            <span className="material-symbols-outlined text-[20px] text-light-primary dark:text-dark-primary shrink-0" aria-hidden="true">
              search
            </span>
          )}
          <input
            ref={inputRef}
            type="search"
            value={query}
            maxLength={100}
            aria-label={tr('검색어')}
            onChange={(e) => { setQuery(e.target.value); setPage(0); onQueryChange?.(e.target.value); }}
            placeholder={mobile ? 'Search' : tr('제목·메모·장소 또는 날짜 (예: 2027-03-15)')}
            enterKeyHint="search"
            className={mobile ? 'min-w-0 flex-1 bg-transparent text-xl text-white caret-white placeholder:text-[#bdc1c6] focus:outline-none' : "flex-1 bg-transparent text-light-on-surface dark:text-dark-on-surface placeholder:text-light-on-surface-variant/70 dark:placeholder:text-dark-on-surface-variant/70 font-body text-body-md focus:outline-none"}
          />
          {query && (
            <button
              type="button"
              onClick={() => { setQuery(''); setPage(0); onQueryChange?.(''); inputRef.current?.focus(); }}
              aria-label={tr('검색어 지우기')}
              className="w-7 h-7 rounded-full flex items-center justify-center text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
            >
              <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
                close
              </span>
            </button>
          )}
          {!mobile && <button
            type="button"
            onClick={onClose}
            aria-label={tr('검색 닫기')}
            className="px-2.5 py-1 rounded border border-light-outline-variant dark:border-dark-outline-variant font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-high whitespace-nowrap shrink-0"
          >
            ESC
          </button>}
        </div>

        {showResults && <div className={mobile ? 'min-h-0 flex-1 overflow-y-auto overscroll-contain' : 'contents'}>
        <div className="px-4 py-2.5 border-b border-light-outline-variant/40 dark:border-dark-outline-variant/40 flex items-center justify-between gap-2 overflow-x-auto bg-light-surface dark:bg-dark-surface">
          <div className="flex items-center gap-1 p-0.5 rounded-lg bg-light-surface-container dark:bg-dark-surface-container shrink-0">
            {(
              [
                { id: 'all', label: tr('전체') },
                { id: 'tasks', label: tr('할 일') },
                { id: 'events', label: tr('일정') },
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
            {scope === 'tasks' ? tr('할 일 {0}건', filteredTasks.length) : period === 'month' ? tr('일정 {0}건', monthly.length) : tr('일정 {0}페이지', page + 1)}
          </span>
        </div>

        {/* 할 일만 고르면 기간을 고르는 줄이 사라져요. 서버에 요청하는 전체 기간 검색에서만 개인·팀과 날짜 범위를 선택해요. */}
        {scope !== 'tasks' && <div className="px-4 pt-2 flex flex-wrap items-center gap-3 text-body-sm">
          <label>{tr('검색 기간 ')}<select aria-label={tr('검색 기간')} className="bg-light-surface dark:bg-dark-surface" value={period} onChange={e => { setPeriod(e.target.value as 'global' | 'month'); setPage(0); }}>
            <option value="global">{tr('전체 기간')}</option><option value="month">{tr('현재 달')}</option>
          </select></label>
          {period === 'month' && <span>{tr('{0} 화면 · 제목·날짜·메모·장소·라벨·색', calendarScope === 'team' ? tr('팀') : tr('개인'))}</span>}
        </div>}
        {wantsEvents && (
          <div className="px-4 py-3 space-y-2 border-b border-light-outline-variant/40 text-light-on-surface dark:text-dark-on-surface">
            <div className="flex flex-wrap items-center gap-2 font-body text-body-sm">
              <label>{tr('캘린더 ')}<select aria-label={tr('검색할 캘린더')} className="bg-light-surface dark:bg-dark-surface" value={calendar} onChange={e => { setCalendar(e.target.value as CalendarScope); setPage(0); }}>
                <option value="personal">{tr('개인')}</option>
                {teamMembers && <option value="team">{tr('팀')}</option>}
              </select></label>
              <span className="text-light-on-surface-variant dark:text-dark-on-surface-variant">{tr('일정 제목·메모·장소·날짜 검색')}</span>
            </div>
            {koreanDay && <p className="text-body-sm">{tr('검색 날짜: {0}', eventTerm)}</p>}
            <div className="flex flex-wrap items-center gap-2 font-body text-body-sm">
              <label>{tr('시작일 ')}<input className="bg-transparent" type="date" min="1900-01-01" max="2999-12-31" value={from} onChange={e => { setFrom(e.target.value); setPage(0); }} /></label>
              <label>{tr('종료일 ')}<input className="bg-transparent" type="date" min="1900-01-01" max="2999-12-31" value={to} onChange={e => { setTo(e.target.value); setPage(0); }} /></label>
              {from || to ? <button type="button" className="underline" onClick={() => { setFrom(''); setTo(''); setPage(0); }}>{tr('기간 초기화')}</button> : <span>{tr('전 기간')}</span>}
            </div>
          </div>
        )}

        {/* 오류와 기다리는 중을 먼저 보여 줘요. 기간이 거꾸로면 날짜를 고쳐야 하고, 요청 실패라면 다시 시도할 수 있어요. */}
        <div className="flex-1 overflow-y-auto divide-y divide-light-outline-variant/30 dark:divide-dark-outline-variant/30">
          {loading && <p role="status" className="p-3">{tr('일정을 검색하고 있습니다.')}</p>}
          {problem && <p role="alert" className="p-3">{problem} {!invalidRange && <button type="button" className="underline" onClick={() => { setReply(null); setRetry(r => r + 1); }}>{tr('다시 시도')}</button>}</p>}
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
                  {tr('일치하는 항목이 없습니다')}
                </p>
                <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                  {tr('다른 검색어를 입력하거나 아래에서 새 항목을 바로 추가해 보세요.')}
                </p>
              </div>
              {/* 검색어를 초안 제목으로 넘겨요. 여기서 버튼을 눌러도 바로 저장되지 않고 입력 창이 열려요. */}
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
                    {createAsTask ? tr('새 할 일 "{0}"', query.trim()) : tr('새 일정 "{0}"', query.trim())}
                  </span>
                </button>
              )}
            </div>
          ) : (
            <>
              {/* 할 일마다 목록 이름과 완료한 작은 일 수를 찾아요. 누르면 부모에게 선택을 알리고 이 창은 닫아요. */}
              {filteredTasks.map((task) => {
                const listTitle = listMap.get(task.listId)?.title ?? tr('할 일');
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
                          {tr('{0} 이슬', formatSignedSpoons(task.spoons))}
                        </span>
                      </div>
                      <div className="flex items-center flex-wrap gap-1.5 font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                        <span className="font-body text-light-primary dark:text-dark-primary">{tr('할 일')}</span>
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
                            <span>{tr('단계 {0}/{1}', subDone, subTotal)}</span>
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

              {/* 현재 달 검색은 실제 걸치는 날짜면 그 날짜로, 아니면 시작일로 가요. 전체 기간 검색은 서버가 알려 준 matchDate로 이동해요. */}
              {monthly.map(ev => <button key={ev.id} type="button" className="block w-full px-4 py-3 text-left hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-low"
                onClick={() => {
                  const date = monthQuery ? occupiedMonthDate(ev, eventTerm) : matchesOccupiedDate(ev, eventTerm) ? eventTerm : null;
                  onSelectCurrent(ev, date ?? ev.date);
                  onClose();
                }}>
                <span className="block font-title">{ev.title}</span><span className="block text-body-sm">{formatEventSchedule(ev)}{!ev.id.includes('-hidden-') && ' · ' + getCalendarLabel(ev)}</span>
                {!ev.id.includes('-hidden-') && ev.notes && <span className="block truncate text-body-sm">{ev.notes}</span>}
              </button>)}
              {filteredEvents.map((hit, index) => {
                const ev = displayHit(hit);
                return (
                <button key={ev.id ?? 'masked-' + index} type="button"
                  onClick={() => { onSelectResult({ ...hit, matchDate: ev.matchDate }, calendar); onClose(); }}
                  className="w-full px-4 py-3 text-left hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-low flex items-start gap-3">
                  <span aria-hidden="true" className="material-symbols-outlined text-light-primary dark:text-dark-primary">{ev.id === null ? 'lock' : 'event'}</span>
                  <span className="flex-1 min-w-0">
                    <span className="block truncate font-title text-title-md text-light-on-surface dark:text-dark-on-surface">{ev.title}</span>
                    <span className="block text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                      {ev.matchDate} · {calendar === 'team' ? (teamMembers?.find(m => m.id === ev.ownerId)?.nickname ?? tr('팀원')) : tr('개인 일정')} · {ev.date !== ev.matchDate ? tr('{0}부터 진행 중', ev.date) : ev.allDay ? tr('종일') : tr('{0} 시작', ev.startTime)}
                    </span>
                  </span>
                </button>
              ); })}
            </>
          )}
        </div>
        {/* 컴퓨터의 페이지 번호는 0부터라 화면에는 1을 더해요. 다음 페이지가 없으면 다음 버튼을 잠가요. */}
        {wantsEvents && (page > 0 || response?.data?.hasNext) && (
          <nav aria-label={tr('일정 검색 페이지')} className="flex items-center justify-center gap-4 px-3 py-2 border-t text-body-sm">
            <button type="button" className="disabled:opacity-40" disabled={!page} onClick={() => setPage(p => p - 1)}>{tr('이전')}</button>
            <span>{tr('{0}페이지', page + 1)}</span>
            <button type="button" className="disabled:opacity-40" disabled={!response?.data?.hasNext} onClick={() => setPage(p => p + 1)}>{tr('다음')}</button>
          </nav>
        )}
        </div>}
      </div>
    </div>
  );
};
