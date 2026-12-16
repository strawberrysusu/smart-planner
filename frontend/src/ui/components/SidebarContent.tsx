import React, { useMemo, useState } from 'react';
import { ddayBadgeClass, getDDay } from '../../dday';
import { getCalendarDay, dateToneClass } from '../../holidayStore';
import { useSettingsPreferences } from '../../settingsPreferences';
import { CALENDAR_CATEGORIES, MEMBER_CONFIGS } from '../data/seedEvents';
import { useCalendarToday } from './useSeoulClock';
import { type AppSection, type CalendarCategory, type CalendarCategoryConfig, type CalendarEvent, type MemberConfig, type MemberId, type TaskItem, type TaskList } from '../types/calendar';
import { formatMonthDay, formatSpoonCount, formatYearMonth, getMonthGridDates, getWeekDates, parseIsoDate } from '../utils/calendarUtils';
import { weekColumnWeekday, weekdayOrder } from '../../weekStart';
import { lunarDateFor } from '../../lunarCalendar';
import { isArchived } from '../utils/taskArchive';
import { PentaskHomeButton } from './PentaskLogo';
import { tr, weekdayLabels } from '../../i18n';

interface SidebarContentProps {
  activeSection: AppSection;
  onHome: () => void;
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
  showCalendarList?: boolean;
  onToggleCalendarList?: () => void;
  hideDDay?: boolean;
  categories?: CalendarCategoryConfig[];
  members?: MemberConfig[];
  calendarScope?: 'personal' | 'team';
  teamName?: string | null;
  onChangeScope?: (scope: 'personal' | 'team') => void;
  onOpenPanel?: (panel: 'team' | 'goals' | 'recommend' | 'settings') => void;
  showMyEvents?: boolean;
  showTeamEvents?: boolean;
  myEventCount?: number;
  teamEventCount?: number;
  onToggleMyEvents?: () => void;
  onToggleTeamEvents?: () => void;
  onCloseDrawer?: () => void;
  drawerCloseButton?: React.Ref<HTMLButtonElement>;
  isDrawer?: boolean;
}

// 공휴일 표시와 라벨 목록이 같은 모양의 스위치를 함께 써요.
function SidebarSwitch({ checked, label, onToggle }: { checked: boolean; label: string; onToggle?: () => void }) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      aria-label={label}
      onClick={onToggle}
      className={`relative inline-flex h-5 w-10 shrink-0 items-center rounded-full p-0.5 transition-colors duration-200 ease-[cubic-bezier(0.2,0,0,1)] active:scale-95 cursor-pointer ${
        checked
          ? 'bg-light-primary-container dark:bg-dark-primary-container'
          : 'bg-light-surface-container-highest dark:bg-dark-surface-container-highest'
      }`}
    >
      <span
        className={`inline-block h-4 w-4 rounded-full transition-transform duration-200 ease-[cubic-bezier(0.2,0,0,1)] bg-white ${
          checked ? 'translate-x-5' : 'translate-x-0'
        }`}
      />
    </button>
  );
}

