import React, { useEffect, useMemo, useState } from 'react';
import { CALENDAR_CATEGORIES, MEMBER_CONFIGS, TODAY_ISO } from '../data/seedEvents';
import { type AppSection, type CalendarCategory, type CalendarCategoryConfig, type CalendarEvent, type MemberConfig, type MemberId, type TaskItem, type TaskList } from '../types/calendar';
import { formatMonthDay, formatSpoonCount, formatYearMonth, getMonthGridDates, getWeekDates, parseIsoDate, WEEKDAY_SHORT_LABELS } from '../utils/calendarUtils';
import { PentaskLogo } from './PentaskLogo';

interface SidebarContentProps {
  activeSection: AppSection;
  selectedDate: string;
  onSelectDate: (iso: string) => void;
  events: CalendarEvent[];
  onSelectEvent: (event: CalendarEvent) => void;
  activeCalendars: Record<Exclude<CalendarCategory, 'holiday'>, boolean>;
  onToggleCalendar: (calId: Exclude<CalendarCategory, 'holiday'>) => void;
  activeMembers: Record<MemberId, boolean>;
  onToggleMember: (memberId: MemberId) => void;
  onResetMembers: () => void;
  onCreateEvent: () => void;
  onAddRecoveryTime: () => void;
  focusCountBeforeThu: number;
  walkAdded: boolean;
  tasks: TaskItem[];
  taskLists: TaskList[];
  activeListFilter: 'all' | 'starred' | string;
  onChangeListFilter: (filter: 'all' | 'starred' | string) => void;
  onCreateTask: () => void;
  onSelectTask: (task: TaskItem) => void;
  showHolidays: boolean;
  onToggleHolidays: () => void;
  categories?: CalendarCategoryConfig[];
  members?: MemberConfig[];
  calendarScope?: 'personal' | 'team';
  teamName?: string | null;
  onChangeScope?: (scope: 'personal' | 'team') => void;
  onOpenPanel?: (panel: 'team' | 'goals' | 'interview' | 'recommend' | 'settings') => void;
  onLogout?: () => void;
  vocaUrl?: string;
  /** 팀 달력: 내 일정 / 팀원 일정을 따로 켜고 끈다 */
  showMyEvents?: boolean;
  showTeamEvents?: boolean;
  myEventCount?: number;
  teamEventCount?: number;
  onToggleMyEvents?: () => void;
  onToggleTeamEvents?: () => void;
  onCloseDrawer?: () => void;
  isDrawer?: boolean;
}

