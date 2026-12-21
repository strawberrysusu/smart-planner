// 이 파일 한눈에 보기: TasksView.tsx
// 할 일 탭에서 목록을 만들고 제목·완료·별표·작은 단계를 관리하는 화면이에요.
// 목록 하나(TaskList) 안에 여러 할 일(TaskItem)이 있고, 할 일 안에는 세부 단계(subtasks)가 있을 수 있어요.
//
// [완료 체크 한 번을 따라가 보기]
// ① '내 업무'에서 '면접 준비' 앞의 동그라미를 누르면 onToggleTask에 그 할 일의 번호가 넘어가요.
// ② PlannerApp.tsx의 handleToggleTask가 맞는 번호의 completed만 뒤집어요.
// ③ 바뀐 tasks가 이 화면으로 다시 들어오면 완료율이 바뀌고 그 항목은 '완료됨' 묶음으로 옮겨져요.
// ④ PlannerApp.tsx가 /api/tasks 로 서버에 저장하고, 이 기기에는 서버에 닿지 못할 때를 대비한 대비본만 남겨요.
//
// 처음에는 displayedLists(어떤 목록인가), scopedTasks(어떤 일인가), overallStats(몇 개를 끝냈나)를
// 먼저 읽고 return 아래에서 실제 버튼을 찾아가세요. 빠른 추가와 자세한 입력 창은 서로 다른 함수를 불러요.

import React, { useMemo, useState } from 'react';
import { useSeoulToday } from './useSeoulClock';
import { ddayBadgeClass, ddayBarClass, getDDay } from '../../dday';
import { type TaskItem, type TaskList } from '../types/calendar';
import { formatMonthDay, formatSignedSpoons, formatSpoonCount } from '../utils/calendarUtils';
import { activeTasks as activeOnly, archivedTasks, countedForProgress, isArchived } from '../utils/taskArchive';
import { tr } from '../../i18n';

// 부모에게서 받을 값과 함수를 정해요. TaskItem[]은 할 일 여러 개를 담는 배열이에요.
// 전체·중요·목록 번호 중 하나가 activeListFilter에 들어와요. on...은 클릭을 처리할 동작이에요.
interface TasksViewProps {
  taskLists: TaskList[];
  tasks: TaskItem[];
  activeListFilter: 'all' | 'starred' | string;
  onChangeListFilter: (filter: 'all' | 'starred' | string) => void;
  onToggleTask: (taskId: string) => void;
  onToggleStar: (taskId: string) => void;
  onToggleSubtask: (taskId: string, subtaskId: string) => void;
  onQuickAddTask: (listId: string, title: string) => Promise<boolean>;
  onOpenCreateTask: (listId: string) => void;
  onEditTask: (task: TaskItem) => void;
  onDeleteTask: (taskId: string) => void;
  onRestoreTask: (task: TaskItem) => void;
  onCreateList?: (title: string, color: TaskList['color']) => void;
  onDeleteList: (listId: string) => void;
  /** D-DAY 배지와 마감 임박 요약을 숨길지 (마감일 날짜 글자는 남겨요) */
  hideDDay: boolean;
  onToggleHideDDay: () => void;
}

