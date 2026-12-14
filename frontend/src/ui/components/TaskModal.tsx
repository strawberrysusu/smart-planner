import React, { useEffect, useState } from 'react';
import { ddayBadgeClass, getDDay } from '../../dday';
import { LAYER_CONFIGS } from '../data/seedEvents';
import { type EnergyLayer, type TaskItem, type TaskList, type TaskSubtask } from '../types/calendar';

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
}

export const TaskModal: React.FC<TaskModalProps> = ({
  isOpen,
  initialTask,
  taskLists,
  defaultListId,
  defaultDate,
  defaultTitle = '',
  onClose,
  onSave,
  onDelete,
}) => {
  const [title, setTitle] = useState('');
  const [listId, setListId] = useState(defaultListId);
  const [notes, setNotes] = useState('');
  const [dueDate, setDueDate] = useState(defaultDate);
  const [hasDueDate, setHasDueDate] = useState(true);
  const [layer, setLayer] = useState<EnergyLayer>('focus');
  const [spoons, setSpoons] = useState<number>(1.5);
  const [starred, setStarred] = useState(false);
  const [subtasks, setSubtasks] = useState<TaskSubtask[]>([]);
  const [newSubtaskTitle, setNewSubtaskTitle] = useState('');

  useEffect(() => {
    if (!isOpen) return;
    if (initialTask) {
      setTitle(initialTask.title);
      setListId(initialTask.listId);
      setNotes(initialTask.notes);
      setHasDueDate(Boolean(initialTask.dueDate));
      setDueDate(initialTask.dueDate || defaultDate);
      setLayer(initialTask.layer);
      setSpoons(initialTask.spoons);
      setStarred(initialTask.starred);
      setSubtasks(initialTask.subtasks);
      setNewSubtaskTitle('');
    } else {
      setTitle(defaultTitle);
      setListId(defaultListId || taskLists[0]?.id || 'list-focus');
      setNotes('');
      setHasDueDate(true);
      setDueDate(defaultDate);
      setLayer('focus');
      setSpoons(1.5);
      setStarred(false);
      setSubtasks([]);
      setNewSubtaskTitle('');
    }
  }, [isOpen, initialTask, defaultListId, defaultDate, defaultTitle, taskLists]);

  if (!isOpen) return null;

  const handleAddSubtask = () => {
    const trimmed = newSubtaskTitle.trim();
    if (!trimmed) return;
    setSubtasks((prev) => [
      ...prev,
      { id: `st-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`, title: trimmed, completed: false },
    ]);
    setNewSubtaskTitle('');
  };

  const handleLayerSelect = (nextLayer: EnergyLayer) => {
    setLayer(nextLayer);
    if (nextLayer === 'recovery' && spoons > 0) setSpoons(-1.5);
    if (nextLayer !== 'recovery' && spoons < 0) setSpoons(nextLayer === 'focus' ? 2 : 1.5);
  };

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = title.trim();
    if (!trimmed) return;
    onSave(
      {
        listId,
        title: trimmed,
        notes: notes.trim(),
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

  return (
    <div
      onClick={onClose}
      className="fixed inset-0 z-50 bg-light-on-surface/40 dark:bg-black/60 flex items-center justify-center p-4 animate-backdrop-enter"
    >
      <div
        onClick={(e) => e.stopPropagation()}
        role="dialog"
        aria-modal="true"
        aria-label={initialTask ? '할 일 수정' : '새 할 일'}
        className="w-full max-w-md rounded-lg bg-light-surface dark:bg-dark-surface border border-light-outline-variant dark:border-dark-outline-variant shadow-xl p-gutter-lg flex flex-col gap-gutter-md max-h-[90vh] overflow-y-auto animate-modal-enter"
      >
        <div className="flex items-center justify-between">
          <h2 className="font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface">
            {initialTask ? '할 일 수정' : '새 할 일'}
          </h2>
          <div className="flex items-center gap-1">
            {initialTask && onDelete && (
              <button
                type="button"
                onClick={() => {
                  onDelete(initialTask.id);
                  onClose();
                }}
                aria-label="할 일 삭제"
                className="w-8 h-8 rounded-full flex items-center justify-center text-light-error dark:text-dark-error hover:bg-light-error-container dark:hover:bg-dark-error-container"
              >
                <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                  delete
                </span>
              </button>
            )}
            <button
              type="button"
              onClick={onClose}
              aria-label="닫기"
              className="w-8 h-8 rounded-full flex items-center justify-center text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
            >
              <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                close
              </span>
            </button>
          </div>
        </div>

        <form onSubmit={handleSubmit} className="flex flex-col gap-gutter-md">
          {/* Title & Star */}
          <div className="flex flex-col gap-1.5">
            <label htmlFor="task-title" className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
              할 일 제목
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
                placeholder="예: 주간 스프린트 회의록 정리"
                className="flex-1 px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md focus:outline-none focus:ring-2 focus:ring-light-primary dark:focus:ring-dark-primary"
              />
              <button
                type="button"
                onClick={() => setStarred((prev) => !prev)}
                aria-label={starred ? '중요 표시 해제' : '중요 표시'}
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

          {/* List & Due Date */}
          <div className="grid grid-cols-2 gap-3">
            <div className="flex flex-col gap-1.5">
              <label htmlFor="task-list" className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
                목록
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
                  마감일
                </label>
                <label className="flex items-center gap-1 cursor-pointer font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                  <input
                    type="checkbox"
                    checked={hasDueDate}
                    onChange={(e) => setHasDueDate(e.target.checked)}
                    className="w-3.5 h-3.5 rounded-sm border-light-outline text-light-primary"
                  />
                  <span>설정</span>
                </label>
              </div>
              <input
                id="task-due"
                type="date"
                disabled={!hasDueDate}
                value={dueDate}
                onChange={(e) => setDueDate(e.target.value)}
                className="w-full px-2.5 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-mono text-mono-md disabled:opacity-50"
              />
              {hasDueDate && dueDate && (() => {
                const dday = getDDay(dueDate);
                return (
                  <p className="m-0 flex items-center gap-1.5 font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                    <span
                      className={`inline-flex items-center rounded-full px-1.5 py-0.5 font-mono text-[11px] font-semibold ${ddayBadgeClass(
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

          {/* Layer & Spoons */}
          <div className="grid grid-cols-3 gap-2 items-end">
            <div className="col-span-2 flex flex-col gap-1.5">
              <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
                에너지 유형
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
                      {cfg.label}
                    </button>
                  );
                })}
              </div>
            </div>

            <div className="flex flex-col gap-1.5">
              <label htmlFor="task-spoons" className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
                스푼 ({layer === 'recovery' ? '-' : '+'})
              </label>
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

          {/* Subtasks Editor */}
          <div className="flex flex-col gap-2">
            <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
              세부 단계 ({subtasks.filter((s) => s.completed).length}/{subtasks.length})
            </span>
            {subtasks.length > 0 && (
              <div className="flex flex-col gap-1.5">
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
                      aria-label="단계 삭제"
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
              <input
                type="text"
                maxLength={120}
                value={newSubtaskTitle}
                onChange={(e) => setNewSubtaskTitle(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter') {
                    e.preventDefault();
                    handleAddSubtask();
                  }
                }}
                placeholder="세부 단계를 입력하고 Enter를 누르세요..."
                className="flex-1 px-3 py-1.5 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-sm focus:outline-none focus:ring-2 focus:ring-light-primary"
              />
              <button
                type="button"
                onClick={handleAddSubtask}
                className="px-3 py-1.5 rounded-full border border-light-outline-variant dark:border-dark-outline-variant font-label text-label-sm text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-low whitespace-nowrap shrink-0"
              >
                추가
              </button>
            </div>
          </div>

          {/* Memo */}
          <div className="flex flex-col gap-1.5">
            <label htmlFor="task-notes" className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
              메모
            </label>
            <textarea
              id="task-notes"
              rows={2}
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
              placeholder="참고할 내용이나 메모를 입력하세요."
              className="w-full px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md focus:outline-none focus:ring-2 focus:ring-light-primary resize-none"
            />
          </div>

          <div className="flex items-center justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={onClose}
              className="px-4 py-2 rounded-full border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-label text-label-md hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-low transition-all duration-200 active:scale-[0.97] whitespace-nowrap shrink-0"
            >
              취소
            </button>
            <button
              type="submit"
              className="px-5 py-2 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-md hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover transition-all duration-200 active:scale-[0.97] whitespace-nowrap shrink-0"
            >
              {initialTask ? '저장' : '할 일 추가'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
