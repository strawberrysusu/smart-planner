// 이 파일 한눈에 보기: TaskModal.tsx
// 할 일 탭에서 '새 할 일'이나 기존 할 일 제목을 눌렀을 때 열리는 창이에요.
// 예를 들어 '면접 준비'를 쓰고 세부 단계에 '기업 조사'를 추가한 뒤 저장해 보세요.
// 첫 입력은 title에, 단계 목록은 subtasks에 들어가요. handleSubmit이 둘을 묶어서 onSave에 넘겨요.
// 이 함수는 PlannerApp.tsx의 handleSaveTask와 연결돼요. 할 일은 서버 /api/tasks 에 저장되고,
// 이 기기에는 서버에 닿지 못할 때를 대비한 대비본만 남겨요.
// 서버 계정에 저장되는 달력 일정 창은 EventModal.tsx예요. 저장 방식이 궁금하면 두 파일의 onSave를 비교해 보세요.

import React, { useRef, useState } from 'react';
import { ddayBadgeClass, getDDay } from '../../dday';
import { LAYER_CONFIGS } from '../data/seedEvents';
import { type EnergyLayer, type TaskItem, type TaskList, type TaskSubtask } from '../types/calendar';
import { tr } from '../../i18n';
import { useEditorGuard } from '../../useEditorGuard';
import { useNetworkStatus } from '../../useNetworkStatus';

// props는 부모가 창에 넘기는 재료예요. initialTask가 null이면 새 할 일이고 기존 내용이 있으면 수정이에요.
// onSave의 Omit은 id와 처음 만든 시각을 뺀 나머지 칸을 요구해요. 두 칸은 부모가 만들거나 기존 값을 유지해요.
interface TaskModalProps {
  isOpen: boolean;
  initialTask: TaskItem | null;
  taskLists: TaskList[];
  defaultListId: string;
  defaultDate: string;
  defaultTitle?: string;
  onClose: () => void;
  onSave: (taskData: Omit<TaskItem, 'id' | 'createdAt'>, existingId?: string) => void;
  onDelete?: (taskId: string) => void;
  /** D-DAY 미리보기를 숨길지 (마감일 날짜 입력은 그대로 둬요) */
  hideDDay?: boolean;
}

// 창을 닫으면 편집 폼도 사라져요. 다시 열거나 다른 할 일을 고르면 자기 내용으로 새 폼을 시작해요.
// 같은 할 일을 편집하는 동안에는 부모가 다시 그려져도 입력한 글과 초점이 그대로 남아요.
export const TaskModal: React.FC<TaskModalProps> = ({ isOpen, ...props }) => {
  if (!isOpen) return null;
  return <TaskForm key={props.initialTask?.id} {...props} />;
};

