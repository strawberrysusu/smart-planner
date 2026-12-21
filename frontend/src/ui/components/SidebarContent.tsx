// 이 파일 한눈에 보기: SidebarContent.tsx
// 달력이나 할 일 왼쪽의 메뉴 안쪽을 만들어요. 작은 화면의 메뉴 버튼을 눌러도 같은 파일이 쓰여요.
// 바깥쪽 메뉴를 접고 펼치는 일은 PlannerApp.tsx가 맡고, 여기는 그 안의 버튼과 미니 달력 등을 구성해요.
//
// [작은 달력으로 일정을 찾는 과정]
// ① 옆 메뉴에서 다음 달 화살표를 눌러요. shiftMiniMonth가 작은 달력의 기준 달만 바꿔요.
// ② 15일을 눌러요. onSelectDate에 '2026-12-15'처럼 날짜를 넘겨 부모가 큰 달력도 바꾸게 해요.
// ③ 그 달이 새로 필요하면 부모가 서버에서 한 달 치 자료를 다시 읽어요. 아래 컴포넌트에서는 날짜와 버튼만 처리해요.
// ④ 라벨을 껐다 켜 보세요. 아래의 onToggleCalendar → PlannerApp의 handleToggleCalendar → filteredEvents로 이어져요.
//
// 처음에는 return 아래에서 화면에 쓰인 '내 달력' 같은 글자를 찾고 가까운 onClick을 따라가 보세요.
// onClick={() => ...} 안의 함수는 화면을 그릴 때 준비했다가 실제 버튼을 눌렀을 때 실행해요.

import React, { useMemo } from 'react';
import { ddayBadgeClass, getDDay } from '../../dday';
import { VIEW_LABELS } from '../data/calendarViews';
import { CALENDAR_CATEGORIES, MEMBER_CONFIGS } from '../data/seedEvents';
import { type AppSection, type ViewMode, type CalendarCategory, type CalendarCategoryConfig, type CalendarEvent, type MemberConfig, type MemberId, type TaskItem, type TaskList } from '../types/calendar';
import { formatSpoonCount } from '../utils/calendarUtils';
import { MossPicture } from './MossPicture';
import { RoulettePicture } from './RoulettePicture';
import { ShelfPicture } from './ShelfPicture';
import { StorePicture } from './StorePicture';
import { isArchived } from '../utils/taskArchive';
import { MiniCalendar } from './MiniCalendar';
import { PentaskHomeButton } from './PentaskLogo';
import { tr } from '../../i18n';

interface SidebarOptionsProps {
  activeSection: AppSection;
  selectedDate: string;
  activeCalendars: Record<Exclude<CalendarCategory, 'holiday'>, boolean>;
  onToggleCalendar: (calId: Exclude<CalendarCategory, 'holiday'>) => void;
  activeMembers: Record<MemberId, boolean>;
  onToggleMember: (memberId: MemberId) => void;
  onResetMembers: () => void;
  tasks: TaskItem[];
  taskLists: TaskList[];
  activeListFilter: 'all' | 'starred' | string;
  onChangeListFilter: (filter: 'all' | 'starred' | string) => void;
  showHolidays: boolean;
  onToggleHolidays: () => void;
  showCalendarList?: boolean;
  onToggleCalendarList?: () => void;
  /** D-DAY 배지와 마감 임박 요약을 숨길지 (마감일 날짜 글자는 남겨요) */
  hideDDay?: boolean;
  // 이름 뒤 ?가 있으면 생략해도 돼요. 예를 들어 고정된 메뉴에는 덮어 쓴 메뉴를 닫을 onCloseDrawer가 필요 없어요.
  categories?: CalendarCategoryConfig[];
  members?: MemberConfig[];
  calendarScope?: 'personal' | 'team';
  /** 팀 달력: 내 일정 / 팀원 일정을 따로 켜고 끈다 */
  showMyEvents?: boolean;
  showTeamEvents?: boolean;
  myEventCount?: number;
  teamEventCount?: number;
  onToggleMyEvents?: () => void;
  onToggleTeamEvents?: () => void;
  onDone?: () => void;
}

interface SidebarContentProps extends SidebarOptionsProps {
  onHome: () => void;
  onSelectDate: (iso: string, lunar?: string) => void;
  events: CalendarEvent[];
  onSelectEvent: (event: CalendarEvent) => void;
  onCreateEvent: () => void;
  onCreateTask: () => void;
  onSelectTask: (task: TaskItem) => void;
  teamName?: string | null;
  onChangeScope?: (scope: 'personal' | 'team') => void;
  onOpenPanel?: (panel: 'team' | 'goals' | 'recommend' | 'kokedama' | 'shop' | 'showcase' | 'settings') => void;
  onCloseDrawer?: () => void;
  drawerCloseButton?: React.Ref<HTMLButtonElement>;
  mobileNavigation?: {
    viewMode: ViewMode;
    selectView: (view: ViewMode) => void;
    nickname: string;
    openProfile: () => void;
  };
  onSelectTasks?: () => void;
  isDrawer?: boolean;
}

