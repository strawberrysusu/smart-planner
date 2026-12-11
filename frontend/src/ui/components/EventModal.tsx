import React, { useEffect, useRef, useState } from 'react';
import { type CalendarCategoryConfig, type CalendarEvent } from '../types/calendar';
import { estimateSpoons, labelTheme } from '../data/calendarConfig';
import { minutesToTime, resolveEventCalendarId } from '../utils/calendarUtils';
import { addDays } from '../../dates';
import { REMIND_CHOICES } from '../../reminders';

interface EventModalProps {
  isOpen: boolean;
  initialEvent: CalendarEvent | null;
  defaultDate: string;
  defaultStartHour?: number;
  defaultTitle?: string;
  categories: CalendarCategoryConfig[];
  defaultCalendarId?: string | null;
  onClose: () => void;
  onSave: (eventData: Omit<CalendarEvent, 'id'>, existingId?: string) => boolean | void | Promise<boolean | void>;
}

// 열 때 한 번만 원본을 읽는다. 부모의 새 categories 배열이나 저장 응답이 초안을 덮지 않는다.
export const EventModal: React.FC<EventModalProps> = (props) => props.isOpen
  ? <EventForm key={props.initialEvent?.id ?? 'new'} {...props} />
  : null;

function initialFields({ initialEvent: ev, defaultDate, defaultStartHour = 10, defaultTitle = '', defaultCalendarId, categories }: EventModalProps) {
  const date = ev?.date ?? defaultDate;
  const rawEnd = ev?.sourceEndTime === undefined ? ev?.endTime : ev.sourceEndTime;
  const legacyNight = ev && !ev.isAllDay && rawEnd && rawEnd < ev.startTime;
  return {
    title: ev?.title ?? defaultTitle,
    date,
    endDate: ev?.endDate ?? (legacyNight ? addDays(date, 1) : date),
    isAllDay: Boolean(ev?.isAllDay),
    startTime: ev && !ev.isAllDay ? ev.startTime : String(defaultStartHour).padStart(2, '0') + ':00',
    endTime: ev && !ev.isAllDay ? rawEnd ?? '' : minutesToTime(defaultStartHour * 60 + 60),
    calendarId: ev ? resolveEventCalendarId(ev) : defaultCalendarId ?? categories[0]?.id ?? 'personal',
    privateToMe: Boolean(ev?.privateToMe),
    remindMinutes: ev?.remindMinutes ?? null,
    notes: ev?.notes ?? '',
  };
}

type Fields = ReturnType<typeof initialFields>;
const minDate = '1900-01-01';
const maxDate = '2999-12-31';

function rangeError({ date, endDate, startTime, endTime, isAllDay }: Fields): string {
  if (!date || !endDate) return '시작 날짜와 종료 날짜를 모두 선택해 주세요.';
  if ([date, endDate].some(d => d < minDate || d > maxDate)) return '1900년부터 2999년까지의 날짜를 선택해 주세요.';
  if (endDate < date) return '종료 날짜는 시작 날짜와 같거나 그 이후여야 해요.';
  if (endDate > addDays(date, 365)) return '시작일과 종료일을 포함해 최대 366일까지 저장할 수 있어요.';
  if (!isAllDay) {
    if (!startTime) return '시작 시각을 입력해 주세요.';
    if (date !== endDate && !endTime) return '여러 날짜에 걸친 일정은 종료 시각이 필요해요.';
    if (date === endDate && endTime && endTime <= startTime) return '같은 날에는 종료 시각이 시작 시각보다 늦어야 해요. 자정을 넘기면 종료 날짜를 바꿔 주세요.';
  }
  return '';
}