const TaskForm: React.FC<Omit<TaskModalProps, 'isOpen'>> = ({
  initialTask,
  taskLists,
  defaultListId,
  defaultDate,
  defaultTitle = '',
  onClose,
  onSave,
  onDelete,
  hideDDay = false,
}) => {
  // useState는 지금 기억하는 값과 그 값을 바꿀 함수를 한 쌍으로 줘요. 제목에 글자를 입력할 때마다 setTitle로 다음 화면에 반영해요.
  // ?.는 원래 할 일이 있을 때만 해당 칸을 읽어요. ?? 뒤에는 새 할 일에 쓸 기본값을 적어요.
  const [title, setTitle] = useState(initialTask?.title ?? defaultTitle);
  const [listId, setListId] = useState(initialTask?.listId ?? (defaultListId || taskLists[0]?.id || 'list-focus'));
  const [notes, setNotes] = useState(initialTask?.notes ?? '');
  // 날짜와 마감일 사용 여부를 따로 보관해요. 설정을 잠시 껐다 켜도 입력하던 날짜를 기억할 수 있어요.
  const [dueDate, setDueDate] = useState(initialTask?.dueDate || defaultDate);
  const [hasDueDate, setHasDueDate] = useState(initialTask ? Boolean(initialTask.dueDate) : true);
  const [layer, setLayer] = useState<EnergyLayer>(initialTask?.layer ?? 'focus');
  const [spoons, setSpoons] = useState(initialTask?.spoons ?? 1.5);
  const [starred, setStarred] = useState(initialTask?.starred ?? false);
  // subtasks는 이미 추가한 작은 일 목록, newSubtaskTitle은 아직 그 아래 입력 중인 글자예요.
  const [subtasks, setSubtasks] = useState<TaskSubtask[]>(initialTask?.subtasks ?? []);
  const [newSubtaskTitle, setNewSubtaskTitle] = useState('');
  const [offlineError, setOfflineError] = useState('');
  const online = useNetworkStatus().online;
  const composing = useRef(false);
  const pendingEnter = useRef(false);

  // 열린 시점의 값과 비교해요. 단계 체크를 되돌리면 묻지 않고, 추가하기 전 입력한 단계도 보호해요.
  const draft = JSON.stringify({
    title, listId, notes, dueDate: hasDueDate ? dueDate : null, layer, spoons, starred, subtasks, newSubtaskTitle,
  });
  const [original] = useState(draft);
  const dismiss = useEditorGuard(draft !== original, onClose);

  // 세부 단계의 앞뒤 공백을 떼고 내용이 없으면 무시해요. ...prev는 기존 항목을 새 배열에 펼치고 마지막에 새 단계를 넣어요.
  // 시간과 임의 숫자로 임시 번호를 만들어 제목이 같은 두 단계도 구별해요. 추가한 뒤 단계 입력 칸을 비워요.
  const handleAddSubtask = () => {
    const trimmed = newSubtaskTitle.trim();
    if (!trimmed) return;
    setSubtasks((prev) => [
      ...prev,
      { id: `st-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`, title: trimmed, completed: false },
    ]);
    setNewSubtaskTitle('');
  };

  // 회복을 고르면 기존 양수는 -1.5로, 회복에서 집중으로 바꿀 때 기존 음수는 2로 바꿔요.
  // 클릭 시 기본값을 맞추는 동작이라 사용자가 나중에 숫자를 직접 고치는 것은 별개예요.
  const handleLayerSelect = (nextLayer: EnergyLayer) => {
    setLayer(nextLayer);
    if (nextLayer === 'recovery' && spoons > 0) setSpoons(-1.5);
    if (nextLayer !== 'recovery' && spoons < 0) setSpoons(nextLayer === 'focus' ? 2 : 1.5);
  };

  // 입력 창을 제출할 때 호출해요. preventDefault는 페이지가 이동하는 기본 동작을 막아요.
  // 제목이 공백뿐이면 여기서 멈춰요. 저장 가능한 경우에만 onSave를 호출하고 창을 닫아요.
  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = title.trim();
    if (!trimmed) return;
    if (!online) {
      setOfflineError(tr('오프라인 상태라 저장하지 못했어요. 입력한 내용은 그대로 두었어요. 연결이 돌아오면 다시 시도해 주세요.'));
      return;
    }
    setOfflineError('');
    onSave(
      {
        listId,
        title: trimmed,
        notes: notes.trim(),
        // 마감일을 껐다면 undefined로 둬요. 기존 할 일의 완료 여부는 유지하고 새 할 일은 미완료로 시작해요.
        dueDate: hasDueDate ? dueDate : undefined,
        layer,
        spoons: Number(spoons),
        completed: initialTask?.completed ?? false,
        starred,
        subtasks,
      },
      initialTask?.id
    );
    onClose();
  };

  // 입력 창 안의 클릭은 stopPropagation으로 배경까지 전달되지 않게 해요.
  return (
    <div
      onClick={dismiss}
      onKeyDown={(e) => {
        if (e.key === 'Escape' && !e.nativeEvent.isComposing) {
          e.stopPropagation();
          dismiss();
        }
      }}
      className="fixed inset-0 z-50 bg-light-on-surface/40 dark:bg-black/60 flex items-center justify-center p-4 animate-backdrop-enter"
    >
      <div
        onClick={(e) => e.stopPropagation()}
        role="dialog"
        aria-modal="true"
        aria-label={initialTask ? tr('할 일 수정') : tr('새 할 일')}
        className="w-full max-w-md rounded-lg bg-light-surface dark:bg-dark-surface border border-light-outline-variant dark:border-dark-outline-variant shadow-xl p-gutter-lg flex flex-col gap-gutter-md max-h-[90vh] overflow-y-auto animate-modal-enter"
      >
        <div className="flex items-center justify-between">
          <h2 className="font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface">
            {initialTask ? tr('할 일 수정') : tr('새 할 일')}
          </h2>
          <div className="flex items-center gap-1">
            {/* 기존 할 일이고 부모가 삭제 동작도 넘긴 경우에만 지우는 버튼이 나와요. 즉시 번호를 전달하고 닫아요. */}
            {initialTask && onDelete && (
              <button
                type="button"
                onClick={() => {
                  onDelete(initialTask.id);
                  onClose();
                }}
                aria-label={tr('할 일 삭제')}
                className="w-8 h-8 rounded-full flex items-center justify-center text-light-error dark:text-dark-error hover:bg-light-error-container dark:hover:bg-dark-error-container"
              >
                <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                  delete
                </span>
              </button>
            )}
            <button
              type="button"
              onClick={dismiss}
              aria-label={tr('닫기')}
              className="w-8 h-8 rounded-full flex items-center justify-center text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
            >
              <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                close
              </span>
            </button>
          </div>
        </div>

        <form onSubmit={handleSubmit} className="flex flex-col gap-gutter-md">
          {offlineError && <p role="alert" className="font-body text-body-sm text-light-error dark:text-dark-error">{offlineError}</p>}
          <div className="flex flex-col gap-1.5">
            <label htmlFor="task-title" className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
              {tr('할 일 제목')}
            </label>
            <div className="flex items-center gap-2">
              <input
                id="task-title"
                type="text"
                required
                autoFocus
                maxLength={200}
                value={title}
                onChange={(e) => setTitle(e.target.value)}
                placeholder={tr('예: 주간 스프린트 회의록 정리')}
                className="flex-1 px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md focus:outline-none focus:ring-2 focus:ring-light-primary dark:focus:ring-dark-primary"
              />
              <button
                type="button"
                onClick={() => setStarred((prev) => !prev)}
                aria-label={starred ? tr('중요 표시 해제') : tr('중요 표시')}
                className={`w-10 h-10 rounded-full border border-light-outline-variant dark:border-dark-outline-variant flex items-center justify-center transition-colors shrink-0 ${
                  starred
                    ? 'bg-light-secondary-soft dark:bg-dark-secondary-soft text-light-secondary dark:text-dark-secondary'
                    : 'text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-low'
                }`}
              >
                <span
                  className={`material-symbols-outlined text-[18px] ${starred ? 'material-symbols-filled' : ''}`}
                  aria-hidden="true"
                >
                  star
                </span>
              </button>
            </div>
          </div>

          {/* 목록을 고르면 listId에 해당 번호가 들어가요. 마감일을 쓸지 묻는 체크 상자는 글자 대신 checked로 참·거짓을 받아요. */}
          <div className="grid grid-cols-2 gap-3">
            <div className="flex flex-col gap-1.5">
              <label htmlFor="task-list" className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
                {tr('목록')}
              </label>
              <select
                id="task-list"
                value={listId}
                onChange={(e) => setListId(e.target.value)}
                className="w-full px-2.5 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md focus:outline-none focus:ring-2 focus:ring-light-primary"
              >
                {taskLists.map((list) => (
                  <option key={list.id} value={list.id}>
                    {list.title}
                  </option>
                ))}
              </select>
            </div>

            <div className="flex flex-col gap-1.5">
              <div className="flex items-center justify-between">
                <label htmlFor="task-due" className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
                  {tr('마감일')}
                </label>
                <label className="flex items-center gap-1 cursor-pointer font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                  <input
                    type="checkbox"
                    checked={hasDueDate}
                    onChange={(e) => setHasDueDate(e.target.checked)}
                    className="w-3.5 h-3.5 rounded-sm border-light-outline text-light-primary"
                  />
                  <span>{tr('설정##마감일')}</span>
                </label>
              </div>
              <input
                id="task-due"
                type="date"
                min={dueDate === initialTask?.dueDate ? undefined : "1900-01-01"}
                max={dueDate === initialTask?.dueDate ? undefined : "2999-12-31"}
                disabled={!hasDueDate}
                value={dueDate}
                onChange={(e) => setDueDate(e.target.value)}
                className="w-full px-2.5 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-mono text-mono-md disabled:opacity-50"
              />
              {!hideDDay && hasDueDate && dueDate && (() => {
                const dday = getDDay(dueDate);
                return (
                  <p className="m-0 flex items-center gap-1.5 font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                    <span
                      className={`inline-flex items-center rounded-full px-1.5 py-0.5 font-mono text-[0.6875rem] font-semibold ${ddayBadgeClass(
                        dday.tone
                      )}`}
                    >
                      {dday.label}
                    </span>
                    <span>{dday.caption}</span>
                  </p>
                );
              })()}
            </div>
          </div>

          {/* ../data/seedEvents.ts에서 분류를 꺼내 버튼을 하나씩 만들어요. 선택에 따라 예상 부담인 스푼의 기본값을 조절해요. */}
          <div className="grid grid-cols-3 gap-2 items-end">
            <div className="col-span-2 flex flex-col gap-1.5">
              <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
                {tr('에너지 유형')}
              </span>
              <div className="grid grid-cols-3 gap-1.5">
                {LAYER_CONFIGS.map((cfg) => {
                  const active = layer === cfg.id;
                  return (
                    <button
                      key={cfg.id}
                      type="button"
                      onClick={() => handleLayerSelect(cfg.id)}
                      className={`px-2 py-1.5 rounded border font-label text-label-sm whitespace-nowrap transition-colors ${
                        active
                          ? 'bg-light-primary-soft dark:bg-dark-primary-soft text-light-on-primary-soft dark:text-dark-on-primary-soft border-light-primary dark:border-dark-primary'
                          : 'bg-light-surface-container-lowest dark:bg-dark-surface-container-low border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface-variant dark:text-dark-on-surface-variant'
                      }`}
                    >
                      {tr(cfg.label)}
                    </button>
                  );
                })}
              </div>
            </div>

            <div className="flex flex-col gap-1.5">
              <label htmlFor="task-spoons" className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
                {tr('이슬 ({0})', layer === 'recovery' ? '-' : '+')}
              </label>
              {/* 숫자 칸도 읽을 때는 글자여서 parseFloat로 소수로 바꿔요. 비어 있으면 0을 써요. 허용 범위는 -10에서 10까지 0.5 단위예요. */}
              <input
                id="task-spoons"
                type="number"
                step="0.5"
                min="-10"
                max="10"
                value={spoons}
                onChange={(e) => setSpoons(parseFloat(e.target.value) || 0)}
                className="w-full px-2.5 py-1.5 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-mono text-mono-md tabular-nums"
              />
            </div>
          </div>

          {/* 세부 단계에서 완료한 것만 filter로 남기고 length로 세요. 예를 들어 두 개 중 하나에 체크하면 1/2가 돼요. */}
          <div className="flex flex-col gap-2">
            <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
              {tr('세부 단계 ({0}/{1})', subtasks.filter((s) => s.completed).length, subtasks.length)}
            </span>
            {subtasks.length > 0 && (
              <div className="flex flex-col gap-1.5">
                {/* map으로 같은 번호의 단계만 복사해 완료 표시를 뒤집어요. 단계 삭제는 filter로 그 번호를 제외해요. */}
                {subtasks.map((st) => (
                  <div key={st.id} className="flex items-center gap-2">
                    <input
                      type="checkbox"
                      checked={st.completed}
                      onChange={() =>
                        setSubtasks((prev) =>
                          prev.map((item) =>
                            item.id === st.id ? { ...item, completed: !item.completed } : item
                          )
                        )
                      }
                      className="w-4 h-4 rounded-sm border-light-outline text-light-primary"
                    />
                    <span
                      className={`flex-1 font-body text-body-sm ${
                        st.completed
                          ? 'line-through text-light-on-surface-variant dark:text-dark-on-surface-variant'
                          : 'text-light-on-surface dark:text-dark-on-surface'
                      }`}
                    >
                      {st.title}
                    </span>
                      <button
                      type="button"
                      onClick={() => setSubtasks((prev) => prev.filter((item) => item.id !== st.id))}
                      aria-label={tr('단계 삭제')}
                      className="w-6 h-6 rounded-full flex items-center justify-center text-light-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
                    >
                      <span className="material-symbols-outlined text-[14px]" aria-hidden="true">
                        close
                      </span>
                    </button>
                  </div>
                ))}
              </div>
            )}
            <div className="flex items-center gap-2">
              {/* 여기서 Enter는 큰 할 일 전체를 제출하지 않게 막고 세부 단계 한 개만 추가해요. 아직 최종 저장 전이에요. */}
              <input
                type="text"
                maxLength={120}
                value={newSubtaskTitle}
                onChange={(e) => setNewSubtaskTitle(e.target.value)}
                onCompositionStart={() => { composing.current = true; }}
                onCompositionEnd={() => { composing.current = false; }}
                onBlur={() => {
                  composing.current = false;
                  pendingEnter.current = false;
                }}
                onKeyDown={(e) => {
                  if (e.key !== 'Enter') return;
                  e.preventDefault();
                  if (composing.current || e.nativeEvent.isComposing || e.nativeEvent.keyCode === 229) {
                    pendingEnter.current = true;
                    return;
                  }
                  if (!e.repeat && !pendingEnter.current) handleAddSubtask();
                }}
                onKeyUp={(e) => {
                  if (e.key !== 'Enter' || !pendingEnter.current) return;
                  pendingEnter.current = false;
                  if (!composing.current && !e.nativeEvent.isComposing) handleAddSubtask();
                }}
                placeholder={tr('세부 단계를 입력하고 Enter를 누르세요...')}
                className="flex-1 px-3 py-1.5 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-sm focus:outline-none focus:ring-2 focus:ring-light-primary"
              />
              <button
                type="button"
                onClick={handleAddSubtask}
                className="px-3 py-1.5 rounded-full border border-light-outline-variant dark:border-dark-outline-variant font-label text-label-sm text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-low whitespace-nowrap shrink-0"
              >
                {tr('추가')}
              </button>
            </div>
          </div>

          {/* 여러 줄 입력 칸의 값을 notes에 기억해요. 제목이나 단계처럼 아래 저장 버튼을 누를 때 함께 전달해요. */}
          <div className="flex flex-col gap-1.5">
            <label htmlFor="task-notes" className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
              {tr('메모')}
            </label>
            <textarea
              id="task-notes"
              rows={2}
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
              placeholder={tr('참고할 내용이나 메모를 입력하세요.')}
              className="w-full px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md focus:outline-none focus:ring-2 focus:ring-light-primary resize-none"
            />
          </div>

          <div className="flex items-center justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={dismiss}
              className="px-4 py-2 rounded-full border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-label text-label-md hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-low transition-all duration-200 active:scale-[0.97] whitespace-nowrap shrink-0"
            >
              {tr('취소')}
            </button>
            {/* submit 버튼이라 위쪽 form의 onSubmit에서 handleSubmit으로 이어져요. */}
            <button
              type="submit"
              className="px-5 py-2 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-md hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover transition-all duration-200 active:scale-[0.97] whitespace-nowrap shrink-0"
            >
              {initialTask ? tr('저장') : tr('할 일 추가')}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
