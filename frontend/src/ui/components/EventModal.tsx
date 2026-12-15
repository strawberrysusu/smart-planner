import React, { useEffect, useRef, useState } from 'react';
import { type CalendarCategoryConfig, type CalendarEvent } from '../types/calendar';
import { estimateSpoons, labelTheme } from '../data/calendarConfig';
import { minutesToTime, resolveEventCalendarId, safeMeetingUrl } from '../utils/calendarUtils';
import BatchDates, { type BatchSelection } from '../../BatchDates';
import { newRequestId } from '../../requestIds';
import { registerBatch } from '../../batchRegistration';
import { addDays } from '../../dates';
import { COLOR_CHOICES, swatches } from '../../labelColors';
import { previewRepeat, weekdayOf, type Frequency, type RepeatDraft } from '../utils/repeatDraft';
import { REMIND_CHOICES } from '../../reminders';
import type { DayLabel, Schedule } from '../../types';
import { useSettingsPreferences } from '../../settingsPreferences';
import { useEditorGuard } from '../../useEditorGuard';
import type { DayCustomization as OtherLabel } from '../../dayLabelChoices';
import { OtherLabelEditor, type CreateLabel } from './OtherLabelEditor';
import { tr, weekdayLabel } from '../../i18n';

interface EventModalProps {
  isOpen: boolean;
  isRecurring?: boolean;
  initialEvent: CalendarEvent | null;
  duplicateFrom?: CalendarEvent | null;
  defaultDate: string;
  defaultStartHour?: number;
  defaultTitle?: string;
  personalSchedules?: readonly Pick<Schedule, 'id' | 'title'>[];
  categories: CalendarCategoryConfig[];
  dayLabels?: DayLabel[];
  defaultCalendarId?: string | null;
  onClose: () => void;
  onBatchChanged?: (message: string) => void;
  onCreateLabel?: CreateLabel;
  onSave: (eventData: Omit<CalendarEvent, 'id'>, existingId?: string, dayLabelPicked?: boolean, other?: OtherLabel, repeat?: RepeatDraft) => boolean | void | Promise<boolean | string | null | void>;
}

export const EventModal: React.FC<EventModalProps> = (props) => props.isOpen
  ? <EventForm key={props.duplicateFrom ? `copy:${props.duplicateFrom.id}` : props.initialEvent?.id ?? 'new'}
      {...props} initialEvent={props.duplicateFrom ? null : props.initialEvent} />
  : null;

// 수정·복사할 때 공통으로 채울 값만 ev에서 읽어요. 일정에 따로 정한 라벨은 복사하고, 날짜 라벨과 공유 설정은 복사하지 않아요.
function initialFields({ initialEvent, duplicateFrom, defaultDate, defaultStartHour = 10, defaultTitle = '', defaultCalendarId, dayLabels, categories }: EventModalProps) {
  const ev = duplicateFrom ?? initialEvent;
  const date = ev?.date ?? defaultDate;
  const copied = duplicateFrom?.occurrenceLabel;
  // 지운 라벨은 복사할 수 없으니 지금 고를 수 있는 라벨일 때만 그대로 골라 둬요.
  const copiedId = categories.find(c => Number(c.id) > 0 && c.id === String(copied?.labelId))?.id;
  const rawEnd = ev?.sourceEndTime === undefined ? ev?.endTime : ev.sourceEndTime;
  const legacyNight = ev && !ev.isAllDay && rawEnd && rawEnd < ev.startTime;
  return {
    title: ev?.title ?? defaultTitle,
    date,
    endDate: ev?.endDate ?? (legacyNight ? addDays(date, 1) : date),
    isAllDay: Boolean(ev?.isAllDay),
    startTime: ev && !ev.isAllDay ? ev.startTime : String(defaultStartHour).padStart(2, '0') + ':00',
    endTime: ev && !ev.isAllDay ? rawEnd ?? '' : minutesToTime(defaultStartHour * 60 + 60),
    calendarId: copiedId ?? initialEvent?.occurrenceLabel?.labelId.toString()
      ?? dayLabels?.find(day => day.date === date)?.labelId.toString()
      ?? (initialEvent ? resolveEventCalendarId(initialEvent) : defaultCalendarId ?? 'none'),
    other: (copied?.labelId === -1 ? { customName: copied.customName, customColor: copied.customColor } : null) as OtherLabel | null,
    privateToMe: Boolean(duplicateFrom || initialEvent?.privateToMe),
    remindMinutes: ev?.remindMinutes ?? null,
    notes: ev?.notes ?? '',
    memoShared: Boolean(initialEvent?.memoShared),
    // 라벨이 이미 선택되어 있어도 사용자가 직접 눌렀는지는 별도로 기억해요. 메모만 고쳤는데 일정의 라벨까지 바뀌지 않게 해요.
    dayLabelPicked: Boolean(copiedId),
    // 일정에 따로 정한 라벨을 떼고 다시 날짜 라벨을 따라가기로 했는지 기억해요.
    labelDropped: false,
    address: ev?.address ?? '',
    meetingUrl: ev?.meetingUrl ?? '',
    eventColor: ev?.eventColor ?? '',
  };
}