// React가 이 함수를 호출할 때 중괄호로 필요한 값들을 각각 꺼내요. 번호만 전달하는 삭제와 원본을 전달하는 수정을 비교해 보세요.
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
  hideDDay,
  onToggleHideDDay,
}) => {
  const today = useSeoulToday();
  // useState는 값을 기억했다가 바뀌면 화면을 다시 그려요. Record<string, string>은 목록 번호로 입력 글자를 찾는 표예요.
  // 예를 들어 두 목록에 작성 중인 초안이 서로 덮이지 않도록 quickInputs[목록 번호]로 나눠 보관해요.
  const [quickInputs, setQuickInputs] = useState<Record<string, string>>({});
  const [quickState, setQuickState] = useState<Record<string, 'saving' | 'failed' | undefined>>({});
  const [quickAddOpen, setQuickAddOpen] = useState<Record<string, boolean>>({});
  // 세부 단계를 펼치는 건 할 일마다, 완료 목록을 펼치는 건 목록마다 기억해요. hideCompleted는 전체를 한꺼번에 가려요.
  const [expandedSubtasks, setExpandedSubtasks] = useState<Record<string, boolean>>({});
  const [completedOpen, setCompletedOpen] = useState<Record<string, boolean>>({});
  const [hideCompleted, setHideCompleted] = useState<boolean>(false);
  // 보관함을 펼쳤는지, 그리고 방금 완료해서 화면에서 빠져나가는 중인 할 일(짧은 애니메이션)
  const [archiveOpen, setArchiveOpen] = useState<boolean>(false);
  const [leavingIds, setLeavingIds] = useState<Record<string, boolean>>({});

  // 새 목록 입력 창에만 쓰는 열림 상태, 제목, 색이에요. TaskList['color']는 허용된 색의 종류를 다시 가져오는 표기예요.
  const [newListOpen, setNewListOpen] = useState<boolean>(false);
  const [newListTitle, setNewListTitle] = useState<string>('');
  const [newListColor, setNewListColor] = useState<TaskList['color']>('primary');

  // 어떤 목록을 그릴지 골라요. useMemo는 아래 대괄호 안의 입력이 같으면 이전 계산 결과를 다시 쓸 수 있어요.
  const displayedLists = useMemo(() => {
    if (activeListFilter === 'all') {
      return taskLists;
    }
    // 중요 보기는 별이 달린 일이 하나라도 있는 목록을 남겨요. filter는 조건에 맞는 것만 추리고 some은 한 건이라도 맞는지 확인해요.
    if (activeListFilter === 'starred') {
      return taskLists.filter((l) => tasks.some((t) => t.listId === l.id && t.starred && !isArchived(t)));
    }
    return taskLists.filter((l) => l.id === activeListFilter);
  }, [taskLists, tasks, activeListFilter]);

  // 이번에는 현재 필터에 맞는 할 일만 골라요. 예를 들어 '중요'면 한 목록 안에서도 별이 없는 할 일은 집계에서 빠져요.
  const scopedTasks = useMemo(() => {
    return tasks.filter((t) => {
      if (activeListFilter === 'starred') return t.starred;
      if (activeListFilter !== 'all') return t.listId === activeListFilter;
      return true;
    });
  }, [tasks, activeListFilter]);

  // 보관함으로 옮긴 할 일과 아직 목록에 보여 줄 할 일을 나눠요.
  const scopedActive = useMemo(() => activeOnly(scopedTasks), [scopedTasks]);
  const scopedArchived = useMemo(() => archivedTasks(scopedTasks), [scopedTasks]);
  // 진행률에는 보관한 '지난 마감'을 빼고, 다 한 일은 보관했어도 넣어요.
  const scopedForStats = useMemo(() => countedForProgress(scopedTasks), [scopedTasks]);

  // 현재 범위의 상단 통계예요. 4건 중 1건을 마치면 반올림한 진행률은 25%예요. 0건이면 0으로 나누지 않도록 0%로 표시해요.
  const overallStats = useMemo(() => {
    const total = scopedForStats.length;
    const done = scopedForStats.filter((t) => t.completed).length;
    const percent = total === 0 ? 0 : Math.round((done / total) * 100);
    // 완료하지 않은 일 중 양수인 스푼만 남기고 reduce로 0부터 더해요. 남은 소모를 표시하므로 회복량은 여기서 빼지 않아요.
    const remainingDrain = scopedActive
      .filter((t) => !t.completed && t.spoons > 0)
      .reduce((acc, t) => acc + t.spoons, 0);
    return { total, done, percent, remainingDrain };
  }, [scopedForStats, scopedActive]);

  // 마감이 지났거나 오늘/3일 안에 끝내야 하는 할 일 수. 할 일 화면 위쪽에 요약해 보여 줘요.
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

  // 다 한 할 일은 잠깐 빠져나가는 애니메이션을 보여 준 뒤 부모에게 알려요.
  // 부모는 그때 completed와 보관함 값을 함께 저장해서, 목록에서 사라지고 보관함으로 들어가요.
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

  // Enter와 빠른 추가 버튼이 함께 쓰는 동작이에요. 공백뿐이면 멈추고 제목이 있으면 부모에게 목록 번호와 제목을 넘겨요.
  // ...prev로 다른 목록의 값을 살리고 [listId]에 해당하는 입력만 비우고 닫아요.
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

  // 새 목록 양식을 제출해도 페이지가 이동하지 않게 preventDefault를 불러요. 빈 이름이면 그대로 두고 성공한 뒤에만 기본값으로 돌려요.
  const handleCreateListSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = newListTitle.trim();
    if (!trimmed || !onCreateList) return;
    onCreateList(trimmed, newListColor);
    setNewListTitle('');
    setNewListColor('primary');
    setNewListOpen(false);
  };

  // 진행률 막대를 꾸밀 이름을 골라요. 100%가 되면 목록 색과 관계없이 완료 색을 먼저 써요.
  // return으로 돌려준 글자는 아래 className에서 배경의 시작색과 끝색으로 쓰여요.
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
      {/* 제목과 완료 숫자를 표시해요. 특정 목록을 보고 있을 때는 전체로 돌아가는 화살표도 나타나요. */}
      <div className="px-4 md:px-6 py-4 border-b border-light-outline-variant dark:border-dark-outline-variant bg-light-surface dark:bg-dark-surface flex flex-col gap-3 shrink-0">
        <div className="flex flex-wrap items-center justify-between gap-3">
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
            <span className="font-mono text-mono-md text-light-tertiary dark:text-dark-tertiary tabular-nums whitespace-nowrap">
              {tr('{0} / {1} 완료 ({2}%)', overallStats.done, overallStats.total, overallStats.percent)}
            </span>
          </div>

          <div className="flex flex-wrap items-center gap-2 min-w-0 max-[34rem]:grid max-[34rem]:grid-cols-2 max-[34rem]:w-full max-[34rem]:[&>button]:justify-center max-[34rem]:[&>button]:whitespace-normal max-[34rem]:[&>button]:px-1">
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

            {/* 보관함: 다 한 일과 마감이 지난 일이 모여 있어요. 지운 것이 아니라 복원할 수 있어요. */}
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

            {/* 완료 항목을 감추는 버튼이에요. 화면에서만 숨기므로 완료율 계산과 저장한 내용은 바뀌지 않아요. */}
            <button
              type="button"
              onClick={() => setHideCompleted((prev) => !prev)}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high hover:text-light-on-surface dark:hover:text-dark-on-surface font-label text-label-sm whitespace-nowrap transition-colors shrink-0"
            >
              <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
                {hideCompleted ? 'visibility' : 'visibility_off'}
              </span>
              <span>{hideCompleted ? tr('완료 항목 표시') : tr('완료 항목 숨기기')}</span>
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

        {/* 계산한 완료율을 막대의 너비와 화면 읽기 도구에 알려 줄 숫자에 함께 써요. */}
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
            {tr('남은 부하 +{0} 이슬', formatSpoonCount(overallStats.remainingDrain))}
          </span>
        </div>

        {/* 마감 D-day 요약: 지난 마감, 오늘 마감, 3일 안 마감을 한눈에 보여 줘요.
            D-DAY를 숨긴 동안에는 이 요약도 숨겨서 압박을 줄여요. */}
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

      {/* 보관함: 다 한 일과 마감이 지난 일을 모아 둬요. 지운 것이 아니라 '복원'으로 되돌릴 수 있어요. */}
      {archiveOpen && (
        <section
          aria-label={tr('할 일 보관함')}
          className="mx-4 md:mx-6 mt-4 rounded-lg border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-low dark:bg-dark-surface-container-low p-3 flex flex-col gap-2 shrink-0 max-h-64 overflow-y-auto"
        >
          <div className="flex items-center justify-between gap-2">
            <h3 className="m-0 font-title text-title-sm text-light-on-surface dark:text-dark-on-surface">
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
                          {formatMonthDay(task.dueDate)}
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
                        onClick={() => onDeleteTask(task.id)}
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

      {/* 보여 줄 목록이 없으면 안내와 전체 보기 버튼을, 그 외에는 목록별 카드를 만들어요. */}
      <div className="flex-1 overflow-x-auto overflow-y-auto p-4 md:p-6 pb-20">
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
        <div className="flex flex-col md:flex-row items-stretch md:items-start gap-4 min-h-full">
          {displayedLists.map((list) => {
            // 목록 번호가 맞는 할 일을 찾아요. 중요 보기면 별표 여부도 검사하고 만든 시각의 차이를 비교해 이른 것부터 정렬해요.
            const listTasks = tasks.filter(
              (t) => t.listId === list.id && (activeListFilter !== 'starred' || t.starred)
            );
            // 목록에 보여 줄 일(보관하지 않은 것)과 진행률에 넣을 일을 나눠요.
            const visibleListTasks = activeOnly(listTasks).sort((a, b) => a.createdAt - b.createdAt);
            const statTasks = countedForProgress(listTasks);

            // 완료와 미완료를 두 묶음으로 나눠요. 이 카드 안의 달성률이라서 다른 목록의 일은 이 계산에 들어가지 않아요.
            const activeTasks = visibleListTasks.filter((t) => !t.completed);
            const completedTasks = visibleListTasks.filter((t) => t.completed);
            const totalCount = statTasks.length;
            const doneCount = statTasks.filter((t) => t.completed).length;
            const listPercent = totalCount === 0 ? 0 : Math.round((doneCount / totalCount) * 100);
            // 목록별 열림 여부를 읽어요. 아직 표에 정보가 없다면 Boolean(undefined)가 false가 되어 닫혀 있어요.
            const isQuickAdding = Boolean(quickAddOpen[list.id]);
            const saving = quickState[list.id] === 'saving';
            const showCompleted = Boolean(completedOpen[list.id]);

            return (
              <section
                key={list.id}
                aria-label={list.title}
                className="w-full md:w-[330px] lg:w-[352px] shrink-0 rounded-lg bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant/80 dark:border-dark-outline-variant flex flex-col overflow-hidden"
              >
                {/* 현재 목록의 이름과 완료 비율이에요. 마지막 한 목록은 남기도록 두 개 이상일 때만 삭제 버튼을 만들어요. */}
                <div className="px-4 pt-3.5 pb-3 border-b border-light-outline-variant/40 dark:border-dark-outline-variant/40 flex flex-col gap-2">
                  <div className="flex items-center justify-between gap-2">
                    <h3 className="font-title text-title-md text-light-on-surface dark:text-dark-on-surface truncate">
                      {list.title}
                    </h3>
                    <div className="flex items-center gap-1.5 shrink-0">
                      <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                        {doneCount}/{totalCount} · {listPercent}%
                      </span>
                      {/* 이 버튼은 즉시 onDeleteList로 연결돼요. 부모는 목록과 그 안에 속한 할 일을 함께 제거해요. */}
                      {taskLists.length > 1 && (
                        <button
                          type="button"
                          onClick={() => onDeleteList(list.id)}
                          aria-label={tr('{0} 목록 삭제', list.title)}
                          title={tr('목록 삭제')}
                          className="w-6 h-6 rounded-full flex items-center justify-center text-light-on-surface-variant/70 hover:text-light-error dark:hover:text-dark-error hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high transition-colors"
                        >
                          <span className="material-symbols-outlined text-[15px]" aria-hidden="true">
                            delete_outline
                          </span>
                        </button>
                      )}
                    </div>
                  </div>

                  {/* getProgressBarClass가 정한 색과 이 목록의 listPercent로 막대를 그려요. */}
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

                {/* 빠른 추가를 열면 제목 칸이 나타나요. Enter는 저장, Escape는 입력을 지우지 않고 접기예요. */}
                <div className="px-3 pt-2.5 pb-1">
                  {isQuickAdding ? (
                    <div className="p-2.5 rounded-md bg-light-surface-container-low dark:bg-dark-surface-container border border-light-primary/50 dark:border-dark-primary/50 flex flex-col gap-2">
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
                        className="w-full bg-transparent text-light-on-surface dark:text-dark-on-surface font-body text-body-md placeholder:text-light-on-surface-variant/70 focus:outline-none"
                      />
                      <div className="flex items-center justify-between">
                        {/* '자세히'는 현재 목록 번호만 넘겨 TaskModal을 열어요. 이 칸에 적고 있던 제목을 함께 넘기지는 않아요. */}
                        <button
                          type="button"
                          onClick={() => {
                            setQuickAddOpen((prev) => ({ ...prev, [list.id]: false }));
                            onOpenCreateTask(list.id);
                          }}
                          className="font-label text-label-sm text-light-primary dark:text-dark-primary hover:underline whitespace-nowrap shrink-0"
                        >
                          {tr('자세히')}
                        </button>
                        <div className="flex items-center gap-1.5">
                          <button
                            type="button"
                            onClick={() => setQuickAddOpen((prev) => ({ ...prev, [list.id]: false }))}
                            className="px-2.5 py-1 rounded-full font-label text-label-sm text-light-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high whitespace-nowrap shrink-0"
                          >
                            {tr('취소')}
                          </button>
                          <button
                            type="button"
                            disabled={saving}
                            onClick={() => void handleQuickSubmit(list.id)}
                            className="px-3 py-1 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-sm whitespace-nowrap shrink-0"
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

                {/* 할 일이 하나도 없는 목록과, 할 일이 있지만 모두 마친 목록은 다른 문구를 보여 줘요. */}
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
                    // 각 미완료 항목 안의 작은 단계 수를 세요. 두 단계 중 하나만 끝나면 여기서는 50%지만 큰 일의 완료는 별도로 눌러요.
                    const subTotal = task.subtasks.length;
                    const subDone = task.subtasks.filter((s) => s.completed).length;
                    const subPercent = subTotal === 0 ? 0 : Math.round((subDone / subTotal) * 100);
                    // ??는 왼쪽에 값이 없을 때만 오른쪽을 써요. 처음에 단계가 있으면 펼치고, 직접 접어 false를 저장했다면 접힌 채예요.
                    const isSubOpen = expandedSubtasks[task.id] ?? subTotal > 0;
                    // 방금 완료해서 화면에서 빠져나가는 중인지, 마감 단계는 무엇인지
                    const leaving = Boolean(leavingIds[task.id]);
                    const dday = task.dueDate ? getDDay(task.dueDate, today) : null;

                    return (
                      <div
                        key={task.id}
                        className={`group px-2 py-2.5 rounded-md hover:bg-light-surface-container-low/60 dark:hover:bg-dark-surface-container-high/40 transition-all duration-200 ease-out flex items-start gap-2.5 ${
                          leaving ? 'opacity-0 -translate-x-3 scale-[0.98]' : 'opacity-100 translate-x-0 scale-100'
                        }`}
                      >
                        {/* 마감 단계가 가까울수록 왼쪽 세로 막대의 그라데이션이 진해져 중요도를 보여 줘요. */}
                        {dday && !hideDDay && (
                          <span
                            className={`w-1 self-stretch rounded-full shrink-0 ${ddayBarClass(dday.tone)}`}
                            aria-hidden="true"
                          />
                        )}
                        {/* 체크는 완료 상태, 제목은 수정 창, 별은 중요 표시와 연결돼요. 세 버튼 모두 같은 할 일을 대상으로 삼아요. */}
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
                                    : 'opacity-0 group-hover:opacity-100 text-light-on-surface-variant hover:text-light-on-surface'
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

                          {/* 마감일은 D-day 배지와 날짜를 함께 보여 줘요. D-DAY를 숨기면 배지만 빼고 날짜는 남겨요.
                              회복은 음수, 소모는 양수로 기록한 스푼을 옆에 붙여요. */}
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
                                <span>{formatMonthDay(task.dueDate)}</span>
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
                              {tr('{0} 이슬', formatSignedSpoons(task.spoons))}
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

                          {/* 세부 단계가 있으면 완료 막대를 넣어요. 목록을 펼쳤을 때만 체크 상자를 그려요. */}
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
                                  {/* 체크를 바꾸려면 어느 큰 일 안에 속한 어느 단계인지 알아야 해서 task.id와 st.id 두 값을 같이 보내요. */}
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

                {/* 전체 숨기기가 꺼져 있고 완료한 일이 있을 때만 '완료됨' 묶음이 보여요. 체크를 되돌리면 다시 미완료로 옮겨져요. */}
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
                              onClick={() => onDeleteTask(task.id)}
                              aria-label={tr('{0} 삭제', task.title)}
                              className="opacity-0 group-hover:opacity-100 w-6 h-6 rounded-full flex items-center justify-center text-light-on-surface-variant hover:text-light-error dark:hover:text-dark-error transition-opacity shrink-0"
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

          {/* 전체 보기이거나 새 목록을 만드는 중에 표시해요. newListOpen이 참이면 여는 버튼 자리에 입력 양식을 넣어요. */}
          {(activeListFilter === 'all' || newListOpen) && (
            <div className="w-full md:w-[280px] shrink-0">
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
                    {/* 목록 색 옵션 세 개를 배열로 준비해 버튼 세 개를 만들어요. 부모는 이 색을 빠른 추가의 기본 에너지 분류에도 써요. */}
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
                      className="px-3 py-1 rounded-full font-label text-label-sm text-light-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high whitespace-nowrap shrink-0"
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
