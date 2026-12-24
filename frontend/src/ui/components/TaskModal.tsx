import { useCreatePopup } from './useCreatePopup';
import { finishTitle, useMobileDialog } from './useMobileDialog';
import { CreateTabs, type CreateOptions } from './CreatePopup';
import { DeadlineBalance, type BalanceProps } from './DeadlineBalance';
import { TimeSelect } from './TimeSelect';
import React, { useEffect, useRef, useState } from 'react';
import { ddayBadgeClass, getDDay } from '../../dday';
import { LAYER_CONFIGS } from '../data/seedEvents';
import { type EnergyLayer, type TaskItem, type TaskList, type TaskSubtask } from '../types/calendar';
import { tr } from '../../i18n';
import { useEditorGuard } from '../../useEditorGuard';
import { useNetworkStatus } from '../../useNetworkStatus';
import { getCurrentUserId } from '../../api';
import { confirmTaskDelete } from '../confirmTaskDelete';

interface TaskModalProps extends CreateOptions, BalanceProps {
  isOpen: boolean;
  isMobile?: boolean;
  initialTask: TaskItem | null;
  taskLists: TaskList[];
  defaultListId: string;
  defaultDate: string;
  defaultTitle?: string;
  onClose: () => void;
  onSave: (taskData: Omit<TaskItem, 'id' | 'createdAt'>, existingId?: string) => Promise<boolean | string> | void;
  onDelete?: (taskId: string) => void;
  hideDDay?: boolean;
  // 월간 달력에서 연 새 할 일은 누른 날짜를 마감일로 켜 둔다.
  dueByDefault?: boolean;
}

export const TaskModal: React.FC<TaskModalProps> = ({ isOpen, ...props }) => {
  if (!isOpen) return null;
  return <TaskForm key={props.initialTask?.id} {...props} />;
};

