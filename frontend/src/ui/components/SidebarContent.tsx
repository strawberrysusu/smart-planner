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

// 이 화면에 부모가 건네는 값과 함수를 props라고 해요. 앞부분은 날짜·라벨·팀원, 중간은 할 일, 뒷부분은 메뉴와 연결하는 동작이에요.
// Record는 번호를 열쇠로 값을 찾는 표예요. 예를 들어 activeMembers['3']이 true면 3번 팀원을 표시해요.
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
  /** D-DAY 배지와 마감 임박 요약을 숨길지 (마감일 날짜 글자는 남겨요) */
  hideDDay?: boolean;
  // 이름 뒤 ?가 있으면 생략해도 돼요. 예를 들어 고정된 메뉴에는 덮어 쓴 메뉴를 닫을 onCloseDrawer가 필요 없어요.
  categories?: CalendarCategoryConfig[];
  members?: MemberConfig[];
  calendarScope?: 'personal' | 'team';
  teamName?: string | null;
  onChangeScope?: (scope: 'personal' | 'team') => void;
  onOpenPanel?: (panel: 'team' | 'goals' | 'recommend' | 'kokedama' | 'shop' | 'settings') => void;
  /** 팀 달력: 내 일정 / 팀원 일정을 따로 켜고 끈다 */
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

