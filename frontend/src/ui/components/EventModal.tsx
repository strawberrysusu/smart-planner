import { useCreatePopup } from './useCreatePopup';
import { finishTitle, useMobileDialog } from './useMobileDialog';
import { CreateTabs, type CreateOptions } from './CreatePopup';
import { TimeSelect } from './TimeSelect';
import React, { useEffect, useRef, useState } from 'react';
import { type CalendarCategoryConfig, type CalendarEvent } from '../types/calendar';
import { estimateSpoons, labelTheme } from '../data/calendarConfig';
import { timeToMinutes, minutesToTime, resolveEventCalendarId, safeMeetingUrl } from '../utils/calendarUtils';
import BatchDates, { type BatchSelection } from '../../BatchDates';
import { newRequestId } from '../../requestIds';
import { registerBatch } from '../../batchRegistration';
import { addDays, todayKey } from '../../dates';
import { COLOR_CHOICES, swatches } from '../../labelColors';
import { previewRepeat, repeatSpan, repeatUntilHint, weekdayOf, type RepeatDraft } from '../utils/repeatDraft';
import { convertSlot, storageZone } from '../utils/calendarTimeZone';
import { MIDNIGHT, REMIND_CHOICES } from '../../reminders';
import type { DayLabel, Schedule, TeamBrief } from '../../types';
import { useSettingsPreferences } from '../../settingsPreferences';
import { useEditorGuard } from '../../useEditorGuard';
import { confirmDialog } from '../confirmDialog';
import type { DayCustomization as OtherLabel } from '../../dayLabelChoices';
import { OtherLabelEditor, type CreateLabel } from './OtherLabelEditor';
import { tr, weekdayLabel } from '../../i18n';
import { useNetworkStatus } from '../../useNetworkStatus';

interface EventModalProps extends CreateOptions {
  isOpen: boolean;
  isMobile?: boolean;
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
  teams?: TeamBrief[];
  currentTeamId?: number;
  onClose: () => void;
  onBatchChanged?: (message: string) => void;
  onCreateLabel?: CreateLabel;
  onSave: (eventData: Omit<CalendarEvent, 'id'>, existingId?: string, dayLabelPicked?: boolean, other?: OtherLabel, repeat?: RepeatDraft) => boolean | void | Promise<boolean | string | null | void>;
}

export const EventModal: React.FC<EventModalProps> = (props) => props.isOpen
  ? <EventForm key={props.duplicateFrom ? `copy:${props.duplicateFrom.id}` : props.initialEvent?.id ?? 'new'}
      {...props} initialEvent={props.duplicateFrom ? null : props.initialEvent} />
  : null;

function initialFields({ initialEvent, duplicateFrom, defaultDate, defaultStartHour = 10, defaultTitle = '', defaultCalendarId, dayLabels, categories }: EventModalProps) {
  const ev = duplicateFrom ?? initialEvent;
  const date = ev?.date ?? defaultDate;
  // 복사할 때 삭제된 라벨은 제외한다.
  const copied = duplicateFrom?.occurrenceLabel;
  const copiedId = categories.find(c => Number(c.id) > 0 && c.id === String(copied?.labelId))?.id;
  const rawEnd = ev?.sourceEndTime === undefined ? ev?.endTime : ev.sourceEndTime;
  const legacyNight = ev && !ev.isAllDay && rawEnd && rawEnd < ev.startTime;
  return {
    title: ev?.title ?? defaultTitle,
    date,
    endDate: ev?.endDate ?? (legacyNight || (!ev && defaultStartHour === 23 && date < maxDate) ? addDays(date, 1) : date),
    isAllDay: Boolean(ev?.isAllDay),
    startTime: ev && !ev.isAllDay ? ev.startTime : String(defaultStartHour).padStart(2, '0') + ':00',
    endTime: ev && !ev.isAllDay ? rawEnd ?? '' : defaultStartHour === 23 ? (date < maxDate ? '00:00' : '') : minutesToTime(defaultStartHour * 60 + 60),
    calendarId: copiedId ?? initialEvent?.occurrenceLabel?.labelId.toString()
      ?? dayLabels?.find(day => day.date === date)?.labelId.toString()
      ?? (initialEvent ? resolveEventCalendarId(initialEvent) : defaultCalendarId ?? 'none'),
    other: (copied?.labelId === -1 ? { customName: copied.customName, customColor: copied.customColor } : null) as OtherLabel | null,
    privateToMe: Boolean(duplicateFrom || initialEvent?.privateToMe),
    // 직접 고르기 전에는 null. 팀 목록이 늦게 와도 처음 값을 맞춰 보여 준다.
    teamIds: null as number[] | null,
    important: Boolean(ev?.important),
    remindMinutes: ev?.remindMinutes ?? null,
    notes: ev?.notes ?? '',
    // 팀에서 나가 나만 보기가 된 일정은 예전 팀에 켠 메모 공개를 다음 팀에 물려주지 않는다.
    memoShared: Boolean(initialEvent?.memoShared && !initialEvent.privateToMe),
    dayLabelPicked: Boolean(copiedId),
    labelDropped: false,
    address: ev?.address ?? '',
    meetingUrl: ev?.meetingUrl ?? '',
    eventColor: ev?.eventColor ?? '',
  };
}