const TaskForm: React.FC<Omit<TaskModalProps, 'isOpen'>> = ({
  initialTask, anchorDate, anchorHour, switchKind,
  taskLists,
  defaultListId,
  defaultDate,
  defaultTitle = '',
  onClose,
  onSave,
  onDelete,
  hideDDay = false,
  dueByDefault = false,
  isMobile = false,
  ...balance
}) => {
  const anchored = Boolean(anchorDate);
  const popup = useCreatePopup(isMobile ? undefined : anchorDate, anchorHour);
  const frame = useRef<HTMLDivElement>(null);
  const titleInput = useRef<HTMLInputElement>(null);
  useMobileDialog(isMobile, popup, frame);
  const [dueTime, setDueTime] = useState(initialTask?.dueTime ?? '');
  const [title, setTitle] = useState(initialTask?.title ?? defaultTitle);
  const [listId, setListId] = useState(initialTask?.listId ?? (defaultListId || taskLists[0]?.id || 'list-focus'));
  const [notes, setNotes] = useState(initialTask?.notes ?? '');
  const [dueDate, setDueDate] = useState(initialTask?.dueDate || defaultDate);
  const [hasDueDate, setHasDueDate] = useState(Boolean(initialTask ? initialTask.dueDate : dueByDefault));
  const [layer, setLayer] = useState<EnergyLayer>(initialTask?.layer ?? 'focus');
  const [spoonText, setSpoonText] = useState(String(initialTask?.spoons ?? 1.5));
  const spoons = Number(spoonText);
  const [spoonError, setSpoonError] = useState(false);
  const [starred, setStarred] = useState(initialTask?.starred ?? false);
  const [subtasks, setSubtasks] = useState<TaskSubtask[]>(initialTask?.subtasks ?? []);
  const [newSubtaskTitle, setNewSubtaskTitle] = useState('');
  const [saveError, setSaveError] = useState('');
  const [saving, setSaving] = useState(false);
  const lock = useRef(false);
  const active = useRef(true);
  useEffect(() => {
    active.current = true;
    return () => { active.current = false; };
  }, []);
  const feedback = useRef<HTMLParagraphElement>(null);
  const focused = useRef<HTMLElement | null>(null);
  useEffect(() => {
    if (!saveError) return;
    feedback.current?.scrollIntoView?.({ block: 'nearest' });
    // 저장하는 동안 입력을 잠그면 초점이 창 밖으로 나가 Esc가 듣지 않는다.
    if (document.activeElement === document.body) focused.current?.focus();
  }, [saveError]);
  const online = useNetworkStatus().online;
  const composing = useRef(false);
  const pendingEnter = useRef(false);

  const draft = JSON.stringify({
    listId, notes, dueTime: hasDueDate && dueTime, dueDate: hasDueDate ? dueDate : null, layer, spoons, starred, subtasks, newSubtaskTitle,
  });
  const [original] = useState(draft);
  const titleChanged = title !== (initialTask?.title ?? '');
  const dismiss = useEditorGuard(titleChanged || draft !== original, onClose, lock);

  const handleAddSubtask = () => {
    const trimmed = newSubtaskTitle.trim();
    if (!trimmed) return subtasks;
    const next = [
      ...subtasks,
      { id: `st-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`, title: trimmed, completed: false },
    ];
    setSubtasks(next);
    setNewSubtaskTitle('');
    return next;
  };

  const chooseSpoons = (text: string) => {
    setSpoonText(text);
    setSpoonError(false);
  };

  // 할 일은 개인 집중과 협업만 고른다. 예전에 회복으로 만든 할 일을 열 때만 회복 칸을 남겨 값이 바뀌지 않게 한다.
  const layerChoices = LAYER_CONFIGS.filter(cfg => cfg.id !== 'recovery' || initialTask?.layer === 'recovery');

  const handleLayerSelect = (nextLayer: EnergyLayer) => {
    setLayer(nextLayer);
    if (nextLayer === 'recovery' && spoons > 0) chooseSpoons('-1.5');
    if (nextLayer !== 'recovery' && spoons < 0) chooseSpoons(nextLayer === 'focus' ? '2' : '1.5');
  };

  const handleDelete = async () => {
    if (!initialTask || !onDelete || lock.current) return;
    const owner = getCurrentUserId();
    if (!await confirmTaskDelete(initialTask.title) || !active.current || owner !== getCurrentUserId()) return;
    onDelete(initialTask.id);
    onClose();
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = title.trim();
    if (lock.current) return;
    if (!trimmed) {
      setSaveError(tr('할 일 제목을 적어 주세요.'));
      return;
    }
    if (!online) {
      setSaveError(tr('오프라인 상태라 저장하지 못했어요. 입력한 내용은 그대로 두었어요. 연결이 돌아오면 다시 시도해 주세요.'));
      return;
    }
    const steps = handleAddSubtask();
    focused.current = document.activeElement as HTMLElement | null;
    lock.current = true;
    setSaving(true);
    setSaveError('');
    const saved = await Promise.resolve(onSave(
      {
        listId,
        title: trimmed,
        notes: notes.trim(),
        dueTime: hasDueDate && dueDate && dueTime ? dueTime : undefined,
        dueDate: hasDueDate ? dueDate : undefined,
        layer,
        spoons,
        completed: initialTask?.completed ?? false,
        starred,
        subtasks: steps,
      },
      initialTask?.id
    )).catch(() => false);
    if (!active.current) return;
    // 창이 실제로 사라지기 전에 Enter가 또 들어오면 두 개가 생기므로, 저장했으면 잠근 채로 닫는다.
    if (saved !== false && typeof saved !== 'string') {
      onClose();
      return;
    }
    lock.current = false;
    setSaving(false);
    setSaveError(saved || tr('할 일을 저장하지 못했어요. 입력한 내용은 그대로예요. 다시 시도해 주세요.'));
  };

  return (
    <div
      ref={frame}
      onClick={dismiss}
      onKeyDown={(e) => {
        if (e.key === 'Escape' && !e.nativeEvent.isComposing) {
          e.stopPropagation();
          dismiss();
        }
      }}
      className={`fixed inset-0 z-50 flex items-center justify-center p-4 ${anchored ? '' : 'bg-light-on-surface/40 dark:bg-black/60 animate-backdrop-enter'}`}
    >
      <div
        onClick={(e) => {
          e.stopPropagation();
          if (isMobile && e.target !== titleInput.current) titleInput.current?.blur();
        }}
        ref={popup}
        tabIndex={isMobile ? -1 : undefined}
        style={isMobile ? { maxHeight: '100%' } : undefined}
        role="dialog"
        aria-modal="true"
        aria-label={initialTask ? tr('할 일 수정') : tr('새 할 일')}
        className="create-popup w-full max-w-md rounded-lg bg-light-surface dark:bg-dark-surface border border-light-outline-variant dark:border-dark-outline-variant shadow-xl p-gutter-lg flex flex-col gap-gutter-md max-h-[90vh] overflow-y-auto animate-modal-enter"
      >
        <div className="flex items-center justify-between">
          <h2 className="font-headline text-sm font-semibold text-light-on-surface dark:text-dark-on-surface">
            {initialTask ? tr('할 일 수정') : tr('새 할 일')}
          </h2>
          <div className="flex items-center gap-1">
            {initialTask && onDelete && (
              <button
                type="button"
                onClick={() => void handleDelete()}
                disabled={saving}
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

        <form onSubmit={handleSubmit} aria-busy={saving}>
          {/* 응답을 기다리는 동안 더 쓴 글은 창이 닫힐 때 사라지므로 잠가 둔다. */}
          <fieldset disabled={saving} className="flex min-w-0 flex-col gap-gutter-md">
          <div className="flex flex-col gap-1.5">
            <label htmlFor="task-title" className="sr-only font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
              {tr('할 일 제목')}
            </label>
            <div className="flex items-center gap-2">
              <input
                id="task-title"
                ref={titleInput}
                type="text"
                required
                autoFocus={!isMobile}
                enterKeyHint={isMobile ? 'done' : undefined}
                onKeyDown={isMobile ? finishTitle : undefined}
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

          <CreateTabs task confirmSwitch={saving || draft !== original} switchKind={switchKind} title={title} date={hasDueDate ? dueDate : defaultDate} />
          <div className="create-dates grid grid-cols-2 gap-3">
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
                <label htmlFor="task-deadline" className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
                  {tr('마감일')}
                </label>
                <label className="flex items-center gap-1 cursor-pointer font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                  <input
                    type="checkbox"
                    id="task-deadline"
                    checked={hasDueDate}
                    onChange={(e) => setHasDueDate(e.target.checked)}
                    className="w-3.5 h-3.5 rounded-sm border-light-outline text-light-primary"
                  />
                  <span>{tr('설정##마감일')}</span>
                </label>
              </div>
              {hasDueDate ? <input
                id="task-due"
                aria-label={tr('마감일')}
                required
                type="date"
                min={dueDate === initialTask?.dueDate ? undefined : "1900-01-01"}
                max={dueDate === initialTask?.dueDate ? undefined : "2999-12-31"}
                value={dueDate}
                onChange={(e) => setDueDate(e.target.value)}
                className="w-full px-2.5 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-mono text-mono-md"
              /> : (
                <button type="button" onClick={() => setHasDueDate(true)}
                  className="flex items-center gap-2 rounded-lg bg-current/5 px-2.5 min-h-[2.35rem] text-sm">
                  <span className="material-symbols-outlined text-[18px]" aria-hidden="true">add</span>
                  {tr('마감일 없음')}
                </button>
              )}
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

          {hasDueDate && dueDate && <label className="flex items-center gap-3 text-sm">
            <span className="material-symbols-outlined shrink-0" aria-hidden="true">schedule</span>
            <span className="shrink-0">{tr('마감 시각')}</span>
            <TimeSelect label={tr('마감 시각')} value={dueTime} onChange={setDueTime} empty={tr('하루 종일')} />
          </label>}
          {hasDueDate && !initialTask?.completed && dueDate >= '1900-01-01' && dueDate <= '2999-12-31' && (
            <DeadlineBalance {...balance} dueDate={dueDate} editingId={initialTask?.id} spoons={spoons} onPick={setDueDate} />
          )}
          <details open={Boolean(initialTask?.subtasks.length)}>
            <summary>{tr('에너지 및 세부 단계')}</summary>
          <div className="energy-row grid grid-cols-3 gap-2 items-end">
            <div className="col-span-2 flex flex-col gap-1.5">
              <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
                {tr('에너지 유형')}
              </span>
              <div className={`energy-kinds grid ${layerChoices.length === 3 ? "grid-cols-3" : "grid-cols-2"} gap-1.5`}>
                {layerChoices.map((cfg) => {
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
                {tr('예상 부하 ({0})', layer === 'recovery' ? '-' : '+')}
              </label>
              <input
                id="task-spoons"
                type="number"
                required
                step="0.5"
                min="-10"
                max="10"
                value={spoonText}
                onChange={(e) => chooseSpoons(e.target.value)}
                onInvalid={(e) => {
                  // 접힌 칸에는 브라우저가 초점을 줄 수 없어 저장 버튼이 아무 반응도 하지 않는다.
                  e.preventDefault();
                  e.currentTarget.closest('details')!.open = true;
                  e.currentTarget.focus();
                  setSpoonError(true);
                }}
                aria-invalid={spoonError}
                aria-describedby={spoonError ? 'task-spoons-error' : undefined}
                className="w-full px-2.5 py-1.5 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-mono text-mono-md tabular-nums"
              />
            </div>
          </div>
          {spoonError && <p id="task-spoons-error" role="alert" className="font-body text-body-sm text-light-error dark:text-dark-error">
            {tr('예상 부하는 -10부터 10까지 0.5 단위로 적어 주세요.')}
          </p>}

          <div className="flex flex-col gap-2">
            <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
              {tr('세부 단계 ({0}/{1})', subtasks.filter((s) => s.completed).length, subtasks.length)}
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
                      aria-label={tr('단계 삭제')}
                      className="w-6 h-6 rounded-full flex items-center justify-center text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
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
                className="flex-1 min-w-0 px-3 py-1.5 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-sm focus:outline-none focus:ring-2 focus:ring-light-primary"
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

          </details>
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

          <div className="create-actions flex flex-wrap items-center justify-end gap-2 pt-2">
            {saveError && <p ref={feedback} role="alert" className="w-full font-body text-body-sm text-light-error dark:text-dark-error">{saveError}</p>}
            <button
              type="button"
              onClick={dismiss}
              className="px-4 py-2 rounded-full border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-label text-label-md hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-low transition-all duration-200 active:scale-[0.97] whitespace-nowrap shrink-0"
            >
              {tr('취소')}
            </button>
            <button
              type="submit"
              disabled={saving}
              className="disabled:opacity-50 px-5 py-2 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-md hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover transition-all duration-200 active:scale-[0.97] whitespace-nowrap shrink-0"
            >
              {saving ? tr('저장 중…') : initialTask ? tr('저장') : tr('할 일 추가')}
            </button>
          </div>
          </fieldset>
        </form>
      </div>
    </div>
  );
};
