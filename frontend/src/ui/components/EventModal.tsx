import React, { useEffect, useState } from 'react';
import { type CalendarCategoryConfig, type CalendarEvent } from '../types/calendar';
import { estimateSpoons, labelTheme } from '../data/calendarConfig';
import { minutesToTime, resolveEventCalendarId } from '../utils/calendarUtils';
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
  onSave: (eventData: Omit<CalendarEvent, 'id'>, existingId?: string) => void;
}

export const EventModal: React.FC<EventModalProps> = ({
  isOpen,
  initialEvent,
  defaultDate,
  defaultStartHour,
  defaultTitle = '',
  categories,
  defaultCalendarId = null,
  onClose,
  onSave,
}) => {
  const [title, setTitle] = useState('');
  const [date, setDate] = useState(defaultDate);
  const [startTime, setStartTime] = useState('10:00');
  const [endTime, setEndTime] = useState('11:00');
  const [isAllDay, setIsAllDay] = useState(false);
  const [calendarId, setCalendarId] = useState(categories[0]?.id ?? 'personal');
  const [privateToMe, setPrivateToMe] = useState(false);
  const [remindMinutes, setRemindMinutes] = useState<number | null>(null);
  const [notes, setNotes] = useState('');

  useEffect(() => {
    if (!isOpen) return;
    if (initialEvent) {
      setTitle(initialEvent.title);
      setDate(initialEvent.date);
      setStartTime(initialEvent.startTime);
      setEndTime(initialEvent.endTime);
      setIsAllDay(Boolean(initialEvent.isAllDay));
      setCalendarId(resolveEventCalendarId(initialEvent));
      setPrivateToMe(Boolean(initialEvent.privateToMe));
      setRemindMinutes(initialEvent.remindMinutes ?? null);
      setNotes(initialEvent.notes ?? '');
    } else {
      const startHr = defaultStartHour ?? 10;
      setTitle(defaultTitle);
      setDate(defaultDate);
      setStartTime(`${String(startHr).padStart(2, '0')}:00`);
      setEndTime(minutesToTime(startHr * 60 + 60));
      setIsAllDay(false);
      setCalendarId(defaultCalendarId ?? categories[0]?.id ?? 'personal');
      setPrivateToMe(false);
      setRemindMinutes(null);
      setNotes('');
    }
  }, [isOpen, initialEvent, defaultDate, defaultStartHour, defaultTitle, defaultCalendarId, categories]);

  if (!isOpen) return null;

  const selectedCategory = categories.find((c) => c.id === calendarId);
  const layer = selectedCategory?.layer ?? 'focus';
  const spoons = estimateSpoons(layer, startTime, endTime, isAllDay);

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = title.trim();
    if (!trimmed) return;
    onSave(
      {
        title: trimmed,
        date,
        startTime: isAllDay ? '00:00' : startTime,
        endTime: isAllDay ? '23:59' : endTime,
        isAllDay,
        layer,
        calendarId,
        colorLabel: selectedCategory?.colorLabel ?? labelTheme('gray').colorLabel,
        members: initialEvent?.members,
        spoons: isAllDay ? 0 : spoons,
        icon: selectedCategory?.icon ?? 'event',
        notes: notes.trim(),
        privateToMe,
        remindMinutes,
      },
      initialEvent?.id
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
        aria-label={initialEvent ? '일정 수정' : '새 일정'}
        className="w-full max-w-lg rounded-lg bg-light-surface dark:bg-dark-surface border border-light-outline-variant dark:border-dark-outline-variant shadow-xl p-gutter-lg flex flex-col gap-gutter-md max-h-[90vh] overflow-y-auto animate-modal-enter"
      >
        <div className="flex items-center justify-between">
          <div>
            <h2 className="font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface">
              {initialEvent ? '일정 수정' : '새 일정'}
            </h2>
            <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
              제목과 시간을 적으면 내 달력에 저장됩니다.
            </p>
          </div>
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

        <form onSubmit={handleSubmit} className="flex flex-col gap-gutter-md">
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
              onChange={(e) => setTitle(e.target.value)}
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
                    onClick={() => setCalendarId(cfg.id)}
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
              라벨은 날짜마다 하나씩 붙습니다. 같은 날 일정을 여러 개 넣어도 라벨은 함께 씁니다.
            </p>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-gutter-sm">
            <label className="flex flex-col gap-1.5">
              <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">날짜</span>
              <input
                type="date"
                value={date}
                onChange={(e) => setDate(e.target.value)}
                className="px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md"
              />
            </label>
            <label className="flex flex-col gap-1.5">
              <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">하루 종일</span>
              <button
                type="button"
                role="switch"
                aria-checked={isAllDay}
                onClick={() => setIsAllDay((v) => !v)}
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
            <div className="grid grid-cols-2 gap-gutter-sm">
              <label className="flex flex-col gap-1.5">
                <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">시작</span>
                <input
                  type="time"
                  value={startTime}
                  onChange={(e) => setStartTime(e.target.value)}
                  className="px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md"
                />
              </label>
              <label className="flex flex-col gap-1.5">
                <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">끝</span>
                <input
                  type="time"
                  value={endTime}
                  onChange={(e) => setEndTime(e.target.value)}
                  className="px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md"
                />
              </label>
            </div>
          )}

          <label className="flex flex-col gap-1.5">
            <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">알림</span>
            <select
              value={remindMinutes === null ? '' : String(remindMinutes)}
              onChange={(e) => setRemindMinutes(e.target.value === '' ? null : Number(e.target.value))}
              className="px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md"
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
              onChange={(e) => setNotes(e.target.value)}
              placeholder="잊지 않을 내용을 적어 두세요."
              className="w-full px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md resize-y"
            />
          </div>

          <label className="flex items-center gap-2 font-body text-body-sm text-light-on-surface dark:text-dark-on-surface">
            <input
              type="checkbox"
              checked={privateToMe}
              onChange={(e) => setPrivateToMe(e.target.checked)}
              className="w-4 h-4 accent-[#181A1A]"
            />
            나만 보기 (팀원에게는 &ldquo;비공개 일정&rdquo;으로 보여요)
          </label>

          <div className="flex items-center justify-end gap-2 pt-1">
            <button
              type="button"
              onClick={onClose}
              className="px-4 py-2 rounded-full border border-light-outline-variant dark:border-dark-outline-variant font-label text-label-md text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
            >
              취소
            </button>
            <button
              type="submit"
              className="px-5 py-2 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-md hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover"
            >
              {initialEvent ? '저장' : '일정 추가'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