type Fields = ReturnType<typeof initialFields>;
type RepeatMode = 'NONE' | 'DAILY' | 'WEEKDAYS' | 'WEEKENDS' | 'WEEKLY' | 'MONTHLY' | 'YEARLY' | 'CUSTOM' | 'ADVANCED';
type AdvancedFrequency = 'DAILY' | 'WEEKLY' | 'MONTHLY' | 'YEARLY';
const minDate = '1900-01-01';
const maxDate = '2999-12-31';
const repeatWeekdays = [1, 2, 3, 4, 5, 6, 7];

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
  const mobile = Boolean(props.isMobile);
  const anchored = Boolean(props.anchorDate);
  const { eventAutoComplete, timeZone } = useSettingsPreferences().preferences;
  // 새 일정의 기본 날짜는 서울 기준이다. 달력에서 누른 칸은 선택한 시간대로 되돌려 찾는다.
  const slot = initialEvent || duplicateFrom || timeZone === storageZone ? null
    : convertSlot(props.anchorDate ?? props.defaultDate, props.anchorHour ?? props.defaultStartHour ?? 10, storageZone, timeZone);
  const anchorDate = slot && anchored ? slot.date : props.anchorDate;
  const popup = useCreatePopup(mobile ? undefined : anchorDate, slot && anchored ? slot.hour : props.anchorHour);
  const frame = useRef<HTMLDivElement>(null);
  const titleInput = useRef<HTMLInputElement>(null);
  useMobileDialog(mobile, popup, frame);
  const [original] = useState(() => initialFields(
    slot && props.anchorDate && props.defaultDate === slot.date ? { ...props, defaultDate: props.anchorDate } : props));
  const titleListId = React.useId();
  const recentTitles = React.useMemo(() => {
    if (!eventAutoComplete || !props.personalSchedules?.length) return [];
    const newest = [...props.personalSchedules].sort((a, b) => b.id - a.id);
    return [...new Set(newest.map(event => event.title.trim()).filter(Boolean))].slice(0, 10);
  }, [eventAutoComplete, props.personalSchedules]);
  const [autoOvernight, setAutoOvernight] = useState(!initialEvent && !duplicateFrom && original.date !== original.endDate);
  // 종일로 바꾸며 뺀 다음 날. 시각이 있는 일정으로 되돌리면 다시 더한다.
  const [droppedNight, setDroppedNight] = useState(false);
  const [fields, setFields] = useState(original);
  const { title, date, endDate, startTime, endTime, isAllDay, other, notes } = fields;
  const teams = props.teams ?? [];
  const manyTeams = teams.length > 1;
  const inTeams = (ids: (number | undefined)[]) => teams.filter(team => ids.includes(team.id)).map(team => team.id);
  const firstTeams = inTeams(duplicateFrom ? []
    : initialEvent ? (initialEvent.privateToMe ? [] : initialEvent.teamIds ?? [])
    : [props.currentTeamId]);
  // 창을 연 사이 새 일정을 보여 주려던 팀에서 빠지면, 남은 팀에 대신 보여 주지 않고 나만 보기로 둔다.
  const presetTeam = initialEvent || duplicateFrom ? undefined : firstTeams[0];
  const [lastPreset, setLastPreset] = useState(presetTeam);
  if (presetTeam !== lastPreset) {
    setLastPreset(presetTeam);
    if (lastPreset && !inTeams([lastPreset]).length && !fields.teamIds && !fields.privateToMe) {
      setFields(prev => ({ ...prev, teamIds: [], memoShared: false }));
    }
  }
  const teamIds = fields.teamIds ? inTeams(fields.teamIds) : firstTeams;
  // 직접 고른 범위는 창을 연 사이 팀이 하나로 줄거나 늘어도 그대로 지킨다.
  const privateToMe = manyTeams || fields.teamIds ? teamIds.length === 0 : fields.privateToMe;
  // 팀이 하나면 이미 보이던 일정의 팀은 서버가 그대로 두고, 새로 보여 줄 때만 그 팀을 적어 보낸다.
  const sharedWith = privateToMe ? undefined : manyTeams ? teamIds
    : teams.length === 1 && (!initialEvent || initialEvent.privateToMe) ? [teams[0].id] : undefined;
  const [manualReminder, setManualReminder] = useState(false);
  const [referenceTime, setReferenceTime] = useState(Date.now);
  const autoReminder = fields.important && !original.important && !manualReminder && original.remindMinutes === null;
  const [batch, setBatch] = useState<BatchSelection>({ dates: [], labelId: null });
  // 일부만 등록된 뒤 다시 시도할 때 처음 정한 날. 내용이 달라지면 이미 저장된 날짜가 중복으로 거절된다.
  const [retryFirst, setRetryFirst] = useState('');
  // 여러 날짜에 등록할 때는 가려진 시작 날짜가 아니라 고른 날짜 중 가장 이른 날로 알림을 정한다.
  const firstDate = retryFirst || (batch.dates.length ? [...batch.dates].sort()[0] : date);
  const startMs = Date.parse(firstDate + 'T' + (isAllDay ? '00:00' : startTime) + ':00+09:00');
  const remindMinutes = autoReminder && startMs - referenceTime > 3600000 ? 60 : fields.remindMinutes;
  const snapshot = fields.labelDropped ? null : initialEvent?.occurrenceLabel;
  const day = snapshot ? { ...snapshot, date } : dayLabels?.find(d => d.date === date);
  const calendarId = other ? '-1' : fields.calendarId;
  const invalidOther = other && !OtherLabelEditor.isValid(other);
  const [otherNudge, setOtherNudge] = useState(0);
  const nudgeOther = () => setOtherNudge(count => count + 1);
  const [repeatMode, setRepeatMode] = useState<RepeatMode>('NONE');
  const [until, setUntil] = useState('');
  const [endMode, setEndMode] = useState<'UNTIL' | 'COUNT'>('UNTIL');
  const [repeatCount, setRepeatCount] = useState('3');
  const [advancedFrequency, setAdvancedFrequency] = useState<AdvancedFrequency>('DAILY');
  const [repeatInterval, setRepeatInterval] = useState('1');
  const [advancedDays, setAdvancedDays] = useState<number[]>([]);
  const [monthDay, setMonthDay] = useState<number | null>(null);
  const [customDates, setCustomDates] = useState<string[]>([]);
  const [customDateInput, setCustomDateInput] = useState('');
  const weekday = weekdayOf(date);
  const startDayOfMonth = date ? Number(date.slice(-2)) : 1;
  const repeat: RepeatDraft | undefined = (() => {
    if (repeatMode === 'NONE') return undefined;
    if (repeatMode === 'CUSTOM') return { frequency: 'CUSTOM', dates: [...customDates].sort() };
    if (repeatMode === 'ADVANCED') {
      const draft: RepeatDraft = {
        frequency: advancedFrequency,
        weekdays: advancedFrequency === 'WEEKLY' ? [...advancedDays].sort((a, b) => a - b) : [],
      };
      const intervalNumber = Number(repeatInterval);
      if (intervalNumber !== 1) draft.interval = intervalNumber;
      if (advancedFrequency === 'MONTHLY') draft.monthDay = monthDay ?? startDayOfMonth;
      if (endMode === 'COUNT') draft.count = Number(repeatCount);
      else draft.until = until;
      return draft;
    }
    const preset: RepeatDraft = {
      frequency: repeatMode === 'WEEKDAYS' || repeatMode === 'WEEKENDS' || repeatMode === 'WEEKLY' ? 'WEEKLY' : repeatMode,
      until,
      weekdays: repeatMode === 'WEEKDAYS' ? [1, 2, 3, 4, 5] : repeatMode === 'WEEKENDS' ? [6, 7]
        : repeatMode === 'WEEKLY' ? [weekday] : [],
    };
    return preset;
  })();
  const recurring = Boolean(repeat || (initialEvent && props.isRecurring));
  const preview = previewRepeat(date, endDate, repeat);
  // 아직 고르지 않은 종료일은 잘못이 아니므로 경고 대신 칸 옆 안내로 보여 준다. 저장은 그대로 막는다.
  const [untilTouched, setUntilTouched] = useState(false);
  const repeatDays = repeatSpan(date, repeat?.frequency);
  const untilHint = repeatUntilHint(repeatDays);
  const untilWaiting = !untilTouched && !until && preview.error === untilHint;
  const [batchSession] = useState(newRequestId);
  const canBatch = !initialEvent && !duplicateFrom && !repeat && date === endDate && date >= minDate && date <= maxDate;
  const batching = batch.dates.length > 0;
  const labelOnly = batch.labelId !== null;
  const heading = labelOnly ? tr('근무 라벨 등록') : duplicateFrom ? tr('일정 복사') : initialEvent ? tr('일정 수정') : tr('새 일정');
  const labels = categories.filter(c => !OtherLabelEditor.matches(c) && Number(c.id) > 0)
    .map(c => ({ id: Number(c.id), name: c.label }));
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState('');
  const online = useNetworkStatus().online;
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
    setReferenceTime(Date.now());
    setFields(prev => ({ ...prev, ...patch }));
    setSaveError('');
    if ('other' in patch && !patch.other) setOtherNudge(0);
  }
  function toggleTeam(id: number) {
    const next = inTeams(teamIds.includes(id) ? teamIds.filter(item => item !== id) : [...teamIds, id]);
    change({ teamIds: next.join() === firstTeams.join() ? null : next, ...(next.length === 0 && { memoShared: false }) });
  }
  function changeStartTime(next: string) {
    const duration = timeToMinutes(endTime) - timeToMinutes(startTime) + (autoOvernight ? 1440 : 0);
    if (!endTime || (date !== endDate && !autoOvernight) || duration <= 0 || duration % 15 !== 0) {
      change({ startTime: next });
      return;
    }
    const end = timeToMinutes(next) + duration;
    const overnight = end >= 1440 && !batching && Boolean(date) && date < maxDate;
    setAutoOvernight(overnight);
    change({ startTime: next, endTime: minutesToTime(end % 1440), endDate: overnight ? addDays(date, 1) : date });
  }
  function changeStartDate(next: string) {
    if (next === date) return;
    const overnight = autoOvernight && !droppedNight;
    const dates = { date: next, ...(endDate === date || overnight ? {
      endDate: overnight && next && next < maxDate ? addDays(next, 1) : next,
    } : {}) };
    // 일정에 직접 지정한 라벨은 날짜를 바꿔도 유지한다.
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
  // 종일 일정은 시간대를 바꾸지 않으므로 누른 칸의 날짜로 맞춘다.
  function toggleAllDay() {
    if (slot && date === (isAllDay ? slot.date : original.date)) changeStartDate(isAllDay ? original.date : slot.date);
    // 자정에 끝나는 일정은 다음 날을 쓰지 않으므로 종일로 바꿀 때 그 날짜를 뺀다.
    const night = isAllDay ? droppedNight : endTime === '00:00' && (date ? endDate > date : autoOvernight);
    setDroppedNight(night && !isAllDay);
    setSaveError('');
    setFields(prev => ({
      ...prev, isAllDay: !isAllDay, endDate: night && prev.endDate ? addDays(prev.endDate, isAllDay ? 1 : -1) : prev.endDate,
    }));
  }
  // 근무 라벨은 시간대를 바꾸지 않으므로, 날짜를 고르지 않았으면 누른 칸의 날짜로 맞춘다.
  function alignBatch(next: BatchSelection): BatchSelection {
    if (!slot || date !== original.date || next.dates.length !== 1) return next;
    const [from, to] = next.labelId === null ? [slot.date, date] : [date, slot.date];
    return next.dates[0] === from && (next.labelId !== null) !== labelOnly ? { ...next, dates: [to] } : next;
  }
  function dropLabel() {
    change({
      calendarId: dayLabels?.find(d => d.date === date)?.labelId.toString() ?? 'none',
      dayLabelPicked: false, other: null, labelDropped: Boolean(initialEvent?.occurrenceLabel),
    });
  }
  const optionsChanged = batching || Boolean(repeat) || repeatMode !== 'NONE' || (Object.keys(original) as (keyof Fields)[])
    .some(key => key !== 'title' && original[key] !== fields[key]);
  const dirty = optionsChanged || title !== original.title || Boolean(props.switchKind && original.title);
  const dismiss = useEditorGuard(dirty, onClose, lock);
  const error = ([...title.trim()].length > 50 ? tr('일정 제목은 50자 이하여야 합니다.') : '')
    || rangeError(fields) || (untilWaiting ? '' : preview.error) || (fields.meetingUrl.trim() && !safeMeetingUrl(fields.meetingUrl)
    ? tr('회의 링크는 로그인 정보가 없는 올바른 https:// 주소를 입력해 주세요.') : '')
    || (notes.length > 2000 ? tr('메모는 2000자 이하여야 해요.') : '');
  const blocked = (batching && !canBatch) || (labelOnly
    ? !labels.some(label => label.id === batch.labelId)
    : !title.trim() || Boolean(error) || untilWaiting);
  const otherMissing = !batching && !labelOnly && Boolean(invalidOther);
  const limit = date ? addDays(date, 365) : maxDate;
  const lastAllowed = limit < maxDate ? limit : maxDate;
  const untilLimit = date ? addDays(date, repeatDays) : maxDate;
  const lastUntil = untilLimit < maxDate ? untilLimit : maxDate;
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
    if (!online) {
      setSaveError(tr('오프라인 상태라 저장하지 못했어요. 입력한 내용은 그대로 두었어요. 연결이 돌아오면 다시 시도해 주세요.'));
      return;
    }
    lock.current = true;
    setSaving(true);
    setSaveError('');
    try {
      const details = {
        title: trimmed,
        important: fields.important,
        startTime: isAllDay ? '00:00' : startTime,
        endTime: isAllDay ? '23:59' : endTime,
        eventColor: fields.eventColor, address: fields.address.trim(), meetingUrl: fields.meetingUrl.trim(),
        memoShared: !privateToMe && Boolean(notes.trim()) && fields.memoShared,
        ...(sharedWith && { teamIds: sharedWith }),
        privateToMe, remindMinutes: autoReminder && startMs - Date.now() <= 3600000 ? null : remindMinutes,
      };
      if (batching) {
        const result = await registerBatch(batch, {
          ...details, allDay: isAllDay, endTime: details.endTime || null, memo: notes.trim(),
        }, message => confirmDialog({ message, confirmLabel: tr('확인'), cancelLabel: tr('취소'), danger: true }), batchSession);
        if (!active.current) return;
        if (result.failed.length) {
          if (result.conflict || result.failed.length < batch.dates.length) props.onBatchChanged?.('');
          setBatch({ ...batch, dates: result.failed });
          if (result.failed.length < batch.dates.length) setRetryFirst(firstDate);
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
      ref={frame}
      onClick={dismiss}
      onKeyDown={(e) => { if (e.key === 'Escape') { e.stopPropagation(); dismiss(); } }}
      className={`fixed inset-0 z-50 flex items-center justify-center p-4 ${anchored ? '' : 'bg-light-on-surface/40 dark:bg-black/60 animate-backdrop-enter'}`}
    >
      <div
        onClick={(e) => {
          e.stopPropagation();
          if (mobile && e.target !== titleInput.current) titleInput.current?.blur();
        }}
        ref={popup}
        tabIndex={mobile ? -1 : undefined}
        style={mobile ? { maxHeight: '100%' } : undefined}
        role="dialog"
        aria-modal="true"
        aria-label={heading}
        className="create-popup w-full max-w-lg rounded-lg bg-light-surface dark:bg-dark-surface border border-light-outline-variant dark:border-dark-outline-variant shadow-xl p-gutter-lg flex flex-col gap-gutter-md max-h-[90vh] overflow-y-auto animate-modal-enter"
      >
        <div className="flex items-center justify-between">
          <div>
            <h2 className="font-headline text-sm font-semibold text-light-on-surface dark:text-dark-on-surface">
              {heading}
            </h2>
            <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
              {timeZone !== 'Asia/Seoul' && !labelOnly && <strong className="block">{tr('일정 입력과 저장은 서울 기준이에요. 달력에는 선택한 시간대로 보여요.')}</strong>}
              {labelOnly ? tr('선택한 날짜에 근무 라벨만 붙여요.')
                : batching ? tr('선택한 날짜마다 같은 일정을 하나씩 등록해요. 날짜 라벨은 바뀌지 않아요.')
                : duplicateFrom
                ? tr('복사본은 기본적으로 나만 보기이며 메모 공유는 꺼져 있어요. 초대 정보는 복사되지 않아요.')
                : null}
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
            {!labelOnly && <div className="flex flex-col gap-1.5">
              <label htmlFor="event-title" className="sr-only font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
                {tr('일정 제목')}
              </label>
              <input
                id="event-title"
                ref={titleInput}
                autoComplete="off"
                list={recentTitles.length ? titleListId : undefined}
                type="text"
                required
                autoFocus={!mobile}
                enterKeyHint={mobile ? 'done' : undefined}
                onKeyDown={mobile ? finishTitle : undefined}
                value={title}
                onChange={(e) => change({ title: e.target.value })}
                placeholder={tr('예: 프로덕트 싱크, 저녁 약속')}
                className="w-full px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md focus:outline-none focus:ring-2 focus:ring-light-primary dark:focus:ring-dark-primary"
              />
              <button type="button" aria-pressed={fields.important} onClick={() => change({ important: !fields.important })}
                className="inline-flex min-h-10 items-center self-start gap-1.5 rounded-full px-3 text-sm hover:bg-black/5 dark:hover:bg-white/10 aria-pressed:bg-amber-400/15">
                <span aria-hidden="true" className={fields.important ? 'text-lg text-amber-700 dark:text-amber-300' : 'text-lg'}>{fields.important ? '★' : '☆'}</span>
                {tr('중요 일정')}
                {autoReminder && <span className="text-xs opacity-80">· {remindMinutes === 60 ? tr('1시간 전') : tr('알림 없음')}</span>}
              </button>
              {recentTitles.length > 0 && (
                <datalist id={titleListId}>
                  {recentTitles.map(value => <option key={value} value={value} />)}
                </datalist>
              )}
            </div>}
            <div className="flex items-center justify-between flex-wrap gap-2">
              {!batching && <CreateTabs confirmSwitch={optionsChanged} switchKind={props.switchKind} title={title}
                date={slot && date === original.date ? slot.date : date} />}
              {canBatch && <BatchDates selected={date} labels={labels} busy={saving} value={batch}
                onChange={next => { setBatch(alignBatch(next)); if (!next.dates.length) setRetryFirst(''); setSaveError(''); }} />}
            </div>
            {!labelOnly && <>
            {!batching && <div className="create-dates grid grid-cols-2 gap-gutter-sm">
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
                  value={endDate} onChange={(e) => { setAutoOvernight(false); setDroppedNight(false); change({ endDate: e.target.value }); }}
                  className="w-full min-w-0 px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md"
                />
              </label>
            </div>}
            <div className="flex flex-wrap items-center gap-2">
              <button type="button" role="switch" aria-label={tr('하루 종일')} aria-checked={isAllDay}
                onClick={toggleAllDay}
                className="inline-flex items-center gap-1 text-sm rounded-lg p-2 aria-checked:bg-light-primary-soft dark:aria-checked:bg-dark-primary-soft">
                <span className="material-symbols-outlined" aria-hidden="true">{isAllDay ? 'check_circle' : 'schedule'}</span>
                {tr('하루 종일')}
              </button>
              {!isAllDay && <div className="create-times flex flex-1 flex-wrap min-w-[min(14rem,100%)] items-center gap-1">
                <TimeSelect label={tr('시작 시각')} value={startTime} onChange={changeStartTime} />
                <span aria-hidden="true">–</span>
                <TimeSelect label={tr('종료 시각')} value={endTime} onChange={endTime => { setAutoOvernight(false); change({ endTime }); }} empty={tr('종료 미정')} />
              </div>}
            </div>

            {error && <p role="alert" className="font-body text-body-sm text-light-error dark:text-dark-error">{error}</p>}
            {!error && !batching && <p className="sr-only font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
              {isAllDay ? tr('{0} · 종일', (date === endDate ? date : date + ' ~ ' + endDate))
                : date + ' ' + startTime + (endTime ? ' ~ ' + (endDate === date ? '' : endDate + ' ') + endTime : '')}
            </p>}

            <details open={Boolean(other || otherNudge)}>
              <summary>{tr('이 일정의 라벨')} · {selectedCategory?.label || tr('이 일정의 색상')}</summary>
            {!batching && <div className="flex flex-col gap-1.5">
              <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
                {tr('이 일정의 라벨')}
              </span>
              <div className="grid grid-cols-2 sm:grid-cols-3 gap-1.5">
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
                      onClick={() => active && !isOther && (snapshot || fields.dayLabelPicked) ? dropLabel() : change(isOther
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
                onRemove={snapshot?.labelId === -1 ? dropLabel : undefined}
                onCreateLabel={props.onCreateLabel && (async value => {
                  // 새 라벨은 즉시 선택하지만 일정과의 연결은 저장할 때 확정한다.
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
                {' '}{tr('라벨이 있는 일정을 처음 완료하면 활동 점수가 쌓여요.')}
              </p>
            </div>}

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
            </details>
            <div className={!batching && !initialEvent && !duplicateFrom && repeatMode === 'NONE' ? 'grid grid-cols-2 gap-3' : 'grid gap-2'}>
            {!batching && !initialEvent && !duplicateFrom && (
              <div className="flex flex-col gap-1.5">
                <div className="grid grid-cols-2 gap-3">
                  <label className={`flex min-w-0 flex-col gap-1.5 font-label text-label-md ${repeatMode === 'NONE' ? 'col-span-2' : repeatMode === 'CUSTOM' || repeatMode === 'ADVANCED' ? 'max-sm:col-span-2' : ''}`}>
                    {tr('반복')}
                    <select aria-label={tr('반복')} value={repeatMode} onChange={e => {
                      const next = e.target.value as RepeatMode;
                      setRepeatMode(next);
                      setSaveError('');
                      if (next === 'ADVANCED' && advancedDays.length === 0) setAdvancedDays([weekday]);
                      if (next === 'CUSTOM') setCustomDateInput('');
                    }} className="w-full min-w-0 rounded border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container-low px-2 py-2 text-body-md">
                      <option value="NONE">{tr('반복 없음')}</option>
                      <option value="DAILY">{tr('매일')}</option>
                      <option value="WEEKDAYS">{tr('평일마다 (월~금)')}</option>
                      <option value="WEEKENDS">{tr('주말마다 (토~일)')}</option>
                      <option value="WEEKLY">{date ? tr('매주 {0}요일', weekdayLabel(weekday % 7)) : tr('매주')}</option>
                      <option value="MONTHLY">{tr('매월{0}', date && tr(' {0}일', Number(date.slice(-2))))}</option>
                      <option value="YEARLY">{date ? tr('매년 {0}월 {1}일', Number(date.slice(5, 7)), Number(date.slice(-2))) : tr('매년')}</option>
                      <optgroup label={tr('사용자 지정')}>
                        <option value="CUSTOM">{tr('직접 날짜 선택')}</option>
                        <option value="ADVANCED">{tr('사용자 지정 반복…')}</option>
                      </optgroup>
                    </select>
                  </label>
                  {repeatMode !== 'NONE' && repeatMode !== 'CUSTOM' && repeatMode !== 'ADVANCED' && <label className="flex min-w-0 flex-col gap-1.5 font-label text-label-md">
                    {tr('반복 종료일')}
                    <input type="date" required min={date ? addDays(date, 1) : minDate} max={lastUntil} value={until}
                      aria-describedby={untilWaiting ? 'repeat-until-hint' : undefined}
                      onChange={e => { setUntil(e.target.value); setUntilTouched(true); setSaveError(''); }}
                      className="w-full min-w-0 rounded border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container-low px-2 py-2 text-body-md" />
                  </label>}
                </div>
                {untilWaiting && repeatMode !== 'ADVANCED' && <p id="repeat-until-hint" className="text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">{untilHint}</p>}
                {repeatMode === 'CUSTOM' && <fieldset className="flex flex-col gap-2 rounded border border-light-outline-variant dark:border-dark-outline-variant p-3">
                  <legend className="px-1 font-label text-label-md">{tr('직접 날짜 선택')}</legend>
                  <p className="text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                    {tr('시작일({0})은 항상 포함됩니다. 반복할 날짜를 하나씩 추가하세요.', date)}
                  </p>
                  <div className="flex flex-wrap items-end gap-2">
                    <label className="flex min-w-[10rem] flex-1 flex-col gap-1.5 font-label text-label-md">
                      {tr('추가할 날짜')}
                      <input type="date" min={date ? addDays(date, 1) : minDate} max={lastAllowed} value={customDateInput}
                        onChange={e => { setCustomDateInput(e.target.value); setSaveError(''); }}
                        className="w-full min-w-0 rounded border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container-low px-2 py-2 text-body-md" />
                    </label>
                    <button type="button" disabled={!customDateInput || customDates.includes(customDateInput)}
                      onClick={() => { setCustomDates(prev => [...new Set([...prev, customDateInput])].sort()); setCustomDateInput(''); setSaveError(''); }}
                      className="rounded border border-light-outline-variant dark:border-dark-outline-variant px-3 py-2 text-body-md disabled:opacity-50">
                      {tr('날짜 추가')}
                    </button>
                  </div>
                  {customDates.length > 0 && <div className="flex flex-wrap gap-1.5">
                    {customDates.map(selected => <button key={selected} type="button" aria-label={tr('날짜 제거: {0}', selected)}
                      onClick={() => setCustomDates(prev => prev.filter(value => value !== selected))}
                      className="rounded-full border border-light-outline-variant dark:border-dark-outline-variant px-2.5 py-1 text-body-sm">
                      {selected} ×
                    </button>)}
                  </div>}
                  <p className="text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                    {tr('최대 100회, 시작일 포함 366일 이내에서 선택할 수 있어요.')}
                  </p>
                </fieldset>}
                {repeatMode === 'ADVANCED' && <fieldset className="flex flex-col gap-2 rounded border border-light-outline-variant dark:border-dark-outline-variant p-3">
                  <legend className="px-1 font-label text-label-md">{tr('사용자 지정 반복')}</legend>
                  <div className="grid grid-cols-2 gap-3">
                    <label className="flex min-w-0 flex-col gap-1.5 font-label text-label-md">
                      {tr('반복 주기')}
                      <select value={advancedFrequency} onChange={e => {
                        const next = e.target.value as AdvancedFrequency;
                        setAdvancedFrequency(next);
                        if (next === 'WEEKLY' && advancedDays.length === 0) setAdvancedDays([weekday]);
                        if (next === 'MONTHLY' && monthDay === null) setMonthDay(startDayOfMonth);
                        setSaveError('');
                      }} className="w-full min-w-0 rounded border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container-low px-2 py-2 text-body-md">
                        <option value="DAILY">{tr('매일')}</option>
                        <option value="WEEKLY">{tr('매주')}</option>
                        <option value="MONTHLY">{tr('매월')}</option>
                        <option value="YEARLY">{tr('매년')}</option>
                      </select>
                    </label>
                    <label className="flex min-w-0 flex-col gap-1.5 font-label text-label-md">
                      {tr('반복 간격')}
                      <input type="number" min={1} max={100} value={repeatInterval}
                        onChange={e => { setRepeatInterval(e.target.value); setSaveError(''); }}
                        className="w-full min-w-0 rounded border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container-low px-2 py-2 text-body-md" />
                    </label>
                    {advancedFrequency === 'MONTHLY' && <label className="flex min-w-0 flex-col gap-1.5 font-label text-label-md">
                      {tr('매월 날짜')}
                      <select value={monthDay ?? startDayOfMonth} onChange={e => { setMonthDay(Number(e.target.value)); setSaveError(''); }}
                        className="w-full min-w-0 rounded border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container-low px-2 py-2 text-body-md">
                        {Array.from({ length: 31 }, (_, index) => index + 1).map(day => <option key={day} value={day}>{tr('{0}일', day)}</option>)}
                      </select>
                    </label>}
                    <label className="flex min-w-0 flex-col gap-1.5 font-label text-label-md">
                      {tr('반복 종료')}
                      <select value={endMode} onChange={e => { setEndMode(e.target.value as 'UNTIL' | 'COUNT'); setSaveError(''); }}
                        className="w-full min-w-0 rounded border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container-low px-2 py-2 text-body-md">
                        <option value="UNTIL">{tr('종료일 지정')}</option>
                        <option value="COUNT">{tr('횟수 지정')}</option>
                      </select>
                    </label>
                    {endMode === 'UNTIL' ? <label className="flex min-w-0 flex-col gap-1.5 font-label text-label-md">
                      {tr('반복 종료일')}
                      <input type="date" required min={date ? addDays(date, 1) : minDate} max={lastUntil} value={until}
                        aria-describedby={untilWaiting ? 'repeat-until-hint' : undefined}
                        onChange={e => { setUntil(e.target.value); setUntilTouched(true); setSaveError(''); }}
                        className="w-full min-w-0 rounded border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container-low px-2 py-2 text-body-md" />
                    </label> : <label className="flex min-w-0 flex-col gap-1.5 font-label text-label-md">
                      {tr('반복 횟수 (원본 포함)')}
                      <input type="number" min={2} max={100} value={repeatCount}
                        onChange={e => { setRepeatCount(e.target.value); setSaveError(''); }}
                        className="w-full min-w-0 rounded border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container-low px-2 py-2 text-body-md" />
                    </label>}
                  </div>
                  {untilWaiting && <p id="repeat-until-hint" className="text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">{untilHint}</p>}
                  {advancedFrequency === 'WEEKLY' && <fieldset className="flex flex-col gap-1.5">
                    <legend className="font-label text-label-md">{tr('반복할 요일')}</legend>
                    <div className="flex flex-wrap gap-1.5">
                      {repeatWeekdays.map(day => <label key={day} className="inline-flex items-center gap-1 rounded border border-light-outline-variant dark:border-dark-outline-variant px-2 py-1 text-body-sm">
                        <input type="checkbox" checked={advancedDays.includes(day)}
                          onChange={e => setAdvancedDays(prev => e.target.checked ? [...new Set([...prev, day])].sort((a, b) => a - b) : prev.filter(value => value !== day))} />
                        {weekdayLabel(day % 7)}
                      </label>)}
                    </div>
                  </fieldset>}
                  <p className="text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                    {tr('간격은 1~100 사이이며, 주기는 시작일을 기준으로 셉니다. 매월·매년 반복에서 해당 날짜가 없는 달이나 해는 건너뜁니다.')}
                  </p>
                </fieldset>}
                {repeatMode !== 'NONE' && <p role="status" className="text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                  {tr('{0}{1}각 일정에 같은 알림과 공개 범위가 적용돼요.', preview.count > 1 ? tr('첫 일정 포함 총 {0}회 · ', preview.count) : tr('최대 100회 · '),
                    (repeatMode === 'MONTHLY' || (repeatMode === 'ADVANCED' && advancedFrequency === 'MONTHLY')) && tr('해당 날짜가 없는 달은 건너뜁니다. '))}
                </p>}
              </div>
            )}

            <label className="flex flex-col gap-1.5">
              <span className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">{tr('알림')}</span>
              <select
                value={remindMinutes === null ? '' : String(remindMinutes)}
                onChange={(e) => {
                  setManualReminder(true);
                  change({ remindMinutes: e.target.value === '' ? null : Number(e.target.value) });
                }}
                className="w-full min-w-0 px-3 py-2 rounded bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface font-body text-body-md"
              >
                {REMIND_CHOICES.map((choice) => (
                  <option key={choice.minutes ?? 'none'} value={choice.minutes ?? ''} disabled={choice.minutes === MIDNIGHT && firstDate <= todayKey() && remindMinutes !== MIDNIGHT}>
                    {tr(choice.text)}
                  </option>
                ))}
              </select>
            </label>
            </div>

            <details open={Boolean(original.notes || initialEvent?.legacyLocalNote)}>
              <summary>{tr('메모')}</summary>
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
              <input type="checkbox" checked={!privateToMe && fields.memoShared} disabled={privateToMe || !notes.trim()} className="shrink-0"
                onChange={e => change({ memoShared: e.target.checked })} />
              {tr('메모도 팀원에게 공개 (기본은 나만 보기)')}
            </label>
            </details>
            <details open={Boolean(original.address || original.meetingUrl)}>
              <summary>{tr('장소 및 회의 링크')}</summary>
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
            </details>
            {manyTeams ? (
              <fieldset className="flex min-w-0 flex-col gap-1.5">
                <legend className="mb-1.5 font-label text-label-md text-light-on-surface dark:text-dark-on-surface">{tr('이 일정을 보여줄 팀')}</legend>
                <div className="flex flex-wrap gap-1.5">
                  {teams.map(team => (
                    <label key={team.id} className={`inline-flex min-h-9 max-w-full cursor-pointer items-center gap-2 rounded-full border px-3 font-body text-body-sm text-light-on-surface dark:text-dark-on-surface transition-colors ${
                      teamIds.includes(team.id)
                        ? 'border-light-primary dark:border-dark-primary bg-light-primary-soft dark:bg-dark-primary-soft'
                        : 'border-light-outline-variant dark:border-dark-outline-variant'
                    }`}>
                      <input type="checkbox" checked={teamIds.includes(team.id)} onChange={() => toggleTeam(team.id)}
                        className="w-4 h-4 shrink-0 accent-[#181A1A]" />
                      <span className="truncate">{team.name}</span>
                    </label>
                  ))}
                </div>
                <p role="status" className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                  {privateToMe ? tr('고른 팀이 없어서 나만 볼 수 있어요.') : tr('고른 팀의 달력에만 보여요.')}
                </p>
              </fieldset>
            ) : (
              <label className="flex items-center gap-2 font-body text-body-sm text-light-on-surface dark:text-dark-on-surface">
                <input
                  type="checkbox"
                  checked={privateToMe}
                  onChange={(e) => change({ privateToMe: e.target.checked, teamIds: e.target.checked ? [] : null, memoShared: false })}
                  className="w-4 h-4 shrink-0 accent-[#181A1A]"
                />
                {tr('나만 보기 (팀 달력에는 보이지 않아요)')}
              </label>
            )}

            </>}
            {saveError && <p ref={feedback} role="alert" className="font-body text-body-sm text-light-error dark:text-dark-error">{saveError}</p>}
            <div className="create-actions flex flex-wrap items-center justify-end gap-2 pt-1">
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
                  : duplicateFrom ? tr('복사본 저장') : initialEvent ? tr('저장') : repeat ? tr('반복 일정 추가') : tr('일정 추가')}
              </button>
            </div>
          </fieldset>
        </form>
      </div>
    </div>
  );
}