type Fields = ReturnType<typeof initialFields>;
const minDate = '1900-01-01';
const maxDate = '2999-12-31';

function rangeError({ date, endDate, startTime, endTime, isAllDay }: Fields): string {
  if (!date || !endDate) return tr('시작 날짜와 종료 날짜를 모두 선택해 주세요.');
  if ([date, endDate].some(d => d < minDate || d > maxDate)) return tr('1900년부터 2999년까지의 날짜를 선택해 주세요.');
  if (endDate < date) return tr('종료 날짜는 시작 날짜와 같거나 그 이후여야 해요.');
  if (endDate > addDays(date, 365)) return tr('시작일과 종료일을 포함해 최대 366일까지 저장할 수 있어요.');
  if (!isAllDay) {
    if (!startTime) return tr('시작 시각을 입력해 주세요.');
    if (date !== endDate && !endTime) return tr('여러 날짜에 걸친 일정은 종료 시각이 필요해요.');
    if (date === endDate && endTime && endTime <= startTime) return tr('같은 날에는 종료 시각이 시작 시각보다 늦어야 해요. 자정을 넘기면 종료 날짜를 바꿔 주세요.');
  }
  return '';
}

function EventForm(props: EventModalProps) {
  const { initialEvent, duplicateFrom, categories, dayLabels, onClose, onSave } = props;
  const [original] = useState(() => initialFields(props));
  const { eventAutoComplete, timeZone } = useSettingsPreferences().preferences;
  const titleListId = React.useId();
  const recentTitles = React.useMemo(() => {
    if (!eventAutoComplete || !props.personalSchedules?.length) return [];
    const newest = [...props.personalSchedules].sort((a, b) => b.id - a.id);
    return [...new Set(newest.map(event => event.title.trim()).filter(Boolean))].slice(0, 10);
  }, [eventAutoComplete, props.personalSchedules]);
  const [fields, setFields] = useState(original);
  const { title, date, endDate, startTime, endTime, isAllDay, other, privateToMe, remindMinutes, notes } = fields;
  const snapshot = fields.labelDropped ? null : initialEvent?.occurrenceLabel;
  const day = snapshot ? { ...snapshot, date } : dayLabels?.find(d => d.date === date);
  const calendarId = other ? '-1' : fields.calendarId;
  const invalidOther = other && !OtherLabelEditor.isValid(other);
  const [otherNudge, setOtherNudge] = useState(0);
  const nudgeOther = () => setOtherNudge(count => count + 1);
  const [frequency, setFrequency] = useState<Frequency | ''>('');
  const recurring = Boolean(frequency || (initialEvent && props.isRecurring));
  const [until, setUntil] = useState('');
  const weekday = weekdayOf(date);
  const repeat: RepeatDraft | undefined = frequency ? { frequency, until, weekdays: frequency === 'WEEKLY' ? [weekday] : [] } : undefined;
  const preview = previewRepeat(date, endDate, repeat);
  const [batchSession] = useState(newRequestId);
  const [batch, setBatch] = useState<BatchSelection>({ dates: [], labelId: null });
  const canBatch = !initialEvent && !duplicateFrom && !frequency && date === endDate && date >= minDate && date <= maxDate;
  const batching = batch.dates.length > 0;
  const labelOnly = batch.labelId !== null;
  const heading = labelOnly ? tr('근무 라벨 등록') : duplicateFrom ? tr('일정 복사') : initialEvent ? tr('일정 수정') : tr('새 일정');
  const labels = categories.filter(c => !OtherLabelEditor.matches(c) && Number(c.id) > 0)
    .map(c => ({ id: Number(c.id), name: c.label }));
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState('');
  const feedback = useRef<HTMLParagraphElement>(null);
  useEffect(() => {
    if (saveError) feedback.current?.scrollIntoView?.({ block: 'nearest' });
  }, [saveError]);
  const lock = useRef(false);
  const active = useRef(true);
  useEffect(() => {
    active.current = true;
    return () => { active.current = false; };
  }, []);

  function change(patch: Partial<Fields>) {
    setFields(prev => ({ ...prev, ...patch }));
    setSaveError('');
    if ('other' in patch && !patch.other) setOtherNudge(0);
  }
  function changeStartDate(next: string) {
    if (next === date) return;
    const dates = { date: next, ...(endDate === date ? { endDate: next } : {}) };
    // 따로 정한 라벨은 일정의 것이라 날짜를 옮겨도 그대로 가져가요.
    if (snapshot || fields.dayLabelPicked) {
      change(dates);
      return;
    }
    const nextDay = dayLabels?.find(d => d.date === next);
    const saved = OtherLabelEditor.draft(day);
    const edited = other && (other.customName !== saved.customName || other.customColor !== saved.customColor);
    const nextOther = edited ? other : other && nextDay?.customName ? OtherLabelEditor.draft(nextDay) : null;
    change({
      ...dates,
      calendarId: next === original.date && !initialEvent?.occurrenceLabel && !original.dayLabelPicked ? original.calendarId : nextDay?.labelId.toString() ?? 'none',
      dayLabelPicked: false, other: recurring ? other : nextOther,
    });
  }
  // 따로 정한 라벨을 떼면 다시 시작 날짜의 라벨을 따라가요.
  function dropLabel() {
    change({
      calendarId: dayLabels?.find(d => d.date === date)?.labelId.toString() ?? 'none',
      dayLabelPicked: false, other: null, labelDropped: Boolean(initialEvent?.occurrenceLabel),
    });
  }
  const dirty = batching || Boolean(frequency) || (Object.keys(original) as (keyof Fields)[]).some(key => original[key] !== fields[key]);
  const dismiss = useEditorGuard(dirty, onClose, lock);
  const error = (batching && [...title.trim()].length > 50 ? tr('일정 제목은 50자 이하여야 합니다.') : '')
    || rangeError(fields) || preview.error || (fields.meetingUrl.trim() && !safeMeetingUrl(fields.meetingUrl)
    ? tr('회의 링크는 로그인 정보가 없는 올바른 https:// 주소를 입력해 주세요.') : '')
    || (notes.length > 2000 ? tr('메모는 2000자 이하여야 해요.') : '');
  const blocked = (batching && !canBatch) || (labelOnly
    ? !labels.some(label => label.id === batch.labelId)
    : !title.trim() || Boolean(error));
  const otherMissing = !batching && !labelOnly && Boolean(invalidOther);
  const limit = date ? addDays(date, 365) : maxDate;
  const lastAllowed = limit < maxDate ? limit : maxDate;
  const selectedCategory = categories.find(c => c.id === calendarId);
  const savedLabel = !fields.dayLabelPicked && !other && day?.labelId.toString() === calendarId ? day : undefined;
  const dayColor = other?.customColor ?? savedLabel?.customColor;
  const dayTheme = dayColor ? labelTheme(dayColor) : selectedCategory ?? labelTheme('gray');
  const layer = dayTheme.layer;

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    const trimmed = title.trim();
    if (lock.current || blocked) return;
    if (otherMissing) {
      nudgeOther();
      return;
    }
    lock.current = true;
    setSaving(true);
    setSaveError('');
    try {
      const details = {
        title: trimmed,
        startTime: isAllDay ? '00:00' : startTime,
        endTime: isAllDay ? '23:59' : endTime,
        eventColor: fields.eventColor, address: fields.address.trim(), meetingUrl: fields.meetingUrl.trim(),
        memoShared: !privateToMe && Boolean(notes.trim()) && fields.memoShared,
        privateToMe, remindMinutes,
      };
      if (batching) {
        const result = await registerBatch(batch, {
          ...details, endTime: details.endTime || null, memo: notes.trim(),
        }, message => window.confirm(message), batchSession);
        if (!active.current) return;
        if (result.failed.length) {
          if (result.conflict || result.failed.length < batch.dates.length) props.onBatchChanged?.('');
          setBatch({ ...batch, dates: result.failed });
          setSaveError(result.message);
        } else {
          props.onBatchChanged?.(result.message);
          onClose();
        }
        return;
      }
      const ok = await onSave({
        ...details, date, endDate, isAllDay, layer, calendarId, notes: notes.trim(),
        colorLabel: fields.eventColor ? labelTheme(fields.eventColor).colorLabel : dayTheme.colorLabel,
        ...(fields.labelDropped && !fields.dayLabelPicked && !other && { occurrenceLabel: null }),
        ...(initialEvent && { members: initialEvent.members }),
        spoons: estimateSpoons(layer, startTime, endTime, isAllDay, date, endDate),
        icon: dayColor || selectedCategory ? dayTheme.icon : 'event',
      }, initialEvent?.id, fields.dayLabelPicked || Boolean(other),
      other ? { ...other, customName: other.customName.trim() } : undefined, repeat);
      if (!active.current) return;
      if (ok === null) return;
      if (typeof ok === 'string') { setSaveError(ok); return; }
      if (ok !== false) { onClose(); return; }
    } catch {
    } finally {
      lock.current = false;
      if (active.current) setSaving(false);
    }
    if (active.current) setSaveError(tr('일정을 저장하지 못했어요. 입력한 내용은 그대로예요. 다시 시도해 주세요.'));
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
        aria-label={heading}
        className="w-full max-w-lg rounded-lg bg-light-surface dark:bg-dark-surface border border-light-outline-variant dark:border-dark-outline-variant shadow-xl p-gutter-lg flex flex-col gap-gutter-md max-h-[90vh] overflow-y-auto animate-modal-enter"
      >
        <div className="flex items-center justify-between">
          <div>
            <h2 className="font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface">
              {heading}
            </h2>
            <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
              {timeZone !== 'Asia/Seoul' && !labelOnly && <strong className="block">{tr('일정 입력과 저장은 서울 기준이에요. 달력에는 선택한 시간대로 보여요.')}</strong>}
              {labelOnly ? tr('선택한 날짜에 근무 라벨만 붙여요.')
                : batching ? tr('선택한 날짜마다 같은 일정을 하나씩 등록해요. 날짜 라벨은 바뀌지 않아요.')
                : duplicateFrom
                ? tr('복사본은 기본적으로 나만 보기이며 메모 공유는 꺼져 있어요. 초대 정보는 복사되지 않아요.')
                : tr('시작 날짜와 종료 날짜를 고르고, 필요한 경우 시간도 입력하세요.')}
            </p>
          </div>
          <button
            type="button"
            onClick={dismiss}
            disabled={saving}
            aria-label={tr('닫기')}
            className="w-8 h-8 rounded-full flex items-center justify-center text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
          >
            <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
              close
            </span>
          </button>
        </div>

        <form onSubmit={handleSubmit} aria-busy={saving}>
          <fieldset disabled={saving} className="flex min-w-0 flex-col gap-gutter-md">
            {canBatch && <BatchDates selected={date} labels={labels} busy={saving} value={batch}
              onChange={next => { setBatch(next); setSaveError(''); }} />}
            {!labelOnly && <>
            <div className="flex flex-col gap-1.5">
              <label htmlFor="event-title" className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
                {tr('일정 제목')}
              </label>
              <input
                id="event-title"
                autoComplete="off"
                list={recentTitles.length ? titleListId : undefined}
                type="text"
                required
                autoFocus
                value={title}
                onChange={(e) => change({ title: e.target.value })}
                placeholder={tr('예: 프로덕트 싱크, 저녁 약속')}
                className="w-full px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md focus:outline-none focus:ring-2 focus:ring-light-primary dark:focus:ring-dark-primary"
              />
              {recentTitles.length > 0 && (
                <datalist id={titleListId}>
                  {recentTitles.map(value => <option key={value} value={value} />)}
                </datalist>
              )}
            </div>

            {!batching && <div className="flex flex-col gap-1.5">
              <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
                {tr('이 일정의 라벨')}
              </span>
              <div className="grid grid-cols-2 sm:grid-cols-3 gap-1.5">
                {/* map은 라벨 하나당 버튼을 하나씩 만들어요. key는 React가 버튼을 구별할 때 써요. 직접 누르면 dayLabelPicked도 켜지고, 다시 누르면 떼요. */}
                {categories.map((cfg) => {
                  const isOther = OtherLabelEditor.matches(cfg);
                  const active = calendarId === cfg.id || (isOther && calendarId === '-1');
                  const savedName = active && savedLabel?.customName;
                  return (
                    <button
                      key={cfg.id}
                      type="button"
                      aria-pressed={active}
                      aria-expanded={isOther ? Boolean(other) : undefined}
                      onClick={() => active && !isOther && !recurring && (snapshot || fields.dayLabelPicked) ? dropLabel() : change(isOther
                        ? { other: other ?? OtherLabelEditor.draft(day?.labelId === -1 ? day : undefined) }
                        : { calendarId: cfg.id, dayLabelPicked: true, other: null })}
                      className={`min-h-11 px-2.5 py-2 rounded border text-left font-label text-label-sm flex items-center gap-2 transition-colors ${
                        active
                          ? 'bg-light-surface-container-high dark:bg-dark-surface-container-high border-light-ink dark:border-dark-ink text-light-on-surface dark:text-dark-on-surface'
                          : 'bg-light-surface-container-lowest dark:bg-dark-surface-container-low border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface-variant dark:text-dark-on-surface-variant hover:text-light-on-surface dark:hover:text-dark-on-surface'
                      }`}
                    >
                      <span className={`w-2.5 h-2.5 rounded-sm shrink-0 ${active && dayColor ? labelTheme(dayColor).swatchClass : cfg.swatchClass}`} aria-hidden="true" />
                      <span className="truncate">{savedName ? (isOther ? `${cfg.label} · ${savedName}` : savedName) : cfg.label}</span>
                    </button>
                  );
                })}
              </div>
              {other && <OtherLabelEditor value={other} onChange={value => change({ other: value })}
                onCancel={() => change({ other: null })}
                onRemove={!recurring && snapshot?.labelId === -1 ? dropLabel : undefined}
                onCreateLabel={props.onCreateLabel && (async value => {
                  // 새로 만든 라벨을 이 일정의 라벨로 바로 골라 둬요. 실제로는 일정을 저장할 때 붙어요.
                  const result = await props.onCreateLabel!(value);
                  if (typeof result === 'number' && active.current) {
                    change({ other: null, calendarId: String(result), dayLabelPicked: true });
                  }
                  return result;
                })}
                nudge={otherNudge} onInvalid={nudgeOther} />}
              <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                {recurring ? tr('반복 일정에 라벨을 선택해도 같은 날 다른 일정의 날짜 라벨은 바뀌지 않아요.')
                  : tr('이 일정에만 적용돼요. 같은 날의 다른 일정은 바뀌지 않아요.')}
                {' '}{tr('일정을 완료하면 이 라벨의 보상 스푼을 받아요. (기타는 보상이 없어요.)')}
              </p>
            </div>}

            {/* 이 선택은 일정 한 건의 색만 바꿔요. 빈 값은 위에서 고른 라벨의 색을 따라간다는 뜻이에요. */}
            <label className="flex flex-col gap-1.5 font-label text-label-md">
              <span className="inline-flex items-center gap-2">
                {tr('이 일정의 색상')}
                {(fields.eventColor || dayColor) && <span aria-hidden="true" className="size-4 rounded-full border border-current/20"
                  style={{ backgroundColor: swatches[fields.eventColor || dayColor || ''] }} />}
              </span>
              <select aria-describedby="event-color-hint" value={fields.eventColor} onChange={e => change({ eventColor: e.target.value })}
                className="rounded border p-2 bg-light-surface-container-lowest dark:bg-dark-surface-container-low">
                <option value="">{tr('라벨 색상 따르기')}</option>
                {COLOR_CHOICES.map(c => <option key={c.name} value={c.name}>{tr(c.text)}</option>)}
              </select>
              <span id="event-color-hint" aria-hidden="true" className="text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">{tr('색을 따로 고르면 이 일정은 라벨 대신 선택한 색으로 보여요.')}</span>
            </label>
            {!batching && <div className="grid grid-cols-1 sm:grid-cols-2 gap-gutter-sm">
              <label className="flex flex-col gap-1.5">
                <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">{tr('시작 날짜')}</span>
                <input
                  type="date"
                  required min={minDate} max={maxDate}
                  value={date}
                  onChange={e => changeStartDate(e.target.value)}
                  className="w-full min-w-0 px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md"
                />
              </label>
              <label className="flex min-w-0 flex-col gap-1.5">
                <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">{tr('종료 날짜')}</span>
                <input type="date" required min={date || minDate} max={lastAllowed}
                  value={endDate} onChange={(e) => change({ endDate: e.target.value })}
                  className="w-full min-w-0 px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md"
                />
              </label>
            </div>}
            <div>
              <label className="flex flex-col gap-1.5">
                <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">{tr('하루 종일')}</span>
                <button
                  type="button"
                  role="switch"
                  aria-label={tr('하루 종일')}
                  aria-checked={isAllDay}
                  onClick={() => change({ isAllDay: !isAllDay })}
                  className={`h-[42px] rounded border px-3 flex items-center justify-between font-label text-label-sm transition-colors ${
                    isAllDay
                      ? 'bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink border-light-ink dark:border-dark-ink'
                      : 'bg-light-surface-container-lowest dark:bg-dark-surface-container-low border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface'
                  }`}
                >
                  {isAllDay ? tr('하루 종일') : tr('시간 정하기')}
                  <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
                    {isAllDay ? 'check_circle' : 'schedule'}
                  </span>
                </button>
              </label>
            </div>

            {!isAllDay && (
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-gutter-sm">
                <label className="flex flex-col gap-1.5">
                  <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">{tr('시작 시각')}</span>
                  <input
                    type="time" required
                    value={startTime}
                    onChange={(e) => change({ startTime: e.target.value })}
                    className="w-full min-w-0 px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md"
                  />
                </label>
                <label className="flex flex-col gap-1.5">
                  <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">{tr('종료 시각')}</span>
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
            {!error && !batching && <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
              {isAllDay ? tr('{0} · 종일', (date === endDate ? date : date + ' ~ ' + endDate))
                : date + ' ' + startTime + (endTime ? ' ~ ' + (endDate === date ? '' : endDate + ' ') + endTime : '')}
            </p>}

            {!batching && !initialEvent && !duplicateFrom && (
              <div className="flex flex-col gap-1.5">
                <div className="grid grid-cols-2 gap-3">
                  <label className={`flex min-w-0 flex-col gap-1.5 font-label text-label-md ${!frequency ? 'col-span-2' : ''}`}>
                    {tr('반복')}
                    <select aria-label={tr('반복')} value={frequency} onChange={e => {
                      setFrequency(e.target.value as Frequency | '');
                      setSaveError('');
                    }} className="w-full min-w-0 rounded border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container-low px-2 py-2 text-body-md">
                      <option value="">{tr('반복 없음')}</option>
                      <option value="DAILY">{tr('매일')}</option>
                      <option value="WEEKLY">{date ? tr('매주 {0}요일', weekdayLabel(weekday % 7)) : tr('매주')}</option>
                      <option value="MONTHLY">{tr('매월{0}', date && tr(' {0}일', Number(date.slice(-2))))}</option>
                    </select>
                  </label>
                  {frequency && <label className="flex min-w-0 flex-col gap-1.5 font-label text-label-md">
                    {tr('반복 종료일')}
                    <input type="date" required min={date ? addDays(date, 1) : minDate} max={lastAllowed} value={until}
                      onChange={e => { setUntil(e.target.value); setSaveError(''); }}
                      className="w-full min-w-0 rounded border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container-low px-2 py-2 text-body-md" />
                  </label>}
                </div>
                {frequency && <p role="status" className="text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                  {tr('{0}{1}각 일정에 같은 알림과 공개 범위가 적용돼요.', preview.count > 1 ? tr('첫 일정 포함 총 {0}회 · ', preview.count) : tr('최대 100회 · '), frequency === 'MONTHLY' && tr('해당 날짜가 없는 달은 건너뜁니다. '))}
                </p>}
              </div>
            )}

            <label className="flex flex-col gap-1.5">
              <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">{tr('알림')}</span>
              <select
                value={remindMinutes === null ? '' : String(remindMinutes)}
                onChange={(e) => change({ remindMinutes: e.target.value === '' ? null : Number(e.target.value) })}
                className="w-full min-w-0 px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md"
              >
                {REMIND_CHOICES.map((choice) => (
                  <option key={choice.minutes ?? 'none'} value={choice.minutes ?? ''}>
                    {tr(choice.text)}
                  </option>
                ))}
              </select>
              <span className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                {tr('고른 시각이 되면 화면 오른쪽 위 종에 알림이 떠요.')}
              </span>
            </label>

            <div className="flex flex-col gap-1.5">
              <label htmlFor="event-notes" className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
                {tr('일정 메모 (내 계정에 저장)')}
              </label>
              <textarea
                id="event-notes" maxLength={2000}
                rows={2}
                value={notes}
                onChange={(e) => change(props.isRecurring ? { notes: e.target.value, memoShared: false } : { notes: e.target.value })}
                placeholder={tr('잊지 않을 내용을 적어 두세요.')}
                className="w-full px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md resize-y"
              />
            </div>

            {initialEvent?.legacyLocalNote && (
              <div className="rounded border p-3 text-sm">
                <p>{tr('이 브라우저에만 저장된 이전 메모가 있어요. 직접 가져오기 전에는 계정이나 팀에 전송하지 않아요.')}</p>
                <button type="button" disabled={Boolean(notes.trim())} className="mt-2 underline disabled:opacity-50"
                  onClick={() => change({ notes: initialEvent.legacyLocalNote!, memoShared: false })}>
                  {tr('이전 메모를 빈 계정 메모로 가져오기')}
                </button>
              </div>
            )}
            <label className="flex items-center gap-2 text-sm">
              <input type="checkbox" checked={!privateToMe && fields.memoShared} disabled={privateToMe || !notes.trim()}
                onChange={e => change({ memoShared: e.target.checked })} />
              {tr('메모도 팀원에게 공개 (기본은 나만 보기)')}
            </label>
            <label className="flex flex-col gap-1.5 font-label text-label-md">
              {tr('장소·주소')}
              <input type="text" maxLength={300} value={fields.address} onChange={e => change({ address: e.target.value })}
                className="rounded border p-2 bg-light-surface-container-lowest dark:bg-dark-surface-container-low" />
            </label>
            <label className="flex flex-col gap-1.5 font-label text-label-md">
              {tr('회의 링크 (HTTPS)')}
              <input type="url" placeholder="https://" maxLength={2048} value={fields.meetingUrl} onChange={e => change({ meetingUrl: e.target.value })}
                className="rounded border p-2 bg-light-surface-container-lowest dark:bg-dark-surface-container-low" />
            </label>
            <p className="font-body text-body-sm">{privateToMe ? tr('주소와 회의 링크는 나만 볼 수 있어요.') : tr('공개 일정의 주소와 회의 링크는 팀원에게도 보여요.')}</p>
            <label className="flex items-center gap-2 font-body text-body-sm text-light-on-surface dark:text-dark-on-surface">
              <input
                type="checkbox"
                checked={privateToMe}
                onChange={(e) => change({ privateToMe: e.target.checked, memoShared: false })}
                className="w-4 h-4 accent-[#181A1A]"
              />
              {tr('나만 보기 (팀원에게는 “비공개 일정”으로 보여요)')}
            </label>

            </>}
            {saveError && <p ref={feedback} role="alert" className="font-body text-body-sm text-light-error dark:text-dark-error">{saveError}</p>}
            <div className="flex items-center justify-end gap-2 pt-1">
              <button
                type="button"
                onClick={dismiss}
                className="px-4 py-2 rounded-full border border-light-outline-variant dark:border-dark-outline-variant font-label text-label-md text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
              >
                {tr('취소')}
              </button>
              <button
                type="submit"
                disabled={saving || blocked}
                className="disabled:opacity-50 px-5 py-2 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-md hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover"
              >
                {saving ? tr('저장 중…')
                  : batching ? tr('선택한 {0}일에 {1}', batch.dates.length, labelOnly ? tr('라벨 붙이기') : tr('일정 등록'))
                  : duplicateFrom ? tr('복사본 저장') : initialEvent ? tr('저장') : frequency ? tr('반복 일정 추가') : tr('일정 추가')}
              </button>
            </div>
          </fieldset>
        </form>
      </div>
    </div>
  );
}
