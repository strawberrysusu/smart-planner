import React, { useMemo, useState } from 'react';
import { useSeoulToday } from './useSeoulClock';
import { ddayBadgeClass, ddayBarClass, getDDay } from '../../dday';
import { type TaskItem, type TaskList } from '../types/calendar';
import { formatMonthDay, formatSignedSpoons, formatSpoonCount } from '../utils/calendarUtils';
import { activeTasks as activeOnly, archivedTasks, completedOn, countedForProgress, isArchived } from '../utils/taskArchive';
import { tr } from '../../i18n';
import { sortTasks, type TaskSort } from '../utils/taskSort';
import { TaskSortMenu } from './TaskSortMenu';
import ShareToggle, { ShareWithTeams } from './ShareToggle';
import type { TeamBrief } from '../../types';
import { getCurrentUserId } from '../../api';
import { confirmDialog } from '../confirmDialog';
import { confirmTaskDelete } from '../confirmTaskDelete';

interface TasksViewProps {
  taskLists: TaskList[];
  tasks: TaskItem[];
  activeListFilter: 'all' | 'starred' | string;
  onChangeListFilter: (filter: 'all' | 'starred' | string) => void;
  onToggleTask: (taskId: string) => void;
  onToggleStar: (taskId: string) => void;
  onToggleSubtask: (taskId: string, subtaskId: string) => void;
  onQuickAddTask: (listId: string, title: string) => Promise<boolean>;
  onOpenCreateTask: (listId: string, title?: string) => void;
  onEditTask: (task: TaskItem) => void;
  onDeleteTask: (taskId: string) => void;
  onRestoreTask: (task: TaskItem) => void;
  onCreateList?: (title: string, color: TaskList['color']) => void;
  onDeleteList: (listId: string, shownTasks: number) => void;
  onToggleListShared?: (listId: string, shared: boolean, teamIds?: number[], many?: boolean) => void;
  teams?: TeamBrief[];
  hideDDay: boolean;
  onToggleHideDDay: () => void;
  orders?: Record<string, TaskSort>;
  onChangeOrder: (listId: string, order: TaskSort) => void;
  hideCompleted: boolean;
  onToggleHideCompleted: () => void;
}

function ListShare({ list, teams = [], compact, onShare }: {
  list: TaskList;
  teams?: TeamBrief[];
  compact?: boolean;
  onShare: NonNullable<TasksViewProps['onToggleListShared']>;
}) {
  if (teams.length > 1) {
    return <ShareWithTeams compact={compact} teams={teams} teamIds={list.teamIds ?? []}
      onChange={(teamIds) => onShare(list.id, teamIds.length > 0, teamIds, true)} />;
  }
  return <ShareToggle compact={compact} checked={Boolean(list.shared)}
    onChange={(shared) => onShare(list.id, shared, shared && teams.length === 1 ? [teams[0].id] : undefined)} />;
}

