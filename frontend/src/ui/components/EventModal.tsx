// 이 파일 한눈에 보기: EventModal.tsx
// 달력에서 새 일정을 누르거나 기존 일정을 수정할 때 열리는 입력 창이에요.
// 모달(modal)은 작은 창에서 입력하는 동안 뒤에 있는 달력의 다른 작업을 잠시 막는 화면을 말해요.
//
// [혼자 따라가 보기]
// ① 제목 칸에 공백만 넣어 보세요. 맨 아래 disabled 조건의 !title.trim()이 참이라 추가 버튼이 꺼져요.
// ② '치과 예약'을 적고 날짜와 시각을 맞게 두면 버튼을 누를 수 있어요. onChange → change → fields가 변해요.
// ③ 같은 날 22:00~07:00을 넣으면 rangeError가 이유를 알려 줘요. 종료 날짜를 다음 날로 고르면 그 오류는 사라져요.
// ④ 제출하면 handleSubmit이 부모 화면 PlannerApp.tsx의 handleSaveEvent에 내용을 넘겨요.
//    서버가 거절하면 입력한 내용을 고쳐 다시 보낼 수 있어요. 창을 닫고 다시 열면 새 초안이 만들어져요.
//
// JSX는 화면 모양을 태그로 적는 문법이에요. {title}은 지금 제목을 읽고 onClick={dismiss}는
// 나중에 클릭할 때 부를 함수를 연결해요. 아래 선언에서 이름을 찾고 실제 태그와 번갈아 보세요.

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

// 부모 화면에서 받는 재료와 동작을 props라고 해요. initialEvent가 없으면 추가, 있으면 수정이에요.
// ?가 있는 값은 생략할 수 있어요. CalendarEvent는 ../types/calendar.ts에서 정한 일정 한 건의 모양이에요.
interface EventModalProps {
  isOpen: boolean;
  isRecurring?: boolean;
  initialEvent: CalendarEvent | null;
  // 복사 원본은 초안을 채울 때만 써요. 원본 번호로 수정 요청을 보내지 않아요.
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
  // 새 일정은 아직 번호(id)가 없어서 Omit으로 그 칸을 뺐어요. 기존 번호와 날짜 라벨을 눌렀는지는 따로 넘겨요.
  // 결과가 바로 올 수도, 서버가 답한 뒤 Promise로 돌아올 수도 있어요. false면 입력 창을 유지해요.
  onSave: (eventData: Omit<CalendarEvent, 'id'>, existingId?: string, dayLabelPicked?: boolean, other?: OtherLabel, repeat?: RepeatDraft) => boolean | void | Promise<boolean | string | null | void>;
}

// 열 때 한 번만 원본을 읽는다. 부모의 새 categories 배열이나 저장 응답이 초안을 덮지 않는다.
// 조건 ? A : B는 참일 때 A, 거짓일 때 B를 골라요. 닫혀 있으면 null이라 화면에 아무것도 그리지 않아요.
// key가 달라지면 React가 새 입력 창으로 인식해요. {...props}는 받은 값들을 이름 그대로 넘겨요.
export const EventModal: React.FC<EventModalProps> = (props) => props.isOpen
  ? <EventForm key={props.duplicateFrom ? `copy:${props.duplicateFrom.id}` : props.initialEvent?.id ?? 'new'}
      {...props} initialEvent={props.duplicateFrom ? null : props.initialEvent} />
  : null;