function SwitchRow({ checked, label, onToggle, children }: { checked: boolean; label: string; onToggle?: () => void; children: React.ReactNode }) {
  return (
    <div className="planner-switch-row flex items-center justify-between gap-2">
      <span className="flex items-center gap-1.5 font-body text-body-sm text-light-on-surface dark:text-dark-on-surface">
        {children}
        {label}
      </span>
      <button
        type="button"
        role="switch"
        aria-checked={checked}
        aria-label={label}
        onClick={onToggle}
        className={`inline-flex h-5 w-10 shrink-0 items-center rounded-full p-0.5 transition-colors duration-200 active:scale-95 cursor-pointer ${
          checked
            ? 'bg-light-primary-container dark:bg-dark-primary-container'
            : 'bg-light-surface-container-highest dark:bg-dark-surface-container-highest'
        }`}
      >
        <span className={`h-4 w-4 rounded-full transition-transform duration-200 bg-white ${checked ? 'translate-x-5' : ''}`} />
      </button>
    </div>
  );
}

export const SidebarContent: React.FC<SidebarContentProps> = (props) => {
  const {
    activeSection, selectedDate, showHolidays, calendarScope = 'personal',
    onHome,
    onSelectDate,
    onCreateEvent,
    onCreateTask,
    teamName = null,
    onChangeScope,
    onOpenPanel,
    onCloseDrawer,
    drawerCloseButton,
    mobileNavigation,
    onSelectTasks,
    isDrawer = false,
  } = props;
  const selectCalendar = (scope: 'personal' | 'team') => {
    onChangeScope?.(scope);
    onCloseDrawer?.();
  };
  // 글자를 자르지 않도록 한 열을 유지하고 데스크톱에서는 세로 여백만 줄인다.
  const desktopRow = isDrawer ? '' : 'md:min-h-9 md:gap-3 md:px-3';
  const moreButton = `w-full flex items-center min-h-12 gap-5 rounded-full px-4 text-left text-base font-body text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high transition-colors ${desktopRow}`;
  const moreSymbol = 'material-symbols-outlined text-[22px] text-light-on-surface-variant dark:text-dark-on-surface-variant';
  const moreLabel = 'min-w-0';

  return (
    <div className="planner-sidebar-content flex flex-col gap-gutter-md h-full min-h-0">
      {/* 좁은 화면을 덮어 펼친 메뉴(isDrawer)에서만 로고와 닫기 단추를 넣어요. */}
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

      {(!mobileNavigation || activeSection === 'tasks') && (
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
      )}

      {!mobileNavigation && activeSection === 'calendar' && (
        <MiniCalendar selectedDate={selectedDate} showHolidays={showHolidays}
          onSelectDate={(date, lunar) => { onSelectDate(date, lunar); onCloseDrawer?.(); }} />
      )}

      {mobileNavigation && (
        <nav aria-label={tr('캘린더 보기 방식')} className="md:hidden shrink-0 border-b border-light-outline-variant dark:border-dark-outline-variant pb-2">
          {(['schedule', 'day', '2day', '3day', 'week', 'month'] as const).map(mode => {
            const selected = activeSection === 'calendar' && mobileNavigation.viewMode === mode;
            const { label, icon } = VIEW_LABELS[mode];
            return (
              <button key={mode} type="button" aria-pressed={selected}
                onClick={() => {
                  mobileNavigation.selectView(mode);
                  onCloseDrawer?.();
                }}
                className={`flex w-full min-h-12 items-center gap-5 rounded-full px-4 text-left text-base transition-colors ${
                  selected
                    ? 'bg-light-primary-soft dark:bg-dark-primary-soft text-light-on-primary-soft dark:text-dark-on-primary-soft font-semibold'
                    : 'hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                }`}>
                <span aria-hidden="true" className={`material-symbols-outlined text-[22px] ${mode === '2day' ? 'rotate-90' : ''}`}>{icon}</span>
                {tr(label)}
              </button>
            );
          })}
        </nav>
      )}

      {mobileNavigation && (
        <button type="button" aria-label={tr('설정 및 프로필')} onClick={mobileNavigation.openProfile}
          className="flex min-h-12 shrink-0 items-center gap-4 px-3 rounded-full hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high">
          <span className="grid size-9 shrink-0 place-items-center rounded-full bg-light-primary dark:bg-dark-primary text-light-on-primary dark:text-dark-on-primary">
            {mobileNavigation.nickname.slice(0, 1) || tr('나')}
          </span>
          <span className="truncate font-semibold">{mobileNavigation.nickname}</span>
        </button>
      )}

      <div role="group" aria-label={tr('캘린더')} className="flex flex-col shrink-0 border-b border-light-outline-variant dark:border-dark-outline-variant pb-2">
        {([
          ['personal', 'person', tr('내 달력')],
          ['team', 'group', tr('팀 달력')],
        ] as const).map(([scope, icon, label]) => {
          const selected = calendarScope === scope;
          return (
            <button key={scope} type="button" aria-pressed={selected} onClick={() => selectCalendar(scope)}
              className={`flex min-h-12 items-center gap-5 rounded-full px-4 py-1 text-left text-base transition-colors ${
                selected
                  ? 'bg-light-primary-soft dark:bg-dark-primary-soft text-light-on-primary-soft dark:text-dark-on-primary-soft font-semibold'
                  : 'hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
              } ${desktopRow}`}>
              <span aria-hidden="true" className="material-symbols-outlined text-[22px]">{icon}</span>
              <span className="min-w-0 flex-1">
                {label}
                {scope === 'team' && teamName && (
                  <span className="block truncate text-body-sm font-normal text-light-on-surface-variant dark:text-dark-on-surface-variant">{teamName}</span>
                )}
              </span>
              {selected && <span aria-hidden="true" className="material-symbols-outlined text-[20px]">check</span>}
            </button>
          );
        })}
      </div>

      <div key={activeSection} className="planner-sidebar-scroll flex-1 min-h-0 overflow-y-auto flex flex-col gap-gutter-md pr-0.5">
        {onOpenPanel && (
          <nav aria-label={tr('더 보기')} className={`grid grid-cols-1 shrink-0 ${isDrawer ? 'gap-1' : 'gap-1 md:gap-0.5'}`}>
            {onSelectTasks && (
              <button type="button" aria-pressed={activeSection === 'tasks'}
                className={`flex min-h-12 items-center gap-5 rounded-full px-4 text-base hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high aria-pressed:bg-light-primary-soft dark:aria-pressed:bg-dark-primary-soft ${desktopRow}`}
                onClick={() => { onSelectTasks(); onCloseDrawer?.(); }}>
                <span className="material-symbols-outlined text-[22px]" aria-hidden="true">task_alt</span>
                {tr('할 일')}
              </button>
            )}
            <button type="button" aria-label={tr('이끼풀')} onClick={() => { onOpenPanel('kokedama'); onCloseDrawer?.(); }} className={moreButton}>
              <MossPicture className="size-[22px] shrink-0" />
              <span className={moreLabel}>{tr('이끼풀')}</span>
            </button>
            <button type="button" aria-label={tr('상점')} onClick={() => { onOpenPanel('shop'); onCloseDrawer?.(); }} className={moreButton}>
              <StorePicture className="size-[22px] shrink-0" />
              <span className={moreLabel}>{tr('상점')}</span>
            </button>
            <button type="button" aria-label={tr('진열장')} onClick={() => { onOpenPanel('showcase'); onCloseDrawer?.(); }} className={moreButton}>
              <ShelfPicture className="size-[22px] shrink-0" />
              <span className={moreLabel}>{tr('진열장')}</span>
            </button>
            {(
              [
                ['goals', tr('목표'), 'flag'],
                ['team', tr('팀 관리'), 'group_add'],
                ['recommend', tr('추천'), ''],
              ] as const
            ).map(([panel, label, icon]) => (
              <button key={panel} type="button" onClick={() => { onOpenPanel(panel); onCloseDrawer?.(); }} className={moreButton}>
                {panel === 'recommend'
                  ? <RoulettePicture className="size-[22px] shrink-0" />
                  : <span className={moreSymbol} aria-hidden="true">{icon}</span>}
                <span className={moreLabel}>{label}</span>
              </button>
            ))}
            <button type="button" onClick={() => { onOpenPanel('settings'); onCloseDrawer?.(); }} className={moreButton}>
              <span className={moreSymbol} aria-hidden="true">settings</span>
              <span className={moreLabel}>{tr('설정')}</span>
            </button>
          </nav>
        )}

        {!mobileNavigation && <SidebarOptions {...props} onDone={onCloseDrawer} />}
      </div>
    </div>
  );
};