// 부모에게서 받은 묶음 중 이 화면이 사용할 이름을 중괄호로 꺼내요. categories와 members를 생략하면 예시 목록이 기본값이에요.
// 현재 PlannerApp은 서버에서 읽어 가공한 목록을 전달해요. 빈 배열을 전달하면 예시로 자동 교체되지 않아요.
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
  // 화살표로 다른 달을 볼 때만 어느 선택일에서 출발했는지(from)와 보고 있는 달(anchor)을 기억해요.
  // 큰 달력의 선택일이 바뀌면 미리 보기를 끝내요. 그 뒤 원래 날짜로 돌아와도 예전 달이 튀어나오지 않아요.
  const [preview, setPreview] = useState<{ from: string; anchor: string } | null>(null);
  if (preview && preview.from !== selectedDate) setPreview(null);
  const miniMonthAnchor = preview?.anchor ?? selectedDate;

  // useMemo는 대괄호에 적은 값들이 같으면 직전 계산을 재사용할 수 있게 해요.
  // filter로 표시가 켜진 라벨만 남기고 length로 개수를 세요. 표에 옛 라벨 번호가 남아도 현재 라벨 목록만 확인해요.
  const activeCalendarCount = useMemo(
    () => categories.filter((c) => activeCalendars[c.id]).length,
    [activeCalendars, categories]
  );

  // 팀원도 같은 방법으로 현재 목록에서 표시할 인원만 세요. '전체 보기'를 누르면 부모가 모두 켜요.
  const activeMemberCount = useMemo(
    () => members.filter((m) => activeMembers[m.id]).length,
    [activeMembers, members]
  );

  // !는 참과 거짓을 뒤집어요. isVirtual이 켜진 회의실 같은 예시 항목은 실제 사람과 따로 보여 줄 수 있어요.
  const humanMembers = useMemo(() => members.filter((m) => !m.isVirtual), [members]);
  const virtualMembers = useMemo(() => members.filter((m) => m.isVirtual), [members]);

  // 왼쪽의 할 일 통계는 전체 할 일을 대상으로 해요. 별표 개수는 별이 있으면서 아직 끝내지 않은 일만 세요.
  // 예를 들어 미완료 할 일의 스푼이 2, 3, -1이면 양수끼리 더해 남은 소모는 5예요. reduce는 0부터 하나씩 더하는 함수예요.
  // 할 일 통계는 보관함으로 옮긴 '지난 마감'을 빼고 셉니다. 다 한 일은 보관했어도 완료 수에 넣어요.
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

  // getMonth는 1월을 0으로 세요. 칸을 만드는 규칙은 큰 달력과 같은 getMonthGridDates를 써요.
  // Set은 같은 값을 중복 없이 담아요. 아래에서 has로 이 날짜가 선택한 주의 일곱 날짜 안에 있는지 확인해요.
  const weekStartsOn = preferences.weekStartsOn;
  const anchorDate = parseIsoDate(miniMonthAnchor);
  const miniYear = anchorDate.getFullYear();
  const miniMonth = anchorDate.getMonth();
  const monthCells = getMonthGridDates(miniYear, miniMonth, weekStartsOn);
  const activeWeekSet = new Set(getWeekDates(selectedDate, weekStartsOn));

  // delta에 -1 또는 1을 넣어 앞뒤 한 달을 움직여요. 옮길 달의 1일을 만들면 31일이 없는 달도 안전하게 갈 수 있어요.
  // 12월 다음 달이면 Date가 연도까지 바꿔요. padStart로 '1'을 '01'로 맞춘 다음 '2027-01-01' 같은 글자로 만들어요.
  const shiftMiniMonth = (delta: number) => {
    const d = new Date(miniYear, miniMonth + delta, 1);
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, '0');
    setPreview({ from: selectedDate, anchor: `${y}-${m}-01` });
  };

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

      {/* 어느 탭인지 보고 할 일 또는 일정 추가 창을 열어요. onCloseDrawer?.()는 닫기 함수가 있을 때에만 실행해요. */}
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
            {/* 일요일이 0, 토요일이 6이에요. 고른 시작 요일부터 요일 이름을 그리면서 실제 요일 번호로 주말 색을 정해요. */}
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
              // 선택일·오늘·선택한 주·휴일을 각각 판별해요. 예를 들어 오늘이 일요일이면서 선택일인 경우도 있어요.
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

              // idx를 7로 나눈 나머지로 그 주의 몇 번째 칸인지 찾아요. 선택한 주의 맨 왼쪽과 오른쪽 끝만 둥글게 해요.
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

      {/* 개인 / 팀 달력 전환 */}
      <div className="flex flex-col gap-1 shrink-0">
        <div className="grid grid-cols-2 p-0.5 rounded-full bg-light-surface-container dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant">
          {/* 개인·팀이 바뀌면 부모가 조회할 주소를 고르게 돼요. aria-pressed는 어떤 버튼이 눌려 있는지 화면 읽기 도구에 알려 줘요. */}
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
                ['kokedama', tr('이끼풀'), 'potted_plant'],
                ['shop', tr('상점'), 'storefront'],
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
            {/* '전체 할 일'은 all, '중요'는 starred를 부모에게 알려요. 이 값은 TasksView가 표시할 일을 거르는 데도 쓰여요. */}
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
                  : tr('남은 할 일 {0}개에 약 +{1} 스푼의 부하가 예상됩니다.', taskSummary.remainingCount, formatSpoonCount(taskSummary.remainingDrain))}
              </p>
            </article>
          </div>
        ) : (
          <div key="sidebar-calendar" className="flex flex-col gap-gutter-md shrink-0 animate-view-enter">
            {/* 공휴일 이름과 표시를 켜고 꺼요. 주말 자체는 꺼도 빨간색이에요. 날짜 판단은 holidayStore.ts에서 해요. */}
            <div className="pt-2 border-t border-light-outline-variant/60 dark:border-dark-outline-variant/60 flex items-center justify-between gap-2 px-1">
              <span className="flex items-center gap-1.5 font-body text-body-sm text-light-on-surface dark:text-dark-on-surface">
                <span className="w-2.5 h-2.5 rounded-sm bg-holiday-red shrink-0" aria-hidden="true" />
                <span>{tr('공휴일 표시')}</span>
              </span>
              <button
                type="button"
                role="switch"
                aria-checked={showHolidays}
                aria-label={tr('공휴일 표시 전환')}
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

            {/* 개인·팀 보기에서 현재 받은 라벨 목록을 그려요. 버튼은 라벨의 표시 여부를 바꿔요. 저장된 라벨을 지우지는 않아요. */}
            <section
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
            </section>

            {/* 팀 달력: 내 일정 / 팀원 일정 켜고 끄기 */}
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

            {/* 팀원별로 표시 여부를 고를 수 있어요. '전체 보기'와 이름 하나를 누르는 동작은 서로 다른 함수로 연결돼요. */}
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

                {/* 가상 항목이 한 건 이상 있을 때만 소제목도 붙여요. 실제 팀원 목록에 없으면 이 부분은 비어 있어요. */}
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

            {/* PlannerApp이 일요일부터 수요일까지 걸친 집중 일정 수를 보내요. 3건 이상이면 쉬는 시간을 권하는 문구를 보여 줘요.
                버튼은 부모에게 선택한 날의 산책 추가를 요청해요. 성공 여부와 저장 뒤 목록 갱신도 부모가 처리해요. */}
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