// 수정·복사할 때 공통으로 채울 값만 ev에서 읽어요. 일정에 따로 정한 라벨은 복사하고, 날짜 라벨과 공유 설정은 복사하지 않아요.
// ev?.date는 일정이 있을 때에만 날짜를 꺼내고, ?? 뒤는 값이 없을 때 대신 쓸 기본값이에요.
function initialFields({ initialEvent, duplicateFrom, defaultDate, defaultStartHour = 10, defaultTitle = '', defaultCalendarId, dayLabels, categories }: EventModalProps) {
  const ev = duplicateFrom ?? initialEvent;
  const date = ev?.date ?? defaultDate;
  const copied = duplicateFrom?.occurrenceLabel;
  // 지운 라벨은 복사할 수 없으니 지금 고를 수 있는 라벨일 때만 그대로 골라 둬요.
  const copiedId = categories.find(c => Number(c.id) > 0 && c.id === String(copied?.labelId))?.id;
  // 종료 미정(null)과 원본 칸 자체가 없는 경우(undefined)를 구별해요. 화면을 그리려고 임시로 넣은 끝 시각이 저장되는 걸 막아요.
  // 옛 자료에 종료 날짜가 없고 끝 시각이 시작보다 이르면 밤을 넘긴 것으로 보고 다음 날을 넣어요.
  const rawEnd = ev?.sourceEndTime === undefined ? ev?.endTime : ev.sourceEndTime;
  const legacyNight = ev && !ev.isAllDay && rawEnd && rawEnd < ev.startTime;
  return {
    title: ev?.title ?? defaultTitle,
    date,
    endDate: ev?.endDate ?? (legacyNight ? addDays(date, 1) : date),
    isAllDay: Boolean(ev?.isAllDay),
    // 새 일정은 기본적으로 10:00~11:00이에요. 기존 일정의 종료가 미정이면 빈 칸을 유지해요.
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

// initialFields가 돌려주는 값의 모양을 Fields라고 불러요. 칸이 늘어나도 같은 선언을 두 군데 적지 않아도 돼요.
type Fields = ReturnType<typeof initialFields>;
const minDate = '1900-01-01';
const maxDate = '2999-12-31';

// 문제가 있으면 처음 발견한 이유를 글자로 돌려줘요. 모두 통과하면 빈 글자 ''예요.
// 날짜는 연도·월·일 순서로 자릿수가 고정돼서 앞뒤를 비교할 수 있어요. 오늘부터 365일 뒤까지는 오늘을 포함해 366일이에요.
function rangeError({ date, endDate, startTime, endTime, isAllDay }: Fields): string {
  if (!date || !endDate) return tr('시작 날짜와 종료 날짜를 모두 선택해 주세요.');
  if ([date, endDate].some(d => d < minDate || d > maxDate)) return tr('1900년부터 2999년까지의 날짜를 선택해 주세요.');
  if (endDate < date) return tr('종료 날짜는 시작 날짜와 같거나 그 이후여야 해요.');
  if (endDate > addDays(date, 365)) return tr('시작일과 종료일을 포함해 최대 366일까지 저장할 수 있어요.');
  // 종일이면 시각 검사를 건너뛰어요. 하루 일정만 끝 시각을 비울 수 있어요. 자정을 넘기면 종료 날짜도 직접 바꿔야 해요.
  if (!isAllDay) {
    if (!startTime) return tr('시작 시각을 입력해 주세요.');
    if (date !== endDate && !endTime) return tr('여러 날짜에 걸친 일정은 종료 시각이 필요해요.');
    if (date === endDate && endTime && endTime <= startTime) return tr('같은 날에는 종료 시각이 시작 시각보다 늦어야 해요. 자정을 넘기면 종료 날짜를 바꿔 주세요.');
  }
  return '';
}

// 실제로 입력을 기억하고 표시하는 화면이에요. useState는 다시 그릴 때도 기억할 값과 그 값을 바꾸는 함수를 돌려줘요.
function EventForm(props: EventModalProps) {
  const { initialEvent, duplicateFrom, categories, dayLabels, onClose, onSave } = props;
  // original은 처음 상태, fields는 지금 편집 중인 상태예요. 둘을 비교하면 작성 도중 닫을 때 버릴 내용이 있는지 알 수 있어요.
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
  // 기타를 직접 열었을 때만 이름이 필요해요. 편집을 취소하면 직전 선택이 그대로 남아요.
  const calendarId = other ? '-1' : fields.calendarId;
  const invalidOther = other && !OtherLabelEditor.isValid(other);
  // 기타 라벨 이름 없이 저장을 누른 횟수예요. 버튼을 꺼 두는 대신, 누르면 이름 칸으로 데려가 빨간 글씨로 알려 줘요.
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
  // useRef의 .current는 화면을 다시 그리기 전에도 바로 바뀌어요. lock은 빠른 연속 클릭을 막고 active는 창이 아직 있는지 알려 줘요.
  // 창이 사라지면 useEffect가 돌려준 정리 함수가 active를 꺼요. 늦은 응답이 엉뚱한 창을 닫지 않게 해요.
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

  // Partial은 일부 칸만 받아도 된다는 뜻이에요. change({ title: '치과 예약' })이라면 ...prev로 다른 칸을 복사한 뒤
  // ...patch로 제목만 덮어써요. 다시 입력하기 시작하면 직전의 저장 실패 안내를 지워요.
  function change(patch: Partial<Fields>) {
    setFields(prev => ({ ...prev, ...patch }));
    setSaveError('');
    // 기타 라벨 편집을 닫으면 빨간 안내도 지워서, 다시 열 때 처음 모습으로 보여요.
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
    // 날짜에 저장된 이름은 다른 날에 복사하지 않아요. 직접 쓴 새 초안은 시작일을 고쳐도 유지해요.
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
  // 배경·닫기·취소·Escape와 브라우저 뒤로 가기에 같은 확인을 적용해요. 저장하는 동안은 닫히지 않아요.
  const dirty = batching || Boolean(frequency) || (Object.keys(original) as (keyof Fields)[]).some(key => original[key] !== fields[key]);
  const dismiss = useEditorGuard(dirty, onClose, lock);
  // 날짜, 주소 형식, 메모 길이 순으로 처음 걸리는 경고를 골라요. 빈 글자는 || 오른쪽 검사로 넘어가요.
  // 제목 길이 50자 제한 같은 추가 검사는 자바 CalendarController에서도 하므로 이 검사를 통과해도 서버가 거절할 수 있어요.
  const error = (batching && [...title.trim()].length > 50 ? tr('일정 제목은 50자 이하여야 합니다.') : '')
    || rangeError(fields) || preview.error || (fields.meetingUrl.trim() && !safeMeetingUrl(fields.meetingUrl)
    ? tr('회의 링크는 로그인 정보가 없는 올바른 https:// 주소를 입력해 주세요.') : '')
    || (notes.length > 2000 ? tr('메모는 2000자 이하여야 해요.') : '');
  // 시작일에서 365일 뒤와 절대 마감일 중 더 빠른 날짜를 골라 종료일 입력의 상한으로 써요.
  const blocked = (batching && !canBatch) || (labelOnly
    ? !labels.some(label => label.id === batch.labelId)
    : !title.trim() || Boolean(error));
  // 기타 라벨 이름이 비었을 때는 버튼을 켜 둔 채 handleSubmit에서 막고 안내해요.
  const otherMissing = !batching && !labelOnly && Boolean(invalidOther);
  const limit = date ? addDays(date, 365) : maxDate;
  const lastAllowed = limit < maxDate ? limit : maxDate;
  const selectedCategory = categories.find(c => c.id === calendarId);
  const savedLabel = !fields.dayLabelPicked && !other && day?.labelId.toString() === calendarId ? day : undefined;
  const dayColor = other?.customColor ?? savedLabel?.customColor;
  const dayTheme = dayColor ? labelTheme(dayColor) : selectedCategory ?? labelTheme('gray');
  const layer = dayTheme.layer;

  // 아래 form을 제출할 때 여기로 와요. e는 제출 순간의 정보예요. preventDefault로 브라우저의 기본 페이지 이동을 막아요.
  // 예를 들어 '  치과 예약  '은 trim()으로 앞뒤만 떼어 '치과 예약'이 돼요. 빈 칸·입력 오류·저장 중에는 바로 돌아가요.
  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    const trimmed = title.trim();
    if (lock.current || blocked) return;
    if (otherMissing) {
      nudgeOther();
      return;
    }
    // 다음 클릭이 들어오기 전에 먼저 잠그고 버튼에 '저장 중…'을 표시해요.
    lock.current = true;
    setSaving(true);
    setSaveError('');
    try {
      // await는 부모가 처리 결과를 줄 때까지 이 함수의 다음 줄을 기다려요. 서버로 보낼 값은 부모가 이 객체에서 골라요.
      // 종일 일정에는 00:00과 23:59를 넣어요. 날짜 라벨과 별도로 고른 색이 있으면 그 색을 우선해요.
      const details = {
        title: trimmed,
        startTime: isAllDay ? '00:00' : startTime,
        endTime: isAllDay ? '23:59' : endTime,
        eventColor: fields.eventColor, address: fields.address.trim(), meetingUrl: fields.meetingUrl.trim(),
        // 공개 일정이고 실제 메모가 있고 메모 공유도 체크한 경우에만 참이에요. &&는 양쪽이 모두 참인지 살펴요.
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
      // 기다리던 창이 사라졌으면 더 처리하지 않아요. 실패(false)이면 아래로 내려가고 성공하면 닫아요.
      if (!active.current) return;
      if (ok === null) return;
      if (typeof ok === 'string') { setSaveError(ok); return; }
      if (ok !== false) { onClose(); return; }
    } catch {
      // 네트워크 오류도 false 응답처럼 처리해 현재 입력을 그대로 둔다.
    // 마지막 정리는 성공·실패 모두에서, 심지어 return으로 도중에 나갈 때도 실행돼요. 실패해도 다시 시도할 수 있게 잠금을 풀어요.
    } finally {
      lock.current = false;
      if (active.current) setSaving(false);
    }
    if (active.current) setSaveError(tr('일정을 저장하지 못했어요. 입력한 내용은 그대로예요. 다시 시도해 주세요.'));
  }

  // 바깥 배경 클릭은 dismiss로 가요. 안쪽에서 stopPropagation을 쓰면 입력 칸을 누른 클릭이 배경으로 번져 창이 닫히지 않아요.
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

        {/* 제출 버튼과 Enter가 같은 handleSubmit으로 이어져요. fieldset을 잠그면 안에 있는 입력 칸을 한꺼번에 잠글 수 있어요. */}
        <form onSubmit={handleSubmit} aria-busy={saving}>
          <fieldset disabled={saving} className="flex min-w-0 flex-col gap-gutter-md">
            {canBatch && <BatchDates selected={date} labels={labels} busy={saving} value={batch}
              onChange={next => { setBatch(next); setSaveError(''); }} />}
            {!labelOnly && <>
            <div className="flex flex-col gap-1.5">
              {/* htmlFor와 id가 같아 '일정 제목' 글자를 눌러도 입력 칸으로 가요. 입력한 새 글자는 e.target.value에서 얻어요.
                  value로 현재 값을 보여 주고 onChange로 바뀐 값을 다시 넣는 과정을 한 글자마다 반복해요. */}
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
              {/* 시작일과 종료일이 같았다면 시작일을 고칠 때 종료일도 함께 옮겨요. 여러 날 일정의 종료일은 따로 유지해요. */}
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

            {/* !는 참과 거짓을 뒤집어요. 종일이 아닐 때에만 시각 입력을 보여 주고 여러 날 일정에서만 끝 시각을 필수로 해요. */}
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

            {/* 입력 오류가 있으면 이유를, 없으면 실제로 저장하려는 날짜와 시간 요약을 보여 줘요. */}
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

            {/* 선택 상자에서 읽은 값은 글자예요. 예를 들어 '10'은 숫자 10으로, 알림 없음은 null로 되돌려요. */}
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

            {/* 옛 메모는 직접 눌러야 초안에 들어와요. 이미 적은 메모는 덮지 않고 처음 가져올 때 공유를 꺼요. */}
            {initialEvent?.legacyLocalNote && (
              <div className="rounded border p-3 text-sm">
                <p>{tr('이 브라우저에만 저장된 이전 메모가 있어요. 직접 가져오기 전에는 계정이나 팀에 전송하지 않아요.')}</p>
                <button type="button" disabled={Boolean(notes.trim())} className="mt-2 underline disabled:opacity-50"
                  onClick={() => change({ notes: initialEvent.legacyLocalNote!, memoShared: false })}>
                  {tr('이전 메모를 빈 계정 메모로 가져오기')}
                </button>
              </div>
            )}
            {/* 메모 공개 여부는 체크 상태(checked)로 읽어요. 나만 보기이거나 메모가 비어 있으면 켤 수 없어요. */}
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
            {/* '나만 보기' 스위치를 바꿀 때마다 메모 공유는 일단 꺼요. 나중에 공개로 바꾸더라도 예전 메모가 자동으로 공유되지 않게 해요. */}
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
              {/* type="submit" 버튼은 위의 form을 제출해요. 아래 조건 중 하나라도 참이면 비활성화돼요. */}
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