export const TasksView: React.FC<TasksViewProps> = ({
  taskLists,
  tasks,
  activeListFilter,
  onChangeListFilter,
  onToggleTask,
  onToggleStar,
  onToggleSubtask,
  onQuickAddTask,
  onOpenCreateTask,
  onEditTask,
  onDeleteTask,
  onRestoreTask,
  onCreateList,
  onDeleteList,
  onToggleListShared,
  teams,
  hideDDay,
  onToggleHideDDay,
  orders,
  onChangeOrder,
  hideCompleted,
  onToggleHideCompleted,
}) => {
  const today = useSeoulToday();
  const [quickInputs, setQuickInputs] = useState<Record<string, string>>({});
  const [quickState, setQuickState] = useState<Record<string, 'saving' | 'failed' | undefined>>({});
  const [quickAddOpen, setQuickAddOpen] = useState<Record<string, boolean>>({});
  const [expandedSubtasks, setExpandedSubtasks] = useState<Record<string, boolean>>({});
  const [completedOpen, setCompletedOpen] = useState<Record<string, boolean>>({});
  const [archiveOpen, setArchiveOpen] = useState<boolean>(false);
  const [leavingIds, setLeavingIds] = useState<Record<string, boolean>>({});

  const [newListOpen, setNewListOpen] = useState<boolean>(false);
  const [newListTitle, setNewListTitle] = useState<string>('');
  const [newListColor, setNewListColor] = useState<TaskList['color']>('primary');

  const selectedList = activeListFilter !== 'all' && activeListFilter !== 'starred'
    ? taskLists.find((list) => list.id === activeListFilter)
    : undefined;

  const displayedLists = useMemo(() => {
    if (activeListFilter === 'all') {
      return taskLists;
    }
    if (activeListFilter === 'starred') {
      return taskLists.filter((l) => tasks.some((t) => t.listId === l.id && t.starred && !isArchived(t)));
    }
    return taskLists.filter((l) => l.id === activeListFilter);
  }, [taskLists, tasks, activeListFilter]);

  const scopedTasks = useMemo(() => {
    return tasks.filter((t) => {
      if (activeListFilter === 'starred') return t.starred;
      if (activeListFilter !== 'all') return t.listId === activeListFilter;
      return true;
    });
  }, [tasks, activeListFilter]);

  const scopedActive = useMemo(() => activeOnly(scopedTasks), [scopedTasks]);
  const scopedArchived = useMemo(() => archivedTasks(scopedTasks), [scopedTasks]);
  const scopedForStats = useMemo(() => countedForProgress(scopedTasks), [scopedTasks]);

  const overallStats = useMemo(() => {
    const total = scopedForStats.length;
    const done = scopedForStats.filter((t) => t.completed).length;
    const percent = total === 0 ? 0 : Math.round((done / total) * 100);
    const remainingDrain = scopedActive
      .filter((t) => !t.completed && t.spoons > 0)
      .reduce((acc, t) => acc + t.spoons, 0);
    return { total, done, percent, remainingDrain };
  }, [scopedForStats, scopedActive]);

  const deadlineSummary = useMemo(() => {
    let overdue = 0;
    let dueToday = 0;
    let soon = 0;
    for (const task of scopedActive) {
      if (task.completed || !task.dueDate) continue;
      const { tone } = getDDay(task.dueDate, today);
      if (tone === 'overdue') overdue += 1;
      else if (tone === 'today') dueToday += 1;
      else if (tone === 'soon') soon += 1;
    }
    return { overdue, today: dueToday, soon };
  }, [scopedActive, today]);

  const handleCompleteClick = (task: TaskItem) => {
    if (task.completed) {
      onToggleTask(task.id);
      return;
    }
    setLeavingIds((prev) => ({ ...prev, [task.id]: true }));
    window.setTimeout(() => {
      onToggleTask(task.id);
      setLeavingIds((prev) => {
        const next = { ...prev };
        delete next[task.id];
        return next;
      });
    }, 220);
  };

  const handleQuickSubmit = async (listId: string) => {
    const val = (quickInputs[listId] || '').trim();
    if (!val || quickState[listId] === 'saving') return;
    setQuickState((prev) => ({ ...prev, [listId]: 'saving' }));
    const saved = await onQuickAddTask(listId, val).catch(() => false);
    setQuickState((prev) => ({ ...prev, [listId]: saved ? undefined : 'failed' }));
    if (!saved) return;
    setQuickInputs((prev) => ({ ...prev, [listId]: '' }));
    setQuickAddOpen((prev) => ({ ...prev, [listId]: false }));
  };

  // 할 일과 목록은 휴지통이 없어 지우면 되돌릴 수 없다.
  const askDeleteTask = async (task: TaskItem) => {
    const owner = getCurrentUserId();
    if (await confirmTaskDelete(task.title) && owner === getCurrentUserId()) onDeleteTask(task.id);
  };
  const askDeleteList = async (list: TaskList) => {
    const owner = getCurrentUserId();
    const count = tasks.filter((t) => t.listId === list.id).length;
    const confirmed = await confirmDialog({
      message: count === 0 ? tr('‘{0}’ 목록을 지울까요?', list.title)
        : tr('‘{0}’ 목록을 지울까요?\n보관한 것까지 할 일 {1}개도 함께 지워지고 되돌릴 수 없어요.', list.title, count),
      confirmLabel: tr('삭제'),
      cancelLabel: tr('취소'),
      danger: true,
    });
    if (confirmed && owner === getCurrentUserId()) onDeleteList(list.id, count);
  };

  const handleCreateListSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = newListTitle.trim();
    if (!trimmed || !onCreateList) return;
    onCreateList(trimmed, newListColor);
    setNewListTitle('');
    setNewListColor('primary');
    setNewListOpen(false);
  };

  const getProgressBarClass = (color: TaskList['color'], percent: number) => {
    if (percent === 100) {
      return 'bg-gradient-to-r from-[#529E81] to-[#006C47] dark:from-[#6DB89C] dark:to-[#9AD3BD]';
    }
    if (color === 'secondary') {
      return 'bg-gradient-to-r from-[#9E7B43] to-[#6E5329] dark:from-[#E5C694] dark:to-[#D9B77E]';
    }
    if (color === 'tertiary') {
      return 'bg-gradient-to-r from-[#529E81] to-[#006C47] dark:from-[#6DB89C] dark:to-[#9AD3BD]';
    }
    return 'bg-gradient-to-r from-[#4B81A3] to-[#2B5B78] dark:from-[#6E9EBA] dark:to-[#8AB8D4]';
  };

  return (
    <div className="flex-1 flex flex-col min-w-0 min-h-0 bg-light-surface-container-lowest dark:bg-dark-surface-container-lowest">
      <div className="px-4 md:px-6 py-4 border-b border-light-outline-variant dark:border-dark-outline-variant bg-light-surface dark:bg-dark-surface flex flex-col gap-3 shrink-0">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex [:root[data-text-size=xlarge]_&]:flex-wrap items-center gap-x-3 gap-y-1 min-w-0">
            <div className="flex items-center gap-3 min-w-0">
            {activeListFilter !== 'all' && (
              <button
                type="button"
                onClick={() => onChangeListFilter('all')}
                aria-label={tr('돌아가기')}
                title={tr('돌아가기')} aria-description={tr('전체 할 일')}
                className="w-8 h-8 rounded-full flex items-center justify-center text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high transition-colors shrink-0"
              >
                <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                  arrow_back
                </span>
              </button>
            )}
            <h2 className="font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface whitespace-nowrap truncate">
              {activeListFilter === 'all'
                ? tr('전체 할 일')
                : activeListFilter === 'starred'
                  ? tr('중요')
                  : taskLists.find((l) => l.id === activeListFilter)?.title ?? tr('할 일 목록')}
            </h2>
            </div>
            <span className="font-mono text-mono-md text-light-tertiary dark:text-dark-tertiary tabular-nums whitespace-nowrap">
              {tr('{0} / {1} 완료 ({2}%)', overallStats.done, overallStats.total, overallStats.percent)}
            </span>
          </div>

          <div className="flex flex-wrap items-center gap-2 min-w-0 max-[34rem]:grid max-[34rem]:grid-cols-2 max-[34rem]:w-full max-[34rem]:[&>button]:justify-center max-[34rem]:[&>button]:whitespace-normal max-[34rem]:[&>button]:px-1">
            {selectedList && onToggleListShared && (
              <ListShare list={selectedList} teams={teams} onShare={onToggleListShared} />
            )}
            <button
              type="button"
              onClick={onToggleHideDDay}
              aria-pressed={hideDDay}
              title={hideDDay ? tr('D-DAY 표시') : tr('D-DAY 숨기기')}
              className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full font-label text-label-sm whitespace-nowrap transition-colors shrink-0 ${
                hideDDay
                  ? 'bg-light-surface-container-high dark:bg-dark-surface-container-high text-light-on-surface dark:text-dark-on-surface'
                  : 'text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high hover:text-light-on-surface dark:hover:text-dark-on-surface'
              }`}
            >
              <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
                {hideDDay ? 'visibility_off' : 'calendar_month'}
              </span>
              <span>{hideDDay ? tr('D-DAY 숨김') : tr('D-DAY 숨기기')}</span>
            </button>

            <button
              type="button"
              onClick={onToggleHideCompleted}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high hover:text-light-on-surface dark:hover:text-dark-on-surface font-label text-label-sm whitespace-nowrap transition-colors shrink-0"
            >
              <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
                {hideCompleted ? 'visibility' : 'visibility_off'}
              </span>
              <span>{hideCompleted ? tr('완료 항목 표시') : tr('완료 항목 숨기기')}</span>
            </button>

            <button
              type="button"
              onClick={() => setArchiveOpen((prev) => !prev)}
              aria-pressed={archiveOpen}
              className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full font-label text-label-sm whitespace-nowrap transition-colors shrink-0 ${
                archiveOpen
                  ? 'bg-light-surface-container-high dark:bg-dark-surface-container-high text-light-on-surface dark:text-dark-on-surface'
                  : 'text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high hover:text-light-on-surface dark:hover:text-dark-on-surface'
              }`}
            >
              <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
                inventory_2
              </span>
              <span>{tr('보관함')}</span>
              <span className="font-mono tabular-nums opacity-80">{scopedArchived.length}</span>
            </button>

            <button
              type="button"
              disabled={!onCreateList}
              onClick={() => setNewListOpen(true)}
              className="disabled:opacity-50 inline-flex items-center gap-1 px-3 py-1.5 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-sm hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover whitespace-nowrap transition-colors shrink-0"
            >
              <span className="material-symbols-outlined text-[15px]" aria-hidden="true">
                playlist_add
              </span>
              <span>{tr('새 목록')}</span>
            </button>
          </div>
        </div>

        <div className="flex items-center gap-3">
          <div
            role="progressbar"
            aria-valuenow={overallStats.percent}
            aria-valuemin={0}
            aria-valuemax={100}
            aria-label={tr('전체 할 일 달성률')}
            className="flex-1 h-2.5 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high overflow-hidden"
          >
            <div
              className="h-full rounded-full bg-gradient-to-r from-[#529E81] via-[#2B5B78] to-[#181A1A] dark:from-[#6DB89C] dark:via-[#8AB8D4] dark:to-[#F2F2F2] transition-all duration-300 ease-[cubic-bezier(0.2,0,0,1)]"
              style={{ width: `${overallStats.percent}%` }}
            />
          </div>
          <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums whitespace-nowrap shrink-0">
            {tr('남은 부하 +{0} 점', formatSpoonCount(overallStats.remainingDrain))}
          </span>
        </div>

        {!hideDDay && (deadlineSummary.overdue > 0 || deadlineSummary.today > 0 || deadlineSummary.soon > 0) && (
          <div className="flex flex-wrap items-center gap-1.5" aria-label={tr('마감 임박 요약')}>
            {deadlineSummary.overdue > 0 && (
              <span className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-full font-label text-label-sm ${ddayBadgeClass('overdue')}`}>
                <span className="material-symbols-outlined text-[14px]" aria-hidden="true">
                  notification_important
                </span>
                {tr('마감 지남')}
                <span className="font-mono tabular-nums">{deadlineSummary.overdue}</span>
              </span>
            )}
            {deadlineSummary.today > 0 && (
              <span className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-full font-label text-label-sm ${ddayBadgeClass('today')}`}>
                <span className="material-symbols-outlined text-[14px]" aria-hidden="true">
                  today
                </span>
                {tr('오늘 마감 (D-DAY)')}
                <span className="font-mono tabular-nums">{deadlineSummary.today}</span>
              </span>
            )}
            {deadlineSummary.soon > 0 && (
              <span className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-full font-label text-label-sm ${ddayBadgeClass('soon')}`}>
                <span className="material-symbols-outlined text-[14px]" aria-hidden="true">
                  upcoming
                </span>
                {tr('3일 안 마감')}
                <span className="font-mono tabular-nums">{deadlineSummary.soon}</span>
              </span>
            )}
          </div>
        )}
      </div>

      {archiveOpen && (
        <section
          aria-label={tr('할 일 보관함')}
          className="mx-4 md:mx-6 mt-4 rounded-lg border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-low dark:bg-dark-surface-container-low p-3 flex flex-col gap-2 shrink-0 max-h-64 overflow-y-auto"
        >
          <div className="flex items-center justify-between gap-2">
            <h3 className="m-0 shrink-0 whitespace-nowrap font-title text-title-sm text-light-on-surface dark:text-dark-on-surface">
              {tr('보관함 {0}개', scopedArchived.length)}
            </h3>
            <span className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
              {tr('다 한 일과 마감이 지난 일이 여기에 모여요.')}
            </span>
          </div>
          {scopedArchived.length === 0 ? (
            <p className="m-0 font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
              {tr('아직 보관한 할 일이 없어요. 할 일을 마치면 이리로 옮겨져요.')}
            </p>
          ) : (
            <ul className="m-0 p-0 list-none flex flex-col gap-1">
              {scopedArchived.map((task) => {
                const archivedAsDone = task.archiveReason === 'completed' || task.completed;
                return (
                  <li
                    key={task.id}
                    className="flex items-center justify-between gap-2 px-2 py-1.5 rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container"
                  >
                    <span className="flex items-center gap-2 min-w-0">
                      <span
                        className={`inline-flex items-center gap-1 px-1.5 py-0.5 rounded-full font-label text-[0.6875rem] shrink-0 ${
                          archivedAsDone
                            ? 'bg-light-surface-container-high dark:bg-dark-surface-container-high text-light-on-surface-variant dark:text-dark-on-surface-variant'
                            : ddayBadgeClass('overdue')
                        }`}
                      >
                        <span className="material-symbols-outlined text-[12px]" aria-hidden="true">
                          {archivedAsDone ? 'check' : 'event_busy'}
                        </span>
                        {archivedAsDone ? tr('완료') : tr('마감 지남')}
                      </span>
                      <span
                        className={`font-body text-body-sm truncate ${
                          archivedAsDone
                            ? 'line-through text-light-on-surface-variant dark:text-dark-on-surface-variant'
                            : 'text-light-on-surface dark:text-dark-on-surface'
                        }`}
                        title={task.title}
                      >
                        {task.title}
                      </span>
                      {task.dueDate && (
                        <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant whitespace-nowrap">
                          {formatMonthDay(task.dueDate)}{task.dueTime && ' ' + task.dueTime}
                        </span>
                      )}
                    </span>
                    <span className="flex items-center gap-1 shrink-0">
                      <button
                        type="button"
                        onClick={() => onRestoreTask(task)}
                        className="inline-flex items-center gap-1 px-2 py-1 rounded-full font-label text-label-sm text-light-primary dark:text-dark-primary hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high transition-colors"
                      >
                        <span className="material-symbols-outlined text-[14px]" aria-hidden="true">
                          restore
                        </span>
                        {tr('복원')}
                      </button>
                      <button
                        type="button"
                        onClick={() => void askDeleteTask(task)}
                        aria-label={tr('{0} 보관함에서 지우기', task.title)}
                        title={tr('보관함에서 지우기')}
                        className="w-7 h-7 rounded-full flex items-center justify-center text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-error-container dark:hover:bg-dark-error-container hover:text-light-error dark:hover:text-dark-error transition-colors"
                      >
                        <span className="material-symbols-outlined text-[15px]" aria-hidden="true">
                          delete
                        </span>
                      </button>
                    </span>
                  </li>
                );
              })}
            </ul>
          )}
        </section>
      )}

      <div className="flex-1 min-w-0 overflow-y-auto p-4 md:p-6 pb-20">
        {displayedLists.length === 0 && !newListOpen ? (
          <div className="h-full flex flex-col items-center justify-center text-center gap-3 py-16">
            <span
              className="material-symbols-outlined text-[36px] text-light-secondary/70 dark:text-dark-secondary/70"
              aria-hidden="true"
            >
              star_outline
            </span>
            <div className="flex flex-col gap-1">
              <p className="font-title text-title-md text-light-on-surface dark:text-dark-on-surface">
                {tr('중요 표시된 할 일이 아직 없습니다')}
              </p>
              <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                {tr('할 일 옆의 별표 아이콘을 누르면 우선순위를 모아볼 수 있습니다.')}
              </p>
            </div>
            <button
              type="button"
              onClick={() => onChangeListFilter('all')}
              className="mt-1 px-4 py-2 rounded-full bg-light-primary-soft dark:bg-dark-primary-soft text-light-on-primary-soft dark:text-dark-on-primary-soft font-label text-label-md hover:bg-light-primary dark:hover:bg-dark-primary hover:text-light-on-primary dark:hover:text-dark-on-primary transition-colors whitespace-nowrap shrink-0"
            >
              {tr('전체 보기')}
            </button>
          </div>
        ) : (
        <div className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,19rem),1fr))] items-start gap-4 max-w-[110rem] mx-auto">
          {displayedLists.map((list) => {
            const listTasks = tasks.filter(
              (t) => t.listId === list.id && (activeListFilter !== 'starred' || t.starred)
            );
            const order = orders?.[list.id] ?? 'manual';
            const visibleListTasks = sortTasks(activeOnly(listTasks), order);
            const statTasks = countedForProgress(listTasks);

            const activeTasks = visibleListTasks.filter((t) => !t.completed);
            const completedTasks = sortTasks(listTasks.filter((t) => completedOn(t, today)), order);
            const totalCount = statTasks.length;
            const doneCount = statTasks.filter((t) => t.completed).length;
            const listPercent = totalCount === 0 ? 0 : Math.round((doneCount / totalCount) * 100);
            const isQuickAdding = Boolean(quickAddOpen[list.id]);
            const saving = quickState[list.id] === 'saving';
            const showCompleted = Boolean(completedOpen[list.id]);

            return (
              <section
                key={list.id}
                aria-label={list.title}
                className="min-w-0 w-full rounded-lg bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant/80 dark:border-dark-outline-variant flex flex-col overflow-hidden"
              >
                <div className="px-4 pt-3.5 pb-3 border-b border-light-outline-variant/40 dark:border-dark-outline-variant/40 flex flex-col gap-2">
                  <div className="flex [:root[data-text-size=xlarge]_&]:flex-wrap items-center justify-between gap-2">
                    <h3 className="font-title text-title-md text-light-on-surface dark:text-dark-on-surface truncate">
                      {list.title}
                    </h3>
                    <div className="flex items-center gap-1.5 shrink-0 [:root[data-text-size=xlarge]_&]:flex-wrap [:root[data-text-size=xlarge]_&]:justify-end [:root[data-text-size=xlarge]_&]:ml-auto [:root[data-text-size=xlarge]_&]:max-w-full [:root[data-text-size=xlarge]_&]:shrink">
                      <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                        {doneCount}/{totalCount} · {listPercent}%
                      </span>
                      {onToggleListShared && (
                        <ListShare compact list={list} teams={teams} onShare={onToggleListShared} />
                      )}
                      <TaskSortMenu title={list.title} order={order}
                        onChange={next => onChangeOrder(list.id, next)} />
                      {taskLists.length > 1 && (
                        <button
                          type="button"
                          onClick={() => void askDeleteList(list)}
                          aria-label={tr('{0} 목록 삭제', list.title)}
                          title={tr('목록 삭제')}
                          className="w-6 h-6 rounded-full flex items-center justify-center text-light-on-surface-variant/70 dark:text-dark-on-surface-variant/80 hover:text-light-error dark:hover:text-dark-error hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high transition-colors"
                        >
                          <span className="material-symbols-outlined text-[15px]" aria-hidden="true">
                            delete_outline
                          </span>
                        </button>
                      )}
                    </div>
                  </div>

                  <div
                    role="progressbar"
                    aria-valuenow={listPercent}
                    aria-valuemin={0}
                    aria-valuemax={100}
                    aria-label={tr('{0} 진행률', list.title)}
                    className="w-full h-1.5 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high overflow-hidden"
                  >
                    <div
                      className={`h-full rounded-full transition-all duration-300 ease-[cubic-bezier(0.2,0,0,1)] ${getProgressBarClass(
                        list.color,
                        listPercent
                      )}`}
                      style={{ width: `${listPercent}%` }}
                    />
                  </div>
                </div>

                <div className="px-3 pt-2.5 pb-1">
                  {isQuickAdding ? (
                    <div data-quick-add className="p-2.5 rounded-md bg-light-surface-container-low dark:bg-dark-surface-container border border-light-primary/50 dark:border-dark-primary/50 flex flex-col gap-2">
                      <input
                        type="text"
                        autoFocus
                        maxLength={200}
                        readOnly={saving}
                        value={quickInputs[list.id] || ''}
                        onChange={(e) =>
                          setQuickInputs((prev) => ({ ...prev, [list.id]: e.target.value }))
                        }
                        onKeyDown={(e) => {
                          if (e.nativeEvent.isComposing || e.keyCode === 229) return;
                          if (e.key === 'Enter') {
                            e.preventDefault();
                            handleQuickSubmit(list.id);
                          } else if (e.key === 'Escape') {
                            setQuickAddOpen((prev) => ({ ...prev, [list.id]: false }));
                          }
                        }}
                        placeholder={tr('할 일을 입력하고 Enter를 누르세요...')}
                        className="w-full bg-transparent text-light-on-surface dark:text-dark-on-surface font-body text-body-md placeholder:text-light-on-surface-variant/70 dark:placeholder:text-dark-on-surface-variant focus:outline-none"
                      />
                      <div className="flex items-center justify-between">
                        <button
                          type="button"
                          disabled={saving}
                          onClick={() => {
                            onOpenCreateTask(list.id, (quickInputs[list.id] || '').trim());
                            setQuickInputs((prev) => ({ ...prev, [list.id]: '' }));
                            setQuickState((prev) => ({ ...prev, [list.id]: undefined }));
                            setQuickAddOpen((prev) => ({ ...prev, [list.id]: false }));
                          }}
                          className="disabled:opacity-50 font-label text-label-sm text-light-primary dark:text-dark-primary hover:underline whitespace-nowrap shrink-0"
                        >
                          {tr('자세히')}
                        </button>
                        <div className="flex items-center gap-1.5">
                          <button
                            type="button"
                            onClick={() => setQuickAddOpen((prev) => ({ ...prev, [list.id]: false }))}
                            className="px-2.5 py-1 rounded-full font-label text-label-sm text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high whitespace-nowrap shrink-0"
                          >
                            {tr('취소')}
                          </button>
                          <button
                            type="button"
                            disabled={saving || !quickInputs[list.id]?.trim()}
                            onClick={() => void handleQuickSubmit(list.id)}
                            className="disabled:opacity-50 px-3 py-1 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-sm whitespace-nowrap shrink-0"
                          >
                            {saving ? tr('저장 중...') : quickState[list.id] === 'failed' ? tr('다시 시도') : tr('추가')}
                          </button>
                        </div>
                      </div>
                    </div>
                  ) : (
                    <div className="flex items-center justify-between gap-1">
                      <button
                        type="button"
                        onClick={() => setQuickAddOpen((prev) => ({ ...prev, [list.id]: true }))}
                        className="flex-1 px-2 py-2 rounded-md text-left flex items-center gap-2 text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-high transition-colors font-label text-label-md"
                      >
                        <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                          add_task
                        </span>
                        <span>{tr('할 일 추가')}</span>
                      </button>
                      <button
                        type="button"
                        onClick={() => onOpenCreateTask(list.id)}
                        aria-label={tr('상세 정보와 함께 할 일 추가')}
                        title={tr('상세 추가')}
                        className="w-8 h-8 rounded-full flex items-center justify-center text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
                      >
                        <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
                          tune
                        </span>
                      </button>
                    </div>
                  )}
                </div>

                <div className="px-2 py-1 flex flex-col divide-y divide-light-outline-variant/25 dark:divide-dark-outline-variant/25">
                  {activeTasks.length === 0 && completedTasks.length === 0 && (
                    <div className="py-8 px-4 text-center flex flex-col items-center gap-1.5">
                      <span
                        className="material-symbols-outlined text-[28px] text-light-on-surface-variant/50 dark:text-dark-on-surface-variant/50"
                        aria-hidden="true"
                      >
                        task_alt
                      </span>
                      <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                        {archivedTasks(listTasks).length > 0
                          ? tr('모든 할 일을 보관함에 옮겼습니다. 보관함에서 복원할 수 있어요.')
                          : tr('이 목록에 등록된 할 일이 없습니다.')}
                      </p>
                    </div>
                  )}

                  {activeTasks.length === 0 && completedTasks.length > 0 && (
                    <div className="py-5 px-4 text-center">
                      <p className="font-body text-body-sm text-light-tertiary dark:text-dark-tertiary">
                        {tr('모든 할 일을 완료했습니다!')}
                      </p>
                    </div>
                  )}

                  {activeTasks.map((task) => {
                    const subTotal = task.subtasks.length;
                    const subDone = task.subtasks.filter((s) => s.completed).length;
                    const subPercent = subTotal === 0 ? 0 : Math.round((subDone / subTotal) * 100);
                    const isSubOpen = expandedSubtasks[task.id] ?? subTotal > 0;
                    const leaving = Boolean(leavingIds[task.id]);
                    const dday = task.dueDate ? getDDay(task.dueDate, today) : null;

                    return (
                      <div
                        key={task.id}
                        className={`group px-2 py-2.5 rounded-md hover:bg-light-surface-container-low/60 dark:hover:bg-dark-surface-container-high/40 transition-all duration-200 ease-out flex items-start gap-2.5 ${
                          leaving ? 'opacity-0 -translate-x-3 scale-[0.98]' : 'opacity-100 translate-x-0 scale-100'
                        }`}
                      >
                        {dday && !hideDDay && (
                          <span
                            className={`w-1 self-stretch rounded-full shrink-0 ${ddayBarClass(dday.tone)}`}
                            aria-hidden="true"
                          />
                        )}
                        <button
                          type="button"
                          onClick={() => handleCompleteClick(task)}
                          aria-label={tr('{0} 완료 표시', task.title)}
                          className="mt-0.5 text-light-on-surface-variant dark:text-dark-on-surface-variant hover:text-light-primary dark:hover:text-dark-primary transition-colors shrink-0"
                        >
                          <span className="material-symbols-outlined text-[20px]" aria-hidden="true">
                            radio_button_unchecked
                          </span>
                        </button>

                        <div className="flex-1 min-w-0 flex flex-col gap-1">
                          <div className="flex items-start justify-between gap-2">
                            <button
                              type="button"
                              onClick={() => onEditTask(task)}
                              className="text-left font-body text-body-md font-medium text-light-on-surface dark:text-dark-on-surface hover:text-light-primary dark:hover:text-dark-primary transition-colors text-pretty"
                            >
                              {task.title}
                            </button>

                            <div className="flex items-center gap-0.5 shrink-0">
                              <button
                                type="button"
                                onClick={() => onToggleStar(task.id)}
                                aria-label={task.starred ? tr('중요 표시 해제') : tr('중요 표시')}
                                className={`w-6 h-6 rounded-full flex items-center justify-center transition-colors ${
                                  task.starred
                                    ? 'text-light-secondary dark:text-dark-secondary'
                                    : 'opacity-0 group-hover:opacity-100 focus-visible:opacity-100 [@media(hover:none)]:opacity-100 text-light-on-surface-variant dark:text-dark-on-surface-variant hover:text-light-on-surface dark:hover:text-dark-on-surface'
                                }`}
                              >
                                <span
                                  className={`material-symbols-outlined text-[16px] ${
                                    task.starred ? 'material-symbols-filled' : ''
                                  }`}
                                  aria-hidden="true"
                                >
                                  star
                                </span>
                              </button>
                            </div>
                          </div>

                          {task.notes && (
                            <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant line-clamp-2">
                              {task.notes}
                            </p>
                          )}

                          <div className="flex items-center flex-wrap gap-1.5 font-mono text-mono-sm tabular-nums text-light-on-surface-variant dark:text-dark-on-surface-variant">
                            {task.dueDate && dday && (
                              <>
                                {!hideDDay && (
                                  <span
                                    className={`inline-flex items-center rounded-full px-1.5 py-0.5 font-mono text-[0.6875rem] font-semibold ${ddayBadgeClass(
                                      dday.tone
                                    )}`}
                                    title={dday.caption}
                                  >
                                    {dday.label}
                                  </span>
                                )}
                                <span>{formatMonthDay(task.dueDate)}{task.dueTime && ' ' + task.dueTime}</span>
                                <span aria-hidden="true">·</span>
                              </>
                            )}
                            <span
                              className={
                                task.spoons < 0
                                  ? 'text-light-tertiary dark:text-dark-tertiary'
                                  : ''
                              }
                            >
                              {tr('{0} 점', formatSignedSpoons(task.spoons))}
                            </span>
                            {subTotal > 0 && (
                              <>
                                <span aria-hidden="true">·</span>
                                <button
                                  type="button"
                                  onClick={() =>
                                    setExpandedSubtasks((prev) => ({
                                      ...prev,
                                      [task.id]: !isSubOpen,
                                    }))
                                  }
                                  className="inline-flex items-center gap-0.5 hover:text-light-on-surface dark:hover:text-dark-on-surface"
                                >
                                  <span>
                                    {tr('단계 {0}/{1}', subDone, subTotal)}
                                  </span>
                                  <span className="material-symbols-outlined text-[14px]" aria-hidden="true">
                                    {isSubOpen ? 'expand_less' : 'expand_more'}
                                  </span>
                                </button>
                              </>
                            )}
                          </div>

                          {subTotal > 0 && (
                            <div className="mt-1 flex flex-col gap-1.5">
                              <div className="w-full h-1 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high overflow-hidden">
                                <div
                                  className="h-full rounded-full bg-light-primary dark:bg-dark-primary transition-all duration-200"
                                  style={{ width: `${subPercent}%` }}
                                />
                              </div>

                              {isSubOpen && (
                                <div className="pl-1 flex flex-col gap-1">
                                  {task.subtasks.map((st) => (
                                    <label
                                      key={st.id}
                                      className="flex items-center gap-2 cursor-pointer py-0.5"
                                    >
                                      <input
                                        type="checkbox"
                                        checked={st.completed}
                                        onChange={() => onToggleSubtask(task.id, st.id)}
                                        className="w-3.5 h-3.5 rounded-sm border-light-outline text-light-primary"
                                      />
                                      <span
                                        className={`font-body text-body-sm ${
                                          st.completed
                                            ? 'line-through text-light-on-surface-variant/70 dark:text-dark-on-surface-variant/70'
                                            : 'text-light-on-surface dark:text-dark-on-surface'
                                        }`}
                                      >
                                        {st.title}
                                      </span>
                                    </label>
                                  ))}
                                </div>
                              )}
                            </div>
                          )}
                        </div>
                      </div>
                    );
                  })}
                </div>

                {!hideCompleted && completedTasks.length > 0 && (
                  <div className="mt-auto border-t border-light-outline-variant/40 dark:border-dark-outline-variant/40 bg-light-surface-container-low/40 dark:bg-dark-surface-container/30">
                    <button
                      type="button"
                      onClick={() =>
                        setCompletedOpen((prev) => ({ ...prev, [list.id]: !showCompleted }))
                      }
                      className="w-full px-4 py-2.5 flex items-center justify-between font-label text-label-sm text-light-on-surface-variant dark:text-dark-on-surface-variant hover:text-light-on-surface dark:hover:text-dark-on-surface"
                    >
                      <span>{tr('완료됨 ({0})', completedTasks.length)}</span>
                      <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
                        {showCompleted ? 'expand_less' : 'expand_more'}
                      </span>
                    </button>

                    {showCompleted && (
                      <div className="px-3 pb-2.5 flex flex-col gap-1">
                        {completedTasks.map((task) => (
                          <div
                            key={task.id}
                            className="group flex items-center justify-between gap-2 px-1 py-1 rounded hover:bg-light-surface-container-high/40 dark:hover:bg-dark-surface-container-high/40"
                          >
                            <button
                              type="button"
                              onClick={() => onToggleTask(task.id)}
                              className="flex items-center gap-2 min-w-0 text-left"
                            >
                              <span
                                className="material-symbols-outlined material-symbols-filled text-[18px] text-light-tertiary dark:text-dark-tertiary shrink-0"
                                aria-hidden="true"
                              >
                                check_circle
                              </span>
                              <span className="font-body text-body-sm line-through text-light-on-surface-variant dark:text-dark-on-surface-variant truncate">
                                {task.title}
                              </span>
                            </button>

                            <button
                              type="button"
                              onClick={() => void askDeleteTask(task)}
                              aria-label={tr('{0} 삭제', task.title)}
                              className="opacity-0 group-hover:opacity-100 focus-visible:opacity-100 [@media(hover:none)]:opacity-100 w-6 h-6 rounded-full flex items-center justify-center text-light-on-surface-variant dark:text-dark-on-surface-variant hover:text-light-error dark:hover:text-dark-error transition-opacity shrink-0"
                            >
                              <span className="material-symbols-outlined text-[15px]" aria-hidden="true">
                                close
                              </span>
                            </button>
                          </div>
                        ))}
                      </div>
                    )}
                  </div>
                )}
              </section>
            );
          })}

          {(activeListFilter === 'all' || newListOpen) && (
            <div className="w-full min-w-0">
              {newListOpen ? (
                <form
                  onSubmit={handleCreateListSubmit}
                  className="p-4 rounded-lg bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-3"
                >
                  <h3 className="font-title text-title-sm text-light-on-surface dark:text-dark-on-surface">
                    {tr('목록 만들기')}
                  </h3>
                  <input
                    type="text"
                    required
                    autoFocus
                    maxLength={50}
                    value={newListTitle}
                    onChange={(e) => setNewListTitle(e.target.value)}
                    placeholder={tr('목록 이름 (예: 디자인 팀)')}
                    className="w-full px-3 py-1.5 rounded bg-light-surface dark:bg-dark-surface border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md focus:outline-none focus:ring-2 focus:ring-light-primary"
                  />
                  <div className="flex items-center gap-2">
                    {(
                      [
                        { id: 'primary', label: tr('내 업무') },
                        { id: 'secondary', label: tr('프로덕트') },
                        { id: 'tertiary', label: tr('리프레시') },
                      ] as { id: TaskList['color']; label: string }[]
                    ).map((c) => (
                      <button
                        key={c.id}
                        type="button"
                        onClick={() => setNewListColor(c.id)}
                        className={`flex-1 py-1 rounded border font-label text-label-sm whitespace-nowrap ${
                          newListColor === c.id
                            ? 'bg-light-primary-soft dark:bg-dark-primary-soft border-light-primary dark:border-dark-primary text-light-on-primary-soft dark:text-dark-on-primary-soft'
                            : 'border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface-variant dark:text-dark-on-surface-variant'
                        }`}
                      >
                        {c.label}
                      </button>
                    ))}
                  </div>
                  <div className="flex items-center justify-end gap-2">
                    <button
                      type="button"
                      onClick={() => setNewListOpen(false)}
                      className="px-3 py-1 rounded-full font-label text-label-sm text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high whitespace-nowrap shrink-0"
                    >
                      {tr('취소')}
                    </button>
                    <button
                      type="submit"
                      className="px-3.5 py-1 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-sm whitespace-nowrap shrink-0"
                    >
                      {tr('목록 추가')}
                    </button>
                  </div>
                </form>
              ) : (
                <button
                  type="button"
                  disabled={!onCreateList}
                  onClick={() => setNewListOpen(true)}
                  className="disabled:opacity-50 w-full py-4 px-4 rounded-lg border border-dashed border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface-variant dark:text-dark-on-surface-variant hover:border-light-ink dark:hover:border-dark-ink hover:text-light-on-surface dark:hover:text-dark-on-surface hover:bg-light-surface-container-low/70 dark:hover:bg-dark-surface-container-low/70 transition-colors flex items-center justify-center gap-2 font-label text-label-md whitespace-nowrap"
                >
                  <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                    add
                  </span>
                  <span>{tr('새 목록')}</span>
                </button>
              )}
            </div>
          )}
        </div>
        )}
      </div>
    </div>
  );
};