function EventForm(props: EventModalProps) {
  const { initialEvent, categories, onClose, onSave } = props;
  const [original] = useState(() => initialFields(props));
  const [fields, setFields] = useState(original);
  const { title, date, endDate, startTime, endTime, isAllDay, calendarId, privateToMe, remindMinutes, notes } = fields;
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState('');
  const lock = useRef(false);
  const active = useRef(true);
  useEffect(() => {
    active.current = true;
    return () => { active.current = false; };
  }, []);

  function change(patch: Partial<Fields>) {
    setFields(prev => ({ ...prev, ...patch }));
    setSaveError('');
  }
  function dismiss() {
    if (lock.current) return;
    const dirty = (Object.keys(original) as (keyof Fields)[]).some(key => original[key] !== fields[key]);
    if (!dirty || window.confirm('저장하지 않은 변경 사항을 버릴까요?')) onClose();
  }
  const error = rangeError(fields);
  const limit = date ? addDays(date, 365) : maxDate;
  const lastAllowed = limit < maxDate ? limit : maxDate;
  const selectedCategory = categories.find((c) => c.id === calendarId);
  const layer = selectedCategory?.layer ?? 'focus';

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    const trimmed = title.trim();
    if (lock.current || !trimmed || error) return;
    lock.current = true;
    setSaving(true);
    setSaveError('');
    try {
      const ok = await onSave({
        title: trimmed, date, endDate,
        startTime: isAllDay ? '00:00' : startTime,
        endTime: isAllDay ? '23:59' : endTime,
        isAllDay, layer, calendarId,
        colorLabel: selectedCategory?.colorLabel ?? labelTheme('gray').colorLabel,
        members: initialEvent?.members,
        spoons: estimateSpoons(layer, startTime, endTime, isAllDay, date, endDate),
        icon: selectedCategory?.icon ?? 'event',
        notes: notes.trim(), privateToMe, remindMinutes,
      }, initialEvent?.id);
      if (!active.current) return;
      if (ok !== false) { onClose(); return; }
    } catch {
      // 네트워크 오류도 false 응답처럼 처리해 현재 입력을 그대로 둔다.
    } finally {
      lock.current = false;
      if (active.current) setSaving(false);
    }
    if (active.current) setSaveError('일정을 저장하지 못했어요. 입력한 내용은 그대로예요. 다시 시도해 주세요.');
  }

  return (
    <div
      onClick={dismiss}
      onKeyDown={(e) => { if (e.key === 'Escape') { e.stopPropagation(); dismiss(); } }}
      className="fixed inset-0 z-50 bg-light-on-surface/40 dark:bg-black/60 flex items-center justify-center p-4 animate-backdrop-enter"
    >
      <div
        onClick={(e) => e.stopPropagation()}
        role="dialog"
        aria-modal="true"
        aria-label={initialEvent ? '일정 수정' : '새 일정'}
        className="w-full max-w-lg rounded-lg bg-light-surface dark:bg-dark-surface border border-light-outline-variant dark:border-dark-outline-variant shadow-xl p-gutter-lg flex flex-col gap-gutter-md max-h-[90vh] overflow-y-auto animate-modal-enter"
      >
        <div className="flex items-center justify-between">
          <div>
            <h2 className="font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface">
              {initialEvent ? '일정 수정' : '새 일정'}
            </h2>
            <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
              시작 날짜와 종료 날짜를 고르고, 필요한 경우 시간도 입력하세요.
            </p>
          </div>
          <button
            type="button"
            onClick={dismiss}
            disabled={saving}
            aria-label="닫기"
            className="w-8 h-8 rounded-full flex items-center justify-center text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
          >
            <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
              close
            </span>
          </button>
        </div>

        <form onSubmit={handleSubmit} aria-busy={saving}>
          <fieldset disabled={saving} className="flex min-w-0 flex-col gap-gutter-md">
            <div className="flex flex-col gap-1.5">
              <label htmlFor="event-title" className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
                일정 제목
              </label>
              <input
                id="event-title"
                type="text"
                required
                autoFocus
                value={title}
                onChange={(e) => change({ title: e.target.value })}
                placeholder="예: 프로덕트 싱크, 저녁 약속"
                className="w-full px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md focus:outline-none focus:ring-2 focus:ring-light-primary dark:focus:ring-dark-primary"
              />
            </div>

            <div className="flex flex-col gap-1.5">
              <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
                날짜 라벨
              </span>
              <div className="grid grid-cols-2 sm:grid-cols-3 gap-1.5">
                {categories.map((cfg) => {
                  const active = calendarId === cfg.id;
                  return (
                    <button
                      key={cfg.id}
                      type="button"
                      onClick={() => change({ calendarId: cfg.id })}
                      className={`px-2.5 py-2 rounded border text-left font-label text-label-sm flex items-center gap-2 transition-colors ${
                        active
                          ? 'bg-light-surface-container-high dark:bg-dark-surface-container-high border-light-ink dark:border-dark-ink text-light-on-surface dark:text-dark-on-surface'
                          : 'bg-light-surface-container-lowest dark:bg-dark-surface-container-low border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface-variant dark:text-dark-on-surface-variant hover:text-light-on-surface dark:hover:text-dark-on-surface'
                      }`}
                    >
                      <span className={`w-2.5 h-2.5 rounded-sm shrink-0 ${cfg.swatchClass}`} aria-hidden="true" />
                      <span className="truncate">{cfg.label}</span>
                    </button>
                  );
                })}
              </div>
              <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                라벨은 시작 날짜에만 적용돼요. 같은 날 시작하는 일정들은 라벨을 함께 써요.
              </p>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-gutter-sm">
              <label className="flex flex-col gap-1.5">
                <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">시작 날짜</span>
                <input
                  type="date"
                  required min={minDate} max={maxDate}
                  value={date}
                  onChange={(e) => change({ date: e.target.value, ...(endDate === date ? { endDate: e.target.value } : {}) })}
                  className="w-full min-w-0 px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md"
                />
              </label>
              <label className="flex min-w-0 flex-col gap-1.5">
                <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">종료 날짜</span>
                <input type="date" required min={date || minDate} max={lastAllowed}
                  value={endDate} onChange={(e) => change({ endDate: e.target.value })}
                  className="w-full min-w-0 px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md"
                />
              </label>
            </div>
            <div>
              <label className="flex flex-col gap-1.5">
                <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">하루 종일</span>
                <button
                  type="button"
                  role="switch"
                  aria-label="하루 종일"
                  aria-checked={isAllDay}
                  onClick={() => change({ isAllDay: !isAllDay })}
                  className={`h-[42px] rounded border px-3 flex items-center justify-between font-label text-label-sm transition-colors ${
                    isAllDay
                      ? 'bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink border-light-ink dark:border-dark-ink'
                      : 'bg-light-surface-container-lowest dark:bg-dark-surface-container-low border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface'
                  }`}
                >
                  {isAllDay ? '하루 종일' : '시간 정하기'}
                  <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
                    {isAllDay ? 'check_circle' : 'schedule'}
                  </span>
                </button>
              </label>
            </div>

            {!isAllDay && (
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-gutter-sm">
                <label className="flex flex-col gap-1.5">
                  <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">시작 시각</span>
                  <input
                    type="time" required
                    value={startTime}
                    onChange={(e) => change({ startTime: e.target.value })}
                    className="w-full min-w-0 px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md"
                  />
                </label>
                <label className="flex flex-col gap-1.5">
                  <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">종료 시각</span>
                  <input
                    type="time" required={date !== endDate}
                    value={endTime}
                    onChange={(e) => change({ endTime: e.target.value })}
                    className="w-full min-w-0 px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md"
                  />
                </label>
              </div>
            )}

            {error && <p role="alert" className="font-body text-body-sm text-light-error dark:text-dark-error">{error}</p>}
            {!error && <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
              {isAllDay ? (date === endDate ? date : date + ' ~ ' + endDate) + ' · 종일'
                : date + ' ' + startTime + (endTime ? ' ~ ' + (endDate === date ? '' : endDate + ' ') + endTime : '')}
            </p>}

            <label className="flex flex-col gap-1.5">
              <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">알림</span>
              <select
                value={remindMinutes === null ? '' : String(remindMinutes)}
                onChange={(e) => change({ remindMinutes: e.target.value === '' ? null : Number(e.target.value) })}
                className="w-full min-w-0 px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md"
              >
                {REMIND_CHOICES.map((choice) => (
                  <option key={choice.minutes ?? 'none'} value={choice.minutes ?? ''}>
                    {choice.text}
                  </option>
                ))}
              </select>
              <span className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                고른 시각이 되면 화면 오른쪽 위 종에 알림이 떠요.
              </span>
            </label>

            <div className="flex flex-col gap-1.5">
              <label htmlFor="event-notes" className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
                메모 (이 브라우저에만 저장)
              </label>
              <textarea
                id="event-notes"
                rows={2}
                value={notes}
                onChange={(e) => change({ notes: e.target.value })}
                placeholder="잊지 않을 내용을 적어 두세요."
                className="w-full px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md resize-y"
              />
            </div>

            <label className="flex items-center gap-2 font-body text-body-sm text-light-on-surface dark:text-dark-on-surface">
              <input
                type="checkbox"
                checked={privateToMe}
                onChange={(e) => change({ privateToMe: e.target.checked })}
                className="w-4 h-4 accent-[#181A1A]"
              />
              나만 보기 (팀원에게는 &ldquo;비공개 일정&rdquo;으로 보여요)
            </label>

            {saveError && <p role="alert" className="font-body text-body-sm text-light-error dark:text-dark-error">{saveError}</p>}
            <div className="flex items-center justify-end gap-2 pt-1">
              <button
                type="button"
                onClick={dismiss}
                className="px-4 py-2 rounded-full border border-light-outline-variant dark:border-dark-outline-variant font-label text-label-md text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
              >
                취소
              </button>
              <button
                type="submit"
                disabled={saving || Boolean(error) || !title.trim()}
                className="disabled:opacity-50 px-5 py-2 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-md hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover"
              >
                {saving ? '저장 중…' : initialEvent ? '저장' : '일정 추가'}
              </button>
            </div>
          </fieldset>
        </form>
      </div>
    </div>
  );
}