export const SidebarContent: React.FC<SidebarContentProps> = ({
  activeSection,
  onHome,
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
  showCalendarList = true,
  onToggleCalendarList,
  hideDDay = false,
  categories = CALENDAR_CATEGORIES,
  members = MEMBER_CONFIGS,
  calendarScope = 'personal',
  teamName = null,
  onChangeScope,
  onOpenPanel,
  showMyEvents = true,
  showTeamEvents = true,
  myEventCount = 0,
  teamEventCount = 0,
  onToggleMyEvents,
  onToggleTeamEvents,
  onCloseDrawer,
  drawerCloseButton,
  isDrawer = false,
}) => {
  const { preferences } = useSettingsPreferences();
  const saturdayBlue = preferences.saturdayBlue;
  const showLunar = preferences.lunarCalendar;
  const today = useCalendarToday();
  const selectCalendar = (scope: 'personal' | 'team') => {
    onChangeScope?.(scope);
    onCloseDrawer?.();
  };
  const [preview, setPreview] = useState<{ from: string; anchor: string } | null>(null);
  if (preview && preview.from !== selectedDate) setPreview(null);
  const miniMonthAnchor = preview?.anchor ?? selectedDate;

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
    const counted = tasks.filter((t) => !(typeof t.archivedAt === 'number' && t.archivedAt > 0) || t.completed);
    const total = counted.length;
    const completed = counted.filter((t) => t.completed).length;
    const starred = counted.filter((t) => t.starred && !t.completed).length;
    const remainingDrain = counted
      .filter((t) => !t.completed && t.spoons > 0)
      .reduce((acc, t) => acc + t.spoons, 0);
    return { total, completed, starred, remainingDrain, remainingCount: total - completed };
  }, [tasks]);

  const weekStartsOn = preferences.weekStartsOn;
  const anchorDate = parseIsoDate(miniMonthAnchor);
  const miniYear = anchorDate.getFullYear();
  const miniMonth = anchorDate.getMonth();
  const monthCells = getMonthGridDates(miniYear, miniMonth, weekStartsOn);
  const activeWeekSet = new Set(getWeekDates(selectedDate, weekStartsOn));

  const shiftMiniMonth = (delta: number) => {
    const d = new Date(miniYear, miniMonth + delta, 1);
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, '0');
    setPreview({ from: selectedDate, anchor: `${y}-${m}-01` });
  };

  return (
    <div className="planner-sidebar-content flex flex-col gap-gutter-md h-full min-h-0">
      {isDrawer && (
        <div className="flex items-center justify-between">
          <PentaskHomeButton inDrawer activeSection={activeSection} onClick={onHome} />
          {onCloseDrawer && (
            <button
              type="button"
              ref={drawerCloseButton}
              onClick={onCloseDrawer}
              aria-label={tr('메뉴 닫기')}
              className="w-8 h-8 rounded-full flex items-center justify-center text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
            >
              <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                close
              </span>
            </button>
          )}
        </div>
      )}

      <div className="planner-sidebar-create flex flex-col gap-gutter-sm shrink-0">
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
          <span>{activeSection === 'tasks' ? tr('새 할 일') : tr('새 일정')}</span>
        </button>
      </div>

      {activeSection === 'calendar' && (
        <section aria-label={tr('{0} 미니 캘린더', formatYearMonth(miniMonthAnchor))} className="flex flex-col gap-gutter-xs shrink-0">
          <div className="flex items-center justify-between px-gutter-xs">
            <h2 className="font-title text-title-sm text-light-on-surface dark:text-dark-on-surface tabular-nums">
              {formatYearMonth(miniMonthAnchor)}
            </h2>
            <div className="flex items-center gap-gutter-xs">
              <button
                type="button"
                onClick={() => shiftMiniMonth(-1)}
                aria-label={tr('이전 달')}
                className="w-7 h-7 rounded-full flex items-center justify-center text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
              >
                <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
                  chevron_left
                </span>
              </button>
              <button
                type="button"
                onClick={() => shiftMiniMonth(1)}
                aria-label={tr('다음 달')}
                className="w-7 h-7 rounded-full flex items-center justify-center text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
              >
                <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
                  chevron_right
                </span>
              </button>
            </div>
          </div>

          <div className="grid grid-cols-7 gap-y-0.5 text-center">
            {weekdayOrder(weekdayLabels(true), weekStartsOn).map((d, dIdx) => {
              const weekday = weekColumnWeekday(dIdx, weekStartsOn);
              return (
                <span
                  key={`${d}-${dIdx}`}
                  className={`font-label text-label-sm py-0.5 ${
                    weekday === 0
                      ? 'kr-red-date'
                      : weekday === 6
                        ? saturdayBlue ? 'kr-blue-date' : 'kr-red-date'
                        : 'text-light-on-surface-variant dark:text-dark-on-surface-variant'
                  }`}
                >
                  {d}
                </span>
              );
            })}

            {monthCells.map((cell, idx) => {
              const isSelected = cell.iso === selectedDate;
              const isToday = cell.iso === today;
              const inActiveWeek = activeWeekSet.has(cell.iso);
              const colIdx = idx % 7;
              const day = getCalendarDay(cell.iso, showHolidays);
              const { holiday } = day;
              const lunar = showLunar ? lunarDateFor(cell.iso) : null;
              const dateLabel = [formatMonthDay(cell.iso), lunar?.fullLabel, holiday].filter(Boolean).join(', ');
              const toneClass = dateToneClass(day, saturdayBlue, isToday);
              const hasTone = dateToneClass(day, saturdayBlue) !== '';

              let weekBg = '';
              if (inActiveWeek) {
                weekBg = 'bg-light-surface-container-high/80 dark:bg-dark-surface-container-high/80';
                if (colIdx === 0) weekBg += ' rounded-l-full';
                if (colIdx === 6) weekBg += ' rounded-r-full';
              }

              return (
                <div key={cell.iso} className={`flex flex-col items-center justify-center py-0.5 ${weekBg}`}>
                  <button
                    type="button"
                    onClick={() => {
                      onSelectDate(cell.iso);
                      onCloseDrawer?.();
                    }}
                    aria-label={dateLabel}
                    title={holiday || lunar ? dateLabel : undefined}
                    aria-pressed={isSelected}
                    aria-current={isToday ? 'date' : undefined}
                    className={`w-7 h-7 rounded-full font-mono text-mono-sm tabular-nums flex items-center justify-center transition-colors duration-state-change ${
                      isToday
                        ? 'bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-semibold'
                        : cell.inMonth
                          ? 'text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                          : 'text-light-on-surface-variant/55 dark:text-dark-on-surface-variant/50 hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                    } ${toneClass} ${
                      isSelected && !isToday ? 'ring-2 ring-inset ring-light-tertiary dark:ring-dark-tertiary' : ''
                    } ${hasTone && !cell.inMonth && !isSelected && !isToday ? 'opacity-65' : ''}`}
                  >
                    {cell.dayNum}
                  </button>
                  {lunar && (
                    <span aria-hidden="true" title={lunar.fullLabel}
                      className={`font-label text-[0.5rem] leading-none tabular-nums ${
                        cell.inMonth
                          ? 'text-light-on-surface-variant dark:text-dark-on-surface-variant'
                          : 'text-light-on-surface-variant/55 dark:text-dark-on-surface-variant/50'
                      }`}>
                      음 {lunar.label}
                    </span>
                  )}
                </div>
              );
            })}
          </div>
        </section>
      )}

      <div className="flex flex-col gap-1 shrink-0">
        <div className="grid grid-cols-2 p-0.5 rounded-full bg-light-surface-container dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant">
          <button
            type="button"
            onClick={() => selectCalendar('personal')}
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
            {tr('내 달력')}
          </button>
          <button
            type="button"
            onClick={() => selectCalendar('team')}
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
            {tr('팀 달력')}
          </button>
        </div>
        {calendarScope === 'team' && teamName && (
          <p className="px-1 font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant truncate">
            {teamName}
          </p>
        )}
      </div>

      <div key={activeSection} className="planner-sidebar-scroll flex-1 min-h-0 overflow-y-auto flex flex-col gap-gutter-md pr-0.5">
        {onOpenPanel && (
          <nav aria-label={tr('더 보기')} className="grid grid-cols-2 gap-1 shrink-0">
            {(
              [
                ['goals', tr('목표'), 'flag'],
                ['team', tr('팀 관리'), 'group_add'],
                ['recommend', tr('추천'), 'casino'],
                ['settings', tr('설정'), 'settings'],
              ] as const
            ).map(([panel, label, icon]) => (
              <button
                key={panel}
                type="button"
                onClick={() => {
                  onOpenPanel(panel);
                  onCloseDrawer?.();
                }}
                className="w-full px-2.5 min-h-10 rounded-md flex items-center gap-2 bg-light-surface-container dark:bg-dark-surface-container font-body text-body-sm text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high transition-colors"
              >
                <span className="material-symbols-outlined text-[17px] text-light-on-surface-variant dark:text-dark-on-surface-variant" aria-hidden="true">
                  {icon}
                </span>
                {label}
              </button>
            ))}
          </nav>
        )}

        {activeSection === 'tasks' ? (
          <div key="sidebar-tasks" className="flex flex-col gap-gutter-md shrink-0 animate-view-enter">
            <section aria-label={tr('할 일 보기')} className="flex flex-col gap-1">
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
                  <span>{tr('전체 할 일')}</span>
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
                  <span>{tr('중요')}</span>
                </span>
                <span className="font-mono text-mono-sm tabular-nums opacity-85">
                  {taskSummary.starred}
                </span>
              </button>
            </section>

            <section aria-label={tr('할 일 목록')} className="pt-2 border-t border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-2">
              <h2 className="font-title text-title-sm text-light-on-surface dark:text-dark-on-surface px-1">
                {tr('목록 ({0})', taskLists.length)}
              </h2>
              <div className="flex flex-col gap-1.5">
                {taskLists.map((list) => {
                  const listTasks = tasks.filter((t) => t.listId === list.id);
                  const countedTasks = listTasks.filter((t) => !isArchived(t) || t.completed);
                  const done = countedTasks.filter((t) => t.completed).length;
                  const total = countedTasks.length;
                  const pct = total === 0 ? 0 : Math.round((done / total) * 100);
                  const active = activeListFilter === list.id;
                  const nextDue = listTasks
                    .filter((t) => !t.completed && t.dueDate && !isArchived(t))
                    .map((t) => t.dueDate as string)
                    .sort((a, b) => a.localeCompare(b))[0];
                  const nextTask = nextDue
                    ? listTasks.find((t) => !t.completed && t.dueDate === nextDue && !isArchived(t))
                    : undefined;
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
                      {nextDue && nextTask && !hideDDay && (() => {
                        const dday = getDDay(nextDue);
                        return (
                          <div className="flex items-center gap-1 min-w-0 font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                            <span
                              className={`inline-flex items-center rounded-full px-1.5 py-0.5 text-[0.6875rem] font-semibold shrink-0 ${ddayBadgeClass(
                                dday.tone
                              )}`}
                              title={dday.caption}
                            >
                              {dday.label}
                            </span>
                            <span className="truncate">{nextTask.title}</span>
                          </div>
                        );
                      })()}
                    </button>
                  );
                })}
              </div>
            </section>

            <article className="mt-auto p-gutter-md rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-gutter-sm">
              <header className="flex items-center gap-gutter-sm">
                <span
                  className="material-symbols-outlined material-symbols-filled text-[20px] text-light-tertiary dark:text-dark-tertiary"
                  aria-hidden="true"
                >
                  bolt
                </span>
                <h3 className="font-title text-title-sm text-light-on-surface dark:text-dark-on-surface">
                  {tr('남은 할 일 에너지')}
                </h3>
              </header>
              <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant text-pretty">
                {taskSummary.remainingCount === 0
                  ? tr('모든 할 일을 완료했습니다. 잠시 편히 쉬며 재충전하세요.')
                  : tr('남은 할 일 {0}개에 약 +{1} 스푼의 부하가 예상됩니다.', taskSummary.remainingCount, formatSpoonCount(taskSummary.remainingDrain))}
              </p>
            </article>
          </div>
        ) : (
          <div key="sidebar-calendar" className="flex flex-col gap-gutter-md shrink-0 animate-view-enter">
            <div className="pt-2 border-t border-light-outline-variant/60 dark:border-dark-outline-variant/60 flex flex-col gap-2.5 px-1">
              <div className="flex items-center justify-between gap-2">
                <span className="flex items-center gap-1.5 font-body text-body-sm text-light-on-surface dark:text-dark-on-surface">
                  <span className="w-2.5 h-2.5 rounded-sm bg-holiday-red shrink-0" aria-hidden="true" />
                  <span>{tr('공휴일 표시')}</span>
                </span>
                <SidebarSwitch checked={showHolidays} label={tr('공휴일 표시 전환')} onToggle={onToggleHolidays} />
              </div>
              {/* 아래 라벨 목록을 보이거나 숨기기만 해요. 숨겨도 달력에 보이는 일정은 그대로예요. */}
              <div className="flex items-center justify-between gap-2">
                <span className="flex items-center gap-1.5 font-body text-body-sm text-light-on-surface dark:text-dark-on-surface">
                  <span className="grid w-2.5 h-2.5 grid-cols-2 gap-px shrink-0" aria-hidden="true">
                    {categories.slice(0, 4).map((cal) => <span key={cal.id} className={`rounded-[1px] ${cal.swatchClass}`} />)}
                  </span>
                  <span>{tr('라벨 보기')}</span>
                </span>
                <SidebarSwitch checked={showCalendarList} label={tr('라벨 보기 전환')} onToggle={onToggleCalendarList} />
              </div>
            </div>

            {showCalendarList && <section
              aria-label={calendarScope === 'team' ? tr('팀 라벨') : tr('내 캘린더')}
              className="pt-gutter-sm border-t border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-1.5 shrink-0"
            >
              <div className="flex items-center justify-between px-1">
                <span className="font-label text-label-sm tracking-wider text-light-on-surface-variant dark:text-dark-on-surface-variant">
                  {calendarScope === 'team' ? tr('팀 라벨') : tr('내 캘린더')}
                </span>
                <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                  {tr('{0}개 활성', activeCalendarCount)}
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
            </section>}

            {calendarScope === 'team' && (onToggleMyEvents || onToggleTeamEvents) && (
              <section aria-label={tr('일정 구분')} className="pt-gutter-sm border-t border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-1.5 shrink-0">
                <div className="flex items-center justify-between px-1">
                  <span className="font-label text-label-sm tracking-wider text-light-on-surface-variant dark:text-dark-on-surface-variant">
                    {tr('일정 구분')}
                  </span>
                  <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                    {tr('{0}개', myEventCount + teamEventCount)}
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
                      {tr('나')}
                    </span>
                    <span className="font-body text-body-sm truncate">{tr('내 일정')}</span>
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
                    <span className="font-body text-body-sm truncate">{tr('팀원 일정')}</span>
                  </span>
                  <span className="flex items-center gap-2 shrink-0">
                    <span className="font-mono text-mono-sm tabular-nums opacity-80">{teamEventCount}</span>
                    <span className={`material-symbols-outlined text-[16px] ${showTeamEvents ? 'text-light-primary dark:text-dark-primary' : 'text-light-on-surface-variant/60'}`} aria-hidden="true">
                      {showTeamEvents ? 'check_box' : 'check_box_outline_blank'}
                    </span>
                  </span>
                </button>

                <p className="px-1 font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                  {tr('내 일정은 ‘나’ 표시로 구분돼요. 팀원 일정은 각자의 라벨 색으로 보여요.')}
                </p>
              </section>
            )}

            <section
              aria-label={calendarScope === 'team' ? tr('팀원 필터') : tr('멤버 필터')}
              className="pt-gutter-sm border-t border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-1.5 shrink-0"
            >
              <div className="flex items-center justify-between px-1">
                <span className="font-label text-label-sm tracking-wider text-light-on-surface-variant dark:text-dark-on-surface-variant">
                  {calendarScope === 'team' ? tr('팀원 필터') : tr('멤버 필터')}
                </span>
                <button
                  type="button"
                  onClick={onResetMembers}
                  className="font-label text-label-sm text-light-primary dark:text-dark-primary hover:underline"
                >
                  {tr('전체 보기')}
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
                          className={`inline-flex items-center justify-center w-7 h-7 rounded-full font-label text-label-sm shrink-0 ${member.badgeClass}`}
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
                    {tr('가상 멤버')}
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
                          className={`inline-flex items-center justify-center w-7 h-7 rounded-full shrink-0 ${member.badgeClass}`}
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
                {tr('{0}명 중 {1}명의 일정 표시 중', members.length, activeMemberCount)}
              </p>
            </section>

            <article className="mt-auto p-gutter-md rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-gutter-sm shrink-0">
              <header className="flex items-center gap-gutter-sm">
                <span
                  className="material-symbols-outlined material-symbols-filled text-[20px] text-light-tertiary dark:text-dark-tertiary"
                  aria-hidden="true"
                >
                  self_improvement
                </span>
                <h3 className="font-title text-title-sm text-light-on-surface dark:text-dark-on-surface">
                  {tr('부드러운 페이스')}
                </h3>
              </header>
              <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant text-pretty">
                {focusCountBeforeThu >= 3
                  ? tr('목요일 전까지 개인 집중 블록이 {0}개 있습니다. 조용히 숨 고를 시간을 남겨두세요.', focusCountBeforeThu)
                  : tr('이번 주 집중과 협업 리듬이 균형 잡혀 있습니다. 일정 사이 짧은 휴식을 챙겨보세요.')}
              </p>
              <footer className="pt-gutter-xs">
                <button
                  type="button"
                  disabled={walkAdded}
                  title={tr('{0} 오후 3:30 ~ 3:50 산책', formatMonthDay(selectedDate))}
                  onClick={() => {
                    onAddRecoveryTime();
                    onCloseDrawer?.();
                  }}
                  className="w-full disabled:opacity-60 disabled:cursor-default inline-flex items-center justify-center gap-gutter-xs px-gutter-md py-gutter-xs min-h-[34px] rounded-full bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft border border-light-outline-variant dark:border-dark-outline-variant hover:bg-light-tertiary dark:hover:bg-dark-tertiary hover:text-light-on-tertiary dark:hover:text-dark-on-tertiary transition-colors duration-state-change font-label text-label-md whitespace-nowrap"
                >
                  <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
                    spa
                  </span>
                  <span>{walkAdded ? tr('산책 추가됨') : tr('산책 일정 추가')}</span>
                </button>
              </footer>
            </article>
          </div>
        )}
      </div>
    </div>
  );
};