export const SidebarContent: React.FC<SidebarContentProps> = ({
  activeSection,
  selectedDate,
  onSelectDate,
  activeCalendars,
  onToggleCalendar,
  activeMembers,
  onToggleMember,
  onResetMembers,
  onCreateEvent,
  onAddRecoveryTime,
  focusCountBeforeThu,
  walkAdded,
  tasks,
  taskLists,
  activeListFilter,
  onChangeListFilter,
  onCreateTask,
  showHolidays,
  onToggleHolidays,
  categories = CALENDAR_CATEGORIES,
  members = MEMBER_CONFIGS,
  calendarScope = 'personal',
  teamName = null,
  onChangeScope,
  onOpenPanel,
  onLogout,
  vocaUrl = '',
  showMyEvents = true,
  showTeamEvents = true,
  myEventCount = 0,
  teamEventCount = 0,
  onToggleMyEvents,
  onToggleTeamEvents,
  onCloseDrawer,
  isDrawer = false,
}) => {
  const [miniMonthAnchor, setMiniMonthAnchor] = useState<string>(selectedDate);

  const activeCalendarCount = useMemo(
    () => categories.filter((c) => activeCalendars[c.id]).length,
    [activeCalendars, categories]
  );

  const activeMemberCount = useMemo(
    () => members.filter((m) => activeMembers[m.id]).length,
    [activeMembers, members]
  );

  const humanMembers = useMemo(() => members.filter((m) => !m.isVirtual), [members]);
  const virtualMembers = useMemo(() => members.filter((m) => m.isVirtual), [members]);

  const taskSummary = useMemo(() => {
    const total = tasks.length;
    const completed = tasks.filter((t) => t.completed).length;
    const starred = tasks.filter((t) => t.starred && !t.completed).length;
    const remainingDrain = tasks
      .filter((t) => !t.completed && t.spoons > 0)
      .reduce((acc, t) => acc + t.spoons, 0);
    return { total, completed, starred, remainingDrain, remainingCount: total - completed };
  }, [tasks]);

  useEffect(() => {
    const sel = parseIsoDate(selectedDate);
    const cur = parseIsoDate(miniMonthAnchor);
    if (sel.getFullYear() !== cur.getFullYear() || sel.getMonth() !== cur.getMonth()) {
      setMiniMonthAnchor(selectedDate);
    }
  }, [selectedDate]);

  const anchorDate = parseIsoDate(miniMonthAnchor);
  const miniYear = anchorDate.getFullYear();
  const miniMonth = anchorDate.getMonth();
  const monthCells = getMonthGridDates(miniYear, miniMonth);
  const activeWeekSet = new Set(getWeekDates(selectedDate));

  const shiftMiniMonth = (delta: number) => {
    const d = new Date(miniYear, miniMonth + delta, 1);
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, '0');
    setMiniMonthAnchor(`${y}-${m}-01`);
  };

  return (
    <div className="flex flex-col gap-gutter-md h-full">
      {isDrawer && (
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2">
            <div className="w-7 h-7 rounded-md bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink flex items-center justify-center">
              <PentaskLogo className="w-4 h-4" />
            </div>
            <span className="font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface tracking-tight">
              pentask
            </span>
          </div>
          {onCloseDrawer && (
            <button
              type="button"
              onClick={onCloseDrawer}
              aria-label="메뉴 닫기"
              className="w-8 h-8 rounded-full flex items-center justify-center text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
            >
              <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                close
              </span>
            </button>
          )}
        </div>
      )}

      {/* Primary CTA */}
      <div className="flex flex-col gap-gutter-sm shrink-0">
        <button
          type="button"
          onClick={() => {
            if (activeSection === 'tasks') {
              onCreateTask();
            } else {
              onCreateEvent();
            }
            onCloseDrawer?.();
          }}
          className="group w-full inline-flex items-center justify-center gap-gutter-sm px-gutter-md py-gutter-xs min-h-[38px] rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink shadow-xs hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover hover:shadow-sm hover:-translate-y-[0.5px] active:scale-[0.97] active:translate-y-0 transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] font-label text-label-md whitespace-nowrap cursor-pointer"
        >
          <span
            className="material-symbols-outlined text-[18px] transition-transform duration-200 ease-[cubic-bezier(0.2,0,0,1)] group-hover:scale-110"
            aria-hidden="true"
          >
            {activeSection === 'tasks' ? 'add_task' : 'add'}
          </span>
          <span>{activeSection === 'tasks' ? '새 할 일' : '새 일정'}</span>
        </button>
      </div>

      {/* 개인 / 팀 달력 전환 */}
      <div className="flex flex-col gap-1 shrink-0">
        <div className="grid grid-cols-2 p-0.5 rounded-full bg-light-surface-container dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant">
          <button
            type="button"
            onClick={() => onChangeScope?.('personal')}
            aria-pressed={calendarScope === 'personal'}
            className={`relative z-10 inline-flex items-center justify-center gap-1.5 px-2 min-h-[30px] rounded-full font-label text-label-sm transition-colors ${
              calendarScope === 'personal'
                ? 'bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink'
                : 'text-light-on-surface-variant dark:text-dark-on-surface-variant'
            }`}
          >
            <span className="material-symbols-outlined text-[15px]" aria-hidden="true">
              person
            </span>
            내 달력
          </button>
          <button
            type="button"
            onClick={() => onChangeScope?.('team')}
            aria-pressed={calendarScope === 'team'}
            className={`relative z-10 inline-flex items-center justify-center gap-1.5 px-2 min-h-[30px] rounded-full font-label text-label-sm transition-colors ${
              calendarScope === 'team'
                ? 'bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink'
                : 'text-light-on-surface-variant dark:text-dark-on-surface-variant'
            }`}
          >
            <span className="material-symbols-outlined text-[15px]" aria-hidden="true">
              groups
            </span>
            {teamName ? '팀 달력' : '팀'}
          </button>
        </div>
        {calendarScope === 'team' && teamName && (
          <p className="px-1 font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant truncate">
            {teamName}
          </p>
        )}
      </div>

      {/* 메뉴: 팀 관리, 목표, 면접 연습, 추천, 설정, 로그아웃 */}
      {onOpenPanel && (
        <nav aria-label="더 보기" className="flex flex-col gap-0.5 shrink-0">
          {(
            [
              ['team', '팀 관리', 'group_add'],
              ['goals', '목표', 'flag'],
              ['interview', '면접 연습', 'record_voice_over'],
              ['recommend', '추천', 'casino'],
              ['settings', '설정', 'settings'],
            ] as const
          ).map(([panel, label, icon]) => (
            <button
              key={panel}
              type="button"
              onClick={() => {
                onOpenPanel(panel);
                onCloseDrawer?.();
              }}
              className="w-full px-2.5 py-1.5 rounded-md flex items-center gap-2 text-left font-body text-body-sm text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high transition-colors"
            >
              <span className="material-symbols-outlined text-[17px] text-light-on-surface-variant dark:text-dark-on-surface-variant" aria-hidden="true">
                {icon}
              </span>
              {label}
            </button>
          ))}
          {vocaUrl !== '' && (
            <a
              href={vocaUrl}
              target="_blank"
              rel="noopener noreferrer"
              className="w-full px-2.5 py-1.5 rounded-md flex items-center gap-2 text-left font-body text-body-sm text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high transition-colors"
            >
              <span className="material-symbols-outlined text-[17px] text-light-on-surface-variant dark:text-dark-on-surface-variant" aria-hidden="true">
                menu_book
              </span>
              단어 학습
            </a>
          )}
          {onLogout && (
            <button
              type="button"
              onClick={onLogout}
              className="w-full px-2.5 py-1.5 rounded-md flex items-center gap-2 text-left font-body text-body-sm text-light-error dark:text-dark-error hover:bg-light-error-container dark:hover:bg-dark-error-container transition-colors"
            >
              <span className="material-symbols-outlined text-[17px]" aria-hidden="true">
                logout
              </span>
              로그아웃
            </button>
          )}
        </nav>
      )}

      {activeSection === 'tasks' ? (
        <div key="sidebar-tasks" className="flex-1 flex flex-col gap-gutter-md min-h-0 animate-view-enter">
          {/* Tasks Scope Navigation */}
          <section aria-label="할 일 보기" className="flex flex-col gap-1">
            <button
              type="button"
              onClick={() => {
                onChangeListFilter('all');
                onCloseDrawer?.();
              }}
              className={`w-full px-3 py-2 rounded-full flex items-center justify-between text-left transition-colors ${
                activeListFilter === 'all'
                  ? 'bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink'
                  : 'text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
              }`}
            >
              <span className="flex items-center gap-2.5 font-label text-label-md">
                <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                  checklist
                </span>
                <span>전체 할 일</span>
              </span>
              <span className="font-mono text-mono-sm tabular-nums opacity-85">
                {taskSummary.completed}/{taskSummary.total}
              </span>
            </button>

            <button
              type="button"
              onClick={() => {
                onChangeListFilter('starred');
                onCloseDrawer?.();
              }}
              className={`w-full px-3 py-2 rounded-full flex items-center justify-between text-left transition-colors ${
                activeListFilter === 'starred'
                  ? 'bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink'
                  : 'text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
              }`}
            >
              <span className="flex items-center gap-2.5 font-label text-label-md">
                <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                  star
                </span>
                <span>중요</span>
              </span>
              <span className="font-mono text-mono-sm tabular-nums opacity-85">
                {taskSummary.starred}
              </span>
            </button>
          </section>

          {/* My Lists with Mini Progress Bars */}
          <section aria-label="할 일 목록" className="pt-2 border-t border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-2 min-h-0 overflow-y-auto">
            <h2 className="font-title text-title-sm text-light-on-surface dark:text-dark-on-surface px-1">
              목록 ({taskLists.length})
            </h2>
            <div className="flex flex-col gap-1.5">
              {taskLists.map((list) => {
                const listTasks = tasks.filter((t) => t.listId === list.id);
                const done = listTasks.filter((t) => t.completed).length;
                const total = listTasks.length;
                const pct = total === 0 ? 0 : Math.round((done / total) * 100);
                const active = activeListFilter === list.id;
                const barTint =
                  list.color === 'tertiary'
                    ? 'bg-light-tertiary dark:bg-dark-tertiary'
                    : list.color === 'secondary'
                      ? 'bg-light-secondary dark:bg-dark-secondary'
                      : 'bg-light-primary dark:bg-dark-primary';

                return (
                  <button
                    key={list.id}
                    type="button"
                    onClick={() => {
                      onChangeListFilter(list.id);
                      onCloseDrawer?.();
                    }}
                    className={`w-full px-2.5 py-2 rounded-md text-left flex flex-col gap-1.5 transition-colors border ${
                      active
                        ? 'bg-light-surface-container-lowest dark:bg-dark-surface-container-high border-light-ink dark:border-dark-ink text-light-on-surface dark:text-dark-on-surface'
                        : 'bg-light-surface-container-lowest/70 dark:bg-dark-surface-container/60 border-transparent text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-lowest dark:hover:bg-dark-surface-container-high'
                    }`}
                  >
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-body text-body-md font-medium truncate">
                        {list.title}
                      </span>
                      <span className="font-mono text-mono-sm tabular-nums opacity-85 shrink-0">
                        {done}/{total}
                      </span>
                    </div>
                    <div className="w-full h-1 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high overflow-hidden">
                      <div
                        className={`h-full rounded-full transition-all duration-300 ${barTint}`}
                        style={{ width: `${pct}%` }}
                      />
                    </div>
                  </button>
                );
              })}
            </div>
          </section>

          {/* Tasks Energy Summary Card */}
          <article className="mt-auto p-gutter-md rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-gutter-sm">
            <header className="flex items-center gap-gutter-sm">
              <span
                className="material-symbols-outlined material-symbols-filled text-[20px] text-light-tertiary dark:text-dark-tertiary"
                aria-hidden="true"
              >
                bolt
              </span>
              <h3 className="font-title text-title-sm text-light-on-surface dark:text-dark-on-surface">
                남은 할 일 에너지
              </h3>
            </header>
            <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant text-pretty">
              {taskSummary.remainingCount === 0
                ? '모든 할 일을 완료했습니다. 잠시 편히 쉬며 재충전하세요.'
                : `남은 할 일 ${taskSummary.remainingCount}개에 약 +${formatSpoonCount(taskSummary.remainingDrain)} 스푼의 부하가 예상됩니다.`}
            </p>
          </article>
        </div>
      ) : (
        <div key="sidebar-calendar" className="flex-1 flex flex-col gap-gutter-md min-h-0 overflow-y-auto pr-0.5 animate-view-enter">
          {/* Mini Month Calendar */}
          <section aria-label={`${formatYearMonth(miniMonthAnchor)} 미니 캘린더`} className="flex flex-col gap-gutter-xs shrink-0">
            <div className="flex items-center justify-between px-gutter-xs">
              <h2 className="font-title text-title-sm text-light-on-surface dark:text-dark-on-surface tabular-nums">
                {formatYearMonth(miniMonthAnchor)}
              </h2>
              <div className="flex items-center gap-gutter-xs">
                <button
                  type="button"
                  onClick={() => shiftMiniMonth(-1)}
                  aria-label="이전 달"
                  className="w-6 h-6 rounded-full flex items-center justify-center text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
                >
                  <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
                    chevron_left
                  </span>
                </button>
                <button
                  type="button"
                  onClick={() => shiftMiniMonth(1)}
                  aria-label="다음 달"
                  className="w-6 h-6 rounded-full flex items-center justify-center text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
                >
                  <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
                    chevron_right
                  </span>
                </button>
              </div>
            </div>

            <div className="grid grid-cols-7 gap-y-0.5 text-center">
              {WEEKDAY_SHORT_LABELS.map((d, dIdx) => (
                <span
                  key={`${d}-${dIdx}`}
                  className={`font-label text-label-sm py-0.5 ${
                    dIdx === 0
                      ? 'text-light-error dark:text-dark-error'
                      : 'text-light-on-surface-variant dark:text-dark-on-surface-variant'
                  }`}
                >
                  {d}
                </span>
              ))}

              {monthCells.map((cell, idx) => {
                const isSelected = cell.iso === selectedDate;
                const isToday = cell.iso === TODAY_ISO;
                const inActiveWeek = activeWeekSet.has(cell.iso);
                const colIdx = idx % 7;

                let weekBg = '';
                if (inActiveWeek) {
                  weekBg = 'bg-light-surface-container-high/80 dark:bg-dark-surface-container-high/80';
                  if (colIdx === 0) weekBg += ' rounded-l-full';
                  if (colIdx === 6) weekBg += ' rounded-r-full';
                }

                return (
                  <div key={cell.iso} className={`flex items-center justify-center ${weekBg}`}>
                    <button
                      type="button"
                      onClick={() => {
                        onSelectDate(cell.iso);
                        onCloseDrawer?.();
                      }}
                      aria-label={formatMonthDay(cell.iso)}
                      aria-pressed={isSelected}
                      className={`w-6 h-6 rounded-full font-mono text-mono-sm tabular-nums flex items-center justify-center transition-colors duration-state-change ${
                        isSelected
                          ? 'bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-semibold'
                          : isToday
                            ? 'ring-1 ring-light-tertiary dark:ring-dark-tertiary text-light-tertiary dark:text-dark-tertiary font-semibold'
                            : cell.inMonth
                              ? colIdx === 0
                                ? 'text-light-error dark:text-dark-error hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                                : 'text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                              : 'text-light-on-surface-variant/55 dark:text-dark-on-surface-variant/50 hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                      }`}
                    >
                      {cell.dayNum}
                    </button>
                  </div>
                );
              })}
            </div>

            {/* Holiday Visibility Switch below Mini Calendar */}
            <div className="mt-1.5 pt-2 border-t border-light-outline-variant/60 dark:border-dark-outline-variant/60 flex items-center justify-between gap-2 px-1">
              <span className="flex items-center gap-1.5 font-body text-body-sm text-light-on-surface dark:text-dark-on-surface">
                <span className="w-2.5 h-2.5 rounded-sm bg-holiday-red shrink-0" aria-hidden="true" />
                <span>공휴일 표시</span>
              </span>
              <button
                type="button"
                role="switch"
                aria-checked={showHolidays}
                aria-label="공휴일 표시 전환"
                onClick={onToggleHolidays}
                className={`relative inline-flex h-5 w-10 shrink-0 items-center rounded-full p-0.5 transition-colors duration-200 ease-[cubic-bezier(0.2,0,0,1)] active:scale-95 cursor-pointer ${
                  showHolidays
                    ? 'bg-light-primary-container dark:bg-dark-primary-container'
                    : 'bg-light-surface-container-highest dark:bg-dark-surface-container-highest'
                }`}
              >
                <span
                  className={`inline-block h-4 w-4 rounded-full transition-transform duration-200 ease-[cubic-bezier(0.2,0,0,1)] bg-white ${
                    showHolidays ? 'translate-x-5' : 'translate-x-0'
                  }`}
                />
              </button>
            </div>
          </section>

          {/* My Calendars (6 Color Schemes) */}
          <section
            aria-label={calendarScope === 'team' ? '팀 라벨' : '내 캘린더'}
            className="pt-gutter-sm border-t border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-1.5 shrink-0"
          >
            <div className="flex items-center justify-between px-1">
              <span className="font-label text-label-sm tracking-wider text-light-on-surface-variant dark:text-dark-on-surface-variant">
                {calendarScope === 'team' ? '팀 라벨' : '내 캘린더'}
              </span>
              <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                {activeCalendarCount}개 활성
              </span>
            </div>

            <div className="flex flex-col gap-1">
              {categories.map((cal) => {
                const active = activeCalendars[cal.id];
                return (
                  <button
                    key={cal.id}
                    type="button"
                    aria-pressed={active}
                    onClick={() => onToggleCalendar(cal.id)}
                    className={`w-full flex items-center justify-between px-2.5 py-1.5 rounded-md transition-colors duration-state-change ${
                      active
                        ? 'bg-light-surface-container dark:bg-dark-surface-container text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                        : 'bg-light-surface-container/50 dark:bg-dark-surface-container/40 text-light-on-surface-variant dark:text-dark-on-surface-variant opacity-55 hover:opacity-80'
                    }`}
                  >
                    <span className="flex items-center gap-2 min-w-0">
                      <span className={`w-3 h-3 rounded-sm shrink-0 ${cal.swatchClass}`} aria-hidden="true" />
                      <span className="font-body text-body-sm truncate">{cal.label}</span>
                    </span>
                    <span
                      className={`material-symbols-outlined text-[16px] shrink-0 ${
                        active ? cal.checkClass : 'text-light-on-surface-variant/60 dark:text-dark-on-surface-variant/60'
                      }`}
                      aria-hidden="true"
                    >
                      {active ? 'check_circle' : 'radio_button_unchecked'}
                    </span>
                  </button>
                );
              })}
            </div>
          </section>

          {/* 팀 달력: 내 일정 / 팀원 일정 켜고 끄기 */}
          {calendarScope === 'team' && (onToggleMyEvents || onToggleTeamEvents) && (
            <section aria-label="일정 구분" className="pt-gutter-sm border-t border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-1.5 shrink-0">
              <div className="flex items-center justify-between px-1">
                <span className="font-label text-label-sm tracking-wider text-light-on-surface-variant dark:text-dark-on-surface-variant">
                  일정 구분
                </span>
                <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                  {myEventCount + teamEventCount}개
                </span>
              </div>

              <button
                type="button"
                aria-pressed={showMyEvents}
                onClick={onToggleMyEvents}
                className={`w-full flex items-center justify-between px-2.5 py-1.5 rounded-md transition-colors duration-state-change ${
                  showMyEvents
                    ? 'bg-light-surface-container dark:bg-dark-surface-container text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                    : 'bg-light-surface-container/50 dark:bg-dark-surface-container/40 text-light-on-surface-variant dark:text-dark-on-surface-variant opacity-55 hover:opacity-80'
                }`}
              >
                <span className="flex items-center gap-2 min-w-0">
                  <span className="inline-flex items-center justify-center w-6 h-6 rounded-full bg-light-primary-soft dark:bg-dark-primary-soft text-light-primary dark:text-dark-primary font-label text-[11px] shrink-0">
                    나
                  </span>
                  <span className="font-body text-body-sm truncate">내 일정</span>
                </span>
                <span className="flex items-center gap-2 shrink-0">
                  <span className="font-mono text-mono-sm tabular-nums opacity-80">{myEventCount}</span>
                  <span className={`material-symbols-outlined text-[16px] ${showMyEvents ? 'text-light-primary dark:text-dark-primary' : 'text-light-on-surface-variant/60'}`} aria-hidden="true">
                    {showMyEvents ? 'check_box' : 'check_box_outline_blank'}
                  </span>
                </span>
              </button>

              <button
                type="button"
                aria-pressed={showTeamEvents}
                onClick={onToggleTeamEvents}
                className={`w-full flex items-center justify-between px-2.5 py-1.5 rounded-md transition-colors duration-state-change ${
                  showTeamEvents
                    ? 'bg-light-surface-container dark:bg-dark-surface-container text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                    : 'bg-light-surface-container/50 dark:bg-dark-surface-container/40 text-light-on-surface-variant dark:text-dark-on-surface-variant opacity-55 hover:opacity-80'
                }`}
              >
                <span className="flex items-center gap-2 min-w-0">
                  <span className="inline-flex items-center justify-center w-6 h-6 rounded-full bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft shrink-0">
                    <span className="material-symbols-outlined text-[14px]" aria-hidden="true">
                      groups
                    </span>
                  </span>
                  <span className="font-body text-body-sm truncate">팀원 일정</span>
                </span>
                <span className="flex items-center gap-2 shrink-0">
                  <span className="font-mono text-mono-sm tabular-nums opacity-80">{teamEventCount}</span>
                  <span className={`material-symbols-outlined text-[16px] ${showTeamEvents ? 'text-light-primary dark:text-dark-primary' : 'text-light-on-surface-variant/60'}`} aria-hidden="true">
                    {showTeamEvents ? 'check_box' : 'check_box_outline_blank'}
                  </span>
                </span>
              </button>

              <p className="px-1 font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                내 일정은 ‘나’ 표시로 구분돼요. 팀원 일정은 각자의 라벨 색으로 보여요.
              </p>
            </section>
          )}

          {/* Member & Virtual Member Filter */}
          <section
            aria-label={calendarScope === 'team' ? '팀원 필터' : '멤버 필터'}
            className="pt-gutter-sm border-t border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-1.5 shrink-0"
          >
            <div className="flex items-center justify-between px-1">
              <span className="font-label text-label-sm tracking-wider text-light-on-surface-variant dark:text-dark-on-surface-variant">
                {calendarScope === 'team' ? '팀원 필터' : '멤버 필터'}
              </span>
              <button
                type="button"
                onClick={onResetMembers}
                className="font-label text-label-sm text-light-primary dark:text-dark-primary hover:underline"
              >
                전체 보기
              </button>
            </div>

            <div className="flex flex-col gap-1">
              {humanMembers.map((member) => {
                const active = activeMembers[member.id];
                return (
                  <button
                    key={member.id}
                    type="button"
                    aria-pressed={active}
                    onClick={() => onToggleMember(member.id)}
                    className={`w-full flex items-center justify-between px-2.5 py-1.5 rounded-md transition-colors duration-state-change ${
                      active
                        ? 'bg-light-surface-container dark:bg-dark-surface-container text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                        : 'bg-light-surface-container/50 dark:bg-dark-surface-container/40 text-light-on-surface-variant dark:text-dark-on-surface-variant opacity-50 hover:opacity-80'
                    }`}
                  >
                    <span className="flex items-center gap-2 min-w-0">
                      <span
                        className={`inline-flex items-center justify-center w-6 h-6 rounded-full font-label text-label-sm shrink-0 ${member.badgeClass}`}
                      >
                        {member.avatarText}
                      </span>
                      <span className="font-body text-body-sm truncate">{member.name}</span>
                    </span>
                    <span
                      className={`material-symbols-outlined text-[16px] shrink-0 ${
                        active ? 'text-light-primary dark:text-dark-primary' : 'text-light-on-surface-variant/60'
                      }`}
                      aria-hidden="true"
                    >
                      {active ? 'check_box' : 'check_box_outline_blank'}
                    </span>
                  </button>
                );
              })}

              {virtualMembers.length > 0 && (
                <span className="font-label text-label-sm tracking-wider text-light-on-surface-variant/80 dark:text-dark-on-surface-variant/80 px-1 pt-1">
                  가상 멤버
                </span>
              )}

              {virtualMembers.map((member) => {
                const active = activeMembers[member.id];
                return (
                  <button
                    key={member.id}
                    type="button"
                    aria-pressed={active}
                    onClick={() => onToggleMember(member.id)}
                    className={`w-full flex items-center justify-between px-2.5 py-1.5 rounded-md transition-colors duration-state-change ${
                      active
                        ? 'bg-light-surface-container dark:bg-dark-surface-container text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                        : 'bg-light-surface-container/50 dark:bg-dark-surface-container/40 text-light-on-surface-variant dark:text-dark-on-surface-variant opacity-50 hover:opacity-80'
                    }`}
                  >
                    <span className="flex items-center gap-2 min-w-0">
                      <span
                        className={`inline-flex items-center justify-center w-6 h-6 rounded-full shrink-0 ${member.badgeClass}`}
                      >
                        <span className="material-symbols-outlined text-[14px]" aria-hidden="true">
                          {member.icon}
                        </span>
                      </span>
                      <span className="font-body text-body-sm truncate">{member.name}</span>
                    </span>
                    <span
                      className={`material-symbols-outlined text-[16px] shrink-0 ${
                        active ? 'text-light-primary dark:text-dark-primary' : 'text-light-on-surface-variant/60'
                      }`}
                      aria-hidden="true"
                    >
                      {active ? 'check_box' : 'check_box_outline_blank'}
                    </span>
                  </button>
                );
              })}
            </div>

            <p className="px-1 font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
              {members.length}명 중 {activeMemberCount}명의 일정 표시 중
            </p>
          </section>

          {/* Gentle Pacing Card */}
          <article className="mt-auto p-gutter-md rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-gutter-sm shrink-0">
            <header className="flex items-center gap-gutter-sm">
              <span
                className="material-symbols-outlined material-symbols-filled text-[20px] text-light-tertiary dark:text-dark-tertiary"
                aria-hidden="true"
              >
                self_improvement
              </span>
              <h3 className="font-title text-title-sm text-light-on-surface dark:text-dark-on-surface">
                부드러운 페이스
              </h3>
            </header>
            <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant text-pretty">
              {focusCountBeforeThu >= 3
                ? `목요일 전까지 개인 집중 블록이 ${focusCountBeforeThu}개 있습니다. 조용히 숨 고를 시간을 남겨두세요.`
                : '이번 주 집중과 협업 리듬이 균형 잡혀 있습니다. 일정 사이 짧은 휴식을 챙겨보세요.'}
            </p>
            <footer className="pt-gutter-xs">
              <button
                type="button"
                onClick={() => {
                  onAddRecoveryTime();
                  onCloseDrawer?.();
                }}
                className="w-full inline-flex items-center justify-center gap-gutter-xs px-gutter-md py-gutter-xs min-h-[34px] rounded-full bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft border border-light-outline-variant dark:border-dark-outline-variant hover:bg-light-tertiary dark:hover:bg-dark-tertiary hover:text-light-on-tertiary dark:hover:text-dark-on-tertiary transition-colors duration-state-change font-label text-label-md whitespace-nowrap"
              >
                <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
                  spa
                </span>
                <span>{walkAdded ? '회복 시간 추가' : '산책 일정 추가'}</span>
              </button>
            </footer>
          </article>
        </div>
      )}
    </div>
  );
};