export function SidebarOptions({
  activeSection,
  activeCalendars,
  onToggleCalendar,
  activeMembers,
  onToggleMember,
  onResetMembers,
  tasks,
  taskLists,
  activeListFilter,
  onChangeListFilter,
  showHolidays,
  onToggleHolidays,
  showCalendarList = true,
  onToggleCalendarList,
  hideDDay = false,
  categories = CALENDAR_CATEGORIES,
  members = MEMBER_CONFIGS,
  calendarScope = 'personal',
  showMyEvents = true,
  showTeamEvents = true,
  myEventCount = 0,
  teamEventCount = 0,
  onToggleMyEvents,
  onToggleTeamEvents,
  onDone,
}: SidebarOptionsProps) {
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

  const renderMemberButton = (member: MemberConfig) => {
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
          {member.isVirtual ? (
            <span className={`inline-flex items-center justify-center w-7 h-7 rounded-full shrink-0 ${member.badgeClass}`}>
              <span className="material-symbols-outlined text-[14px]" aria-hidden="true">
                {member.icon}
              </span>
            </span>
          ) : (
            <span className={`inline-flex items-center justify-center w-7 h-7 rounded-full font-label text-label-sm shrink-0 ${member.badgeClass}`}>
              {member.avatarText}
            </span>
          )}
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
  };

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

  return (
    <>
        {activeSection === 'tasks' ? (
          <div key="sidebar-tasks" className="planner-options flex flex-col gap-gutter-md shrink-0 animate-view-enter">
            <section aria-label={tr('할 일 보기')} className="flex flex-col gap-1">
              <button
                type="button"
                onClick={() => {
                  onChangeListFilter('all');
                  onDone?.();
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
                  onDone?.();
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

            {/* 목록마다 한 줄씩 만들어요. 할 일의 listId가 목록의 id와 같은 항목만 해당 목록에 들어가요. */}
            <section aria-label={tr('할 일 목록')} className="pt-2 border-t border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-2">
              <h2 className="font-title text-title-sm text-light-on-surface dark:text-dark-on-surface px-1">
                {tr('목록 ({0})', taskLists.length)}
              </h2>
              <div className="flex flex-col gap-1.5">
                {taskLists.map((list) => {
                  const listTasks = tasks.filter((t) => t.listId === list.id);
                  // 진행률에는 보관한 '지난 마감'을 빼고, 다 한 일은 보관했어도 넣어요.
                  const countedTasks = listTasks.filter((t) => !isArchived(t) || t.completed);
                  const done = countedTasks.filter((t) => t.completed).length;
                  const total = countedTasks.length;
                  // 3개 중 2개 완료라면 2 ÷ 3 × 100을 반올림해 67%예요. 0개라면 나눗셈을 시도하지 않고 0%로 둬요.
                  const pct = total === 0 ? 0 : Math.round((done / total) * 100);
                  const active = activeListFilter === list.id;
                  // 이 목록에서 가장 가까운 마감일과 그 할 일. 보관한 일은 빼고, 마감이 없으면 undefined예요.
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
                        onDone?.();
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

            {/* 위에서 구한 전체 통계를 재사용해요. 끝낸 것과 남은 것을 나누고 남은 일의 양수 스푼만 더했어요. */}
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
                  : tr('남은 할 일 {0}개에 약 +{1} 이슬의 부하가 예상됩니다.', taskSummary.remainingCount, formatSpoonCount(taskSummary.remainingDrain))}
              </p>
            </article>
          </div>
        ) : (
          <div key="sidebar-calendar" className="planner-options flex flex-col gap-gutter-md shrink-0 animate-view-enter">
            <div className="pt-2 border-t border-light-outline-variant/60 dark:border-dark-outline-variant/60 flex flex-col gap-2.5 px-1">
              <SwitchRow checked={showHolidays} label={tr('공휴일 표시')} onToggle={onToggleHolidays}>
                <span className="w-2.5 h-2.5 rounded-sm bg-holiday-red shrink-0" />
              </SwitchRow>
              {/* 목록을 접어도 달력의 일정 필터는 바뀌지 않는다. */}
              <SwitchRow checked={showCalendarList} label={tr('라벨 보기')} onToggle={onToggleCalendarList}>
                <span className="grid w-2.5 h-2.5 grid-cols-2 gap-px shrink-0">
                  {categories.slice(0, 4).map((cal) => <span key={cal.id} className={cal.swatchClass} />)}
                </span>
              </SwitchRow>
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

            {calendarScope === 'team' && (
              <section
                aria-label={tr('팀원 필터')}
                className="pt-gutter-sm border-t border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-1.5 shrink-0"
              >
                <div className="flex items-center justify-between px-1">
                  <span className="font-label text-label-sm tracking-wider text-light-on-surface-variant dark:text-dark-on-surface-variant">
                    {tr('팀원 필터')}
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
                  {humanMembers.map(renderMemberButton)}

                  {virtualMembers.length > 0 && (
                    <span className="font-label text-label-sm tracking-wider text-light-on-surface-variant/80 dark:text-dark-on-surface-variant/80 px-1 pt-1">
                      {tr('가상 멤버')}
                    </span>
                  )}

                  {virtualMembers.map(renderMemberButton)}
                </div>

                <p className="px-1 font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                  {tr('{0}명 중 {1}명의 일정 표시 중', members.length, activeMemberCount)}
                </p>
              </section>
            )}
          </div>
        )}
    </>
  );
}
