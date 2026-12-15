import { eventZone, storageZone } from '../utils/calendarTimeZone';

import { originalEndTime, slicesForDay, spoonsForSlice } from '../utils/eventDay';
import React, { useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import type { DayLabel, SpoonStatus } from '../../types';
import { labelTheme } from '../data/calendarConfig';
import type { DayCustomization as OtherLabel } from '../../dayLabelChoices';
import { OtherLabelEditor, type CreateLabel } from './OtherLabelEditor';
import { useEventQuickMenu, type OpenEventMenu } from './useEventQuickMenu';
import SpoonStatusBar from '../../SpoonStatusBar';
import { type CalendarCategoryConfig, type CalendarEvent, type DaySpoonSummary } from '../types/calendar';
import { formatMonthDay, formatSignedSpoons, formatSpoonCount, formatEventSchedule, formatSliceTime, getCalendarLabel, getEventColorClasses, getPrimaryMemberConfig, getSpoonMeterTone, safeMeetingUrl } from '../utils/calendarUtils';
import { tr } from '../../i18n';

export function ScheduleDetails({ event, readOnly = false }: { event: CalendarEvent; readOnly?: boolean }) {
  const url = safeMeetingUrl(event.meetingUrl);
  if (readOnly && !event.notes && !event.address && !url) return null;
  return <section aria-label={tr('일정 상세 정보')} className="p-gutter-md rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-gutter-sm break-words">
    {(event.notes || !readOnly) && <div>
      <h3 className="font-title text-title-sm">{tr('일정 메모{0}', !readOnly && (event.memoShared && !event.privateToMe ? tr(' · 팀 공개') : tr(' · 나만 보기')))}</h3>
      <p className="whitespace-pre-wrap font-body text-body-md">{event.notes || tr('등록한 계정 메모가 없어요.')}</p>
    </div>}
    {!readOnly && event.legacyLocalNote && <details><summary>{tr('이 브라우저의 이전 메모')}</summary>
      <p className="whitespace-pre-wrap">{event.legacyLocalNote}</p></details>}
    {event.address && <div><h3 className="font-title text-title-sm">{tr('장소·주소')}</h3><p>{event.address}</p></div>}
    {url && <div><h3 className="font-title text-title-sm">{tr('회의 링크')}</h3>
      <a className="underline break-all" href={url} target="_blank" rel="noopener noreferrer">{url}</a></div>}
  </section>;
}

interface InspectorDrawerProps {
  selectedDate: string;
  dayEvents: CalendarEvent[];
  daySummary: DaySpoonSummary;
  dailyCapacity: number;
  event: CalendarEvent | null;
  rightPanelOpen: boolean;
  isDesktop?: boolean;
  desktopHeading?: React.Ref<HTMLHeadingElement>;
  readOnly?: boolean;
  onToggleRightPanel: (open: boolean) => void;
  onSelectEvent: (event: CalendarEvent | null) => void;
  onOpenEventMenu?: OpenEventMenu;
  overlayOpen?: boolean;
  onCreateOnDate: (dateIso: string) => void;
  onAddRestBuffer: (event: CalendarEvent) => void;
  onEditEvent: (event: CalendarEvent) => void;
  onDeleteEvent: (eventId: string) => void;
  onManageRepeat?: () => void;
  /** 내 일정의 완료·완료 취소. 없으면 버튼을 보여 주지 않아요. */
  onToggleComplete?: (event: CalendarEvent) => void;
  completing?: boolean;
  spoonStatus?: SpoonStatus | null;
  pinnedMemo: string;
  onSavePinnedMemo: (memo: string) => void;
  categories?: CalendarCategoryConfig[];
  dayLabelId?: string | null;
  dayLabels?: DayLabel[];
  onPickLabel?: (categoryId: string, other?: OtherLabel) => void;
  onCreateLabel?: CreateLabel;
  teamDayLabels?: {
    userId: number;
    name: string;
    label: string | null;
    swatchClass: string;
    avatarText?: string;
    badgeClass: string;
  }[];
}

function useDraftWarning(dirty: boolean) {
  useEffect(() => {
    if (!dirty) return;
    const warn = (event: BeforeUnloadEvent) => event.preventDefault();
    window.addEventListener('beforeunload', warn);
    return () => window.removeEventListener('beforeunload', warn);
  }, [dirty]);
}

function DateLabelPicker({ categories, day, dayLabelId, onPickLabel, onCreateLabel }: {
  categories: CalendarCategoryConfig[];
  day?: DayLabel;
  dayLabelId: string | null;
  onPickLabel: NonNullable<InspectorDrawerProps['onPickLabel']>;
  onCreateLabel?: CreateLabel;
}) {
  const [draft, setDraft] = useState<OtherLabel | null>(null);
  const original = OtherLabelEditor.draft(day);
  useDraftWarning(draft !== null && (draft.customName !== original.customName || draft.customColor !== original.customColor));
  const savedOther = dayLabelId === '-1' || categories.some(c => c.id === dayLabelId && OtherLabelEditor.matches(c));
  return (
    <div className="flex flex-col gap-1.5 shrink-0">
      <span className="font-label text-label-sm tracking-wider text-light-on-surface-variant dark:text-dark-on-surface-variant">
        {tr('날짜 라벨')}
      </span>
      <div className="flex flex-wrap gap-1.5">
        {categories.map((category) => {
          const isOther = OtherLabelEditor.matches(category);
          const active = dayLabelId === category.id || (isOther && dayLabelId === '-1');
          return (
            <button
              key={category.id}
              type="button"
              onClick={() => {
                if (isOther) setDraft(draft ?? original);
                else { setDraft(null); onPickLabel(category.id); }
              }}
              aria-expanded={isOther ? Boolean(draft) : undefined}
              aria-pressed={active}
              className={`inline-flex min-h-10 max-w-full items-center gap-1 px-2.5 py-1 rounded-full border font-label text-label-sm transition-colors ${
                active
                  ? 'bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink border-light-ink dark:border-dark-ink'
                  : 'bg-light-surface-container-lowest dark:bg-dark-surface-container border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
              }`}
            >
              <span className={`w-2 h-2 shrink-0 rounded-sm ${isOther && active && day?.customColor ? labelTheme(day.customColor).swatchClass : category.swatchClass}`} aria-hidden="true" />
              <span className="truncate">{category.label}{isOther && active && day?.customName && ` · ${day.customName}`}</span>
            </button>
          );
        })}
      </div>
      {draft ? (
        <OtherLabelEditor value={draft} onChange={setDraft} onCancel={() => setDraft(null)}
          onCreateLabel={onCreateLabel && (async value => {
            const result = await onCreateLabel(value);
            if (typeof result === 'number') setDraft(null);
            return result;
          })}
          onApply={value => { onPickLabel('-1', value); setDraft(null); }}
          onRemove={savedOther && dayLabelId ? () => { onPickLabel(dayLabelId); setDraft(null); } : undefined} />
      ) : (
        <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
          {tr('이 날짜의 기본 라벨이에요. 라벨을 따로 정한 일정은 바뀌지 않아요. 기타는 눌러서 편집하고, 다른 라벨은 다시 누르면 해제돼요.')}
        </p>
      )}
    </div>
  );
}

export const InspectorDrawer: React.FC<InspectorDrawerProps> = ({
  selectedDate,
  dayEvents,
  daySummary,
  dailyCapacity,
  event,
  rightPanelOpen,
  isDesktop = typeof window !== 'undefined' && window.matchMedia('(min-width: 64rem)').matches,
  desktopHeading,
  readOnly = false,
  onToggleRightPanel,
  onSelectEvent,
  onOpenEventMenu,
  overlayOpen = false,
  onCreateOnDate,
  onAddRestBuffer,
  onEditEvent,
  onDeleteEvent,
  onManageRepeat,
  onToggleComplete,
  completing = false,
  spoonStatus = null,
  pinnedMemo,
  onSavePinnedMemo,
  categories = [],
  dayLabelId = null,
  dayLabels,
  onPickLabel,
  onCreateLabel,
  teamDayLabels = [],
}) => {
  const day = dayLabels?.find(d => d.date === selectedDate);
  const [editingMemo, setEditingMemo] = useState(false);
  const [memoDraft, setMemoDraft] = useState(pinnedMemo);
  useDraftWarning(editingMemo && memoDraft.trim() !== pinnedMemo);
  const quickMenu = useEventQuickMenu(onOpenEventMenu);

  const canEditEvent = (ev: CalendarEvent) =>
    !readOnly && !ev.id.startsWith('t-') && !ev.isHoliday && ev.calendarId !== 'holiday' && ev.colorLabel !== 'holiday-red';

  const eventMenu = (ev: CalendarEvent) => {
    if (!onOpenEventMenu || !ev.id.startsWith('s-') || !canEditEvent(ev)) return null;
    const gestures = quickMenu(ev);
    return {
      gestures,
      button: (
        <button
          {...gestures}
          type="button"
          aria-label={tr('{0} 일정 더보기', ev.title)}
          onClick={(e) => {
            const trigger = e.currentTarget;
            const { left, bottom } = trigger.getBoundingClientRect();
            onOpenEventMenu(ev, left, bottom, trigger);
          }}
          className="inline-flex items-center justify-center w-10 h-10 shrink-0 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high transition-colors"
        >
          <span aria-hidden="true" className="text-[1.375rem] leading-none">⋯</span>
        </button>
      ),
    };
  };

  const sortedDayEvents = useMemo(() => slicesForDay(dayEvents, selectedDate), [dayEvents, selectedDate]);

  const tone = getSpoonMeterTone(daySummary, dailyCapacity);
  const mobileSheetOpen = rightPanelOpen || Boolean(event);

  const handleCloseMobile = () => {
    if (event) {
      onSelectEvent(null);
    }
    onToggleRightPanel(false);
  };

  const sheetOpen = !isDesktop && mobileSheetOpen;
  const phone = useRef<HTMLDivElement>(null);
  const tablet = useRef<HTMLElement>(null);
  const opener = useRef<HTMLElement | null>(null);
  useLayoutEffect(() => {
    if (!sheetOpen) {
      const target = opener.current;
      opener.current = null;
      if (!overlayOpen && target?.isConnected) target.focus({ preventScroll: true });
      return;
    }
    if (overlayOpen) return;
    const medium = window.matchMedia('(min-width: 48rem)');
    const focusSheet = () => {
      const panel = medium.matches ? tablet.current : phone.current;
      if (!panel || panel.contains(document.activeElement)) return;
      opener.current ??= document.activeElement as HTMLElement | null;
      panel.querySelector('h2')?.focus({ preventScroll: true });
    };
    focusSheet();
    medium.addEventListener('change', focusSheet);
    return () => medium.removeEventListener('change', focusSheet);
  }, [sheetOpen, overlayOpen, event?.id]);

  const onSheetKeyDown = (e: React.KeyboardEvent<HTMLElement>) => {
    if (!sheetOpen || overlayOpen || e.defaultPrevented || e.nativeEvent.isComposing) return;
    if (e.key === 'Escape') {
      e.preventDefault();
      handleCloseMobile();
    } else if (e.key === 'Tab') {
      const controls = [...e.currentTarget.querySelectorAll<HTMLElement>('button, a[href], input, textarea, select, [tabindex]')]
        .filter(el => el.tabIndex >= 0 && !el.matches(':disabled') && !el.closest('[inert], [hidden]'));
      const index = controls.indexOf(document.activeElement as HTMLElement);
      if (index < 0 || (e.shiftKey ? index === 0 : index === controls.length - 1)) {
        e.preventDefault();
        (e.shiftKey ? controls.at(-1) : controls[0])?.focus();
      }
    }
  };

  const renderEventDetailView = (displayEvent: CalendarEvent, hideCollapseButton = false) => {
    const colorClasses = getEventColorClasses(displayEvent);
    const calLabel = getCalendarLabel(displayEvent);
    const primaryMember = getPrimaryMemberConfig(displayEvent);
    const editable = canEditEvent(displayEvent);
    const menu = eventMenu(displayEvent);

    const timeString = formatEventSchedule(displayEvent);

    const spoonString =
      displayEvent.isAllDay
        ? tr('{0} · 종일', calLabel)
        : tr('{0} · {1} 스푼', calLabel, formatSignedSpoons(displayEvent.spoons));

    return (
      <div className="flex flex-col gap-gutter-md h-full min-h-0 overflow-y-auto">
        <div className="flex items-center justify-between gap-2 shrink-0">
          <button
            type="button"
            onClick={() => onSelectEvent(null)}
            className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high font-label text-label-sm transition-colors"
          >
            <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
              arrow_back
            </span>
            <span>{tr('돌아가기')}</span>
          </button>

          <div className="flex items-center gap-1">
            {editable && (<>
              <button
                type="button"
                onClick={() => onEditEvent(displayEvent)}
                aria-label={tr('일정 수정')}
                className="inline-flex items-center justify-center w-8 h-8 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
              >
                <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                  edit
                </span>
              </button>
              <button
                type="button"
                onClick={() => onDeleteEvent(displayEvent.id)}
                aria-label={tr('일정 삭제')}
                className="inline-flex items-center justify-center w-8 h-8 rounded-full text-light-error dark:text-dark-error hover:bg-light-error-container dark:hover:bg-dark-error-container"
              >
                <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                  delete
                </span>
              </button>
            </>)}
            {!hideCollapseButton && (
              <button
                type="button"
                onClick={handleCloseMobile}
                aria-label={tr('일정 패널 접기')}
                className="inline-flex items-center justify-center w-8 h-8 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
              >
                <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                  chevron_right
                </span>
              </button>
            )}
          </div>
        </div>

        <div className="flex items-start gap-2 shrink-0">
          <div
            {...menu?.gestures}
            tabIndex={menu ? -1 : undefined}
            className="flex min-w-0 flex-1 flex-col gap-gutter-xs [overflow-wrap:anywhere]"
          >
            <h2 tabIndex={-1} ref={hideCollapseButton ? desktopHeading : undefined} className="font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface text-balance">
              {displayEvent.title}
            </h2>
            <p className="font-mono text-mono-md text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
              {timeString}{eventZone(displayEvent) !== storageZone && ` · ${eventZone(displayEvent)}`}
            </p>
          </div>
          {menu?.button}
        </div>

        <div className="flex flex-wrap items-center gap-1.5">
          <span
            className={`inline-flex items-center gap-gutter-xs px-3 py-1 rounded-full font-label text-label-sm ${colorClasses.badge}`}
          >
            <span className="material-symbols-outlined text-[15px]" aria-hidden="true">
              {displayEvent.icon}
            </span>
            <span>{spoonString}</span>
          </span>
          {primaryMember && (
            <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full bg-light-surface-container dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant font-label text-label-sm text-light-on-surface dark:text-dark-on-surface">
              <span>{primaryMember.name}</span>
            </span>
          )}
        </div>

        {/* 처음 완료할 때만 보상을 줘요. 실제로 받은 개수는 서버가 한도를 보고 정해요. */}
        {editable && onToggleComplete && (
          <div className="flex flex-col gap-1.5 shrink-0">
            <button
              type="button"
              disabled={completing}
              onClick={() => onToggleComplete(displayEvent)}
              className={`w-full inline-flex items-center justify-center gap-gutter-sm px-gutter-lg py-gutter-sm min-h-11 rounded-full border font-label text-label-md transition-colors disabled:opacity-50 ${
                displayEvent.completed
                  ? 'border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                  : 'border-light-ink dark:border-dark-ink bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover'
              }`}
            >
              <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                {displayEvent.completed ? 'undo' : 'check_circle'}
              </span>
              {displayEvent.completed ? tr('완료 취소') : tr('완료하기')}
            </button>
            <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
              {displayEvent.completed ? tr('완료한 일정이에요. 취소해도 받은 스푼은 그대로예요.')
                : displayEvent.spoonReward ? tr('처음 완료하면 보상 스푼 {0}개를 받아요. (주간·월간 한도까지)', displayEvent.spoonReward)
                : tr('일정 수정에서 라벨을 고르면 완료할 때 보상 스푼을 받을 수 있어요.')}
            </p>
          </div>
        )}

        {editable && onManageRepeat && (
          <button type="button" onClick={onManageRepeat} aria-haspopup="dialog"
            className="flex items-center gap-2 self-start rounded-full border border-light-outline-variant dark:border-dark-outline-variant px-3 py-2 text-body-sm hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high">
            <span className="material-symbols-outlined text-[18px]" aria-hidden="true">repeat</span>
            {tr('반복 설정 · 범위별 수정 및 삭제')}
          </button>
        )}

        <ScheduleDetails event={displayEvent} readOnly={readOnly} />

        {editable && !displayEvent.isAllDay && originalEndTime(displayEvent) && (
          <div className="mt-auto pt-2 flex flex-col gap-gutter-sm">
            <button
              type="button"
              onClick={() => onAddRestBuffer(displayEvent)}
              className="w-full inline-flex items-center justify-center gap-gutter-sm px-gutter-lg py-gutter-sm min-h-[40px] rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-md hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover transition-colors duration-state-change whitespace-nowrap"
            >
              {tr('15분 휴식 버퍼 추가')}
            </button>
          </div>
        )}
      </div>
    );
  };

  const renderScheduleOverview = (hideCollapseButton = false) => (
    <div className="flex flex-col gap-gutter-md h-full min-h-0 overflow-y-auto">
      <div className="flex items-start justify-between gap-2 shrink-0">
        <div>
          <p className="font-label text-label-sm tracking-wider text-light-primary dark:text-dark-primary">
            {tr('선택한 날짜')}
          </p>
          <h2 tabIndex={-1} ref={hideCollapseButton ? desktopHeading : undefined} className="font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface tabular-nums">
            {formatMonthDay(selectedDate)}
          </h2>
        </div>

        <div className="flex items-center gap-1 shrink-0">
          <button
            type="button"
            onClick={() => onCreateOnDate(selectedDate)}
            aria-label={tr('선택한 날짜에 일정 추가')}
            title={tr('일정 추가')}
            className="inline-flex items-center justify-center w-8 h-8 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high text-light-primary dark:text-dark-primary hover:bg-light-surface-container-highest dark:hover:bg-dark-surface-container-highest transition-colors"
          >
            <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
              add
            </span>
          </button>
          {!hideCollapseButton && (
            <button
              type="button"
              onClick={handleCloseMobile}
              aria-label={tr('일정 패널 접기')}
              title={tr('패널 접기')}
              className="inline-flex items-center justify-center w-8 h-8 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high text-light-on-surface-variant dark:text-dark-on-surface-variant hover:text-light-on-surface dark:hover:text-dark-on-surface transition-colors"
            >
              <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                chevron_right
              </span>
            </button>
          )}
        </div>
      </div>

      {!readOnly && spoonStatus && <SpoonStatusBar status={spoonStatus} />}

      {!readOnly && onPickLabel && categories.length > 0 && (
        <DateLabelPicker key={selectedDate} categories={categories} onPickLabel={onPickLabel} onCreateLabel={onCreateLabel}
          day={day} dayLabelId={dayLabelId ?? day?.labelId.toString() ?? null} />
      )}

      {teamDayLabels.length > 0 && (
        <div className="flex flex-col gap-1.5 shrink-0">
          <span className="font-label text-label-sm tracking-wider text-light-on-surface-variant dark:text-dark-on-surface-variant">
            {tr('팀 날짜 라벨')}
          </span>
          <div className="flex flex-col gap-1">
            {teamDayLabels.map((row) => (
              <div
                key={row.userId}
                className="flex items-center justify-between gap-2 px-2.5 py-1 rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant"
              >
                <span className="flex items-center gap-1.5 min-w-0">
                  <span
                    className={`inline-flex items-center justify-center w-5 h-5 rounded-full font-label text-[0.625rem] shrink-0 ${row.badgeClass}`}
                  >
                    {row.avatarText}
                  </span>
                  <span className="font-body text-body-sm text-light-on-surface dark:text-dark-on-surface truncate">
                    {row.name}
                  </span>
                </span>
                {row.label ? (
                  <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-light-surface-container dark:bg-dark-surface-container-high font-label text-label-sm text-light-on-surface dark:text-dark-on-surface shrink-0">
                    <span className={`w-2 h-2 rounded-sm ${row.swatchClass}`} aria-hidden="true" />
                    {row.label}
                  </span>
                ) : (
                  <span className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant shrink-0">
                    {tr('라벨 없음')}
                  </span>
                )}
              </div>
            ))}
          </div>
        </div>
      )}

      <div className="px-3 py-2 rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant flex items-center justify-between gap-2 shrink-0">
        <span className={`font-label text-label-sm ${tone.textClass}`}>{tone.label}</span>
        <div className="flex items-center gap-2">
          <div className="w-16 h-1.5 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high overflow-hidden">
            <div
              className={`h-full rounded-full transition-all duration-surface-enter ${tone.barGradientClass}`}
              style={{ width: `${daySummary.percent}%` }}
            />
          </div>
          <span className={`font-mono text-mono-sm tabular-nums ${tone.textClass}`}>
            {daySummary.drain - daySummary.recovery < 0
              ? `-${formatSpoonCount(Math.abs(Math.round((daySummary.drain - daySummary.recovery) * 10) / 10))}`
              : `${formatSpoonCount(daySummary.netLoad)}/${dailyCapacity}`}
          </span>
        </div>
      </div>

      <div className="flex-1 min-h-24 overflow-y-auto flex flex-col gap-2 pr-0.5">
        {sortedDayEvents.length === 0 ? (
          <div className="p-gutter-md rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant flex flex-col items-start gap-2">
            <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
              {tr('{0}에는 예정된 일정이 없습니다.', formatMonthDay(selectedDate))}
            </p>
            <button
              type="button"
              onClick={() => onCreateOnDate(selectedDate)}
              className="inline-flex items-center gap-1 px-3 py-1 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-sm"
            >
              <span className="material-symbols-outlined text-[14px]" aria-hidden="true">
                add
              </span>
              <span>{tr('일정 추가')}</span>
            </button>
          </div>
        ) : (
          sortedDayEvents.map((slice) => {
            const ev = slice.event;
            const colorClasses = getEventColorClasses(ev);
            const calLabel = getCalendarLabel(ev);
            const primaryMember = getPrimaryMemberConfig(ev);
            const menu = eventMenu(ev);
            return (
              <div
                key={ev.id}
                className="flex w-full shrink-0 items-center rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant hover:border-light-ink/40 dark:hover:border-dark-ink/40 transition-colors"
              >
                <button
                  type="button"
                  {...menu?.gestures}
                  onClick={() => onSelectEvent(ev)}
                  className={`flex min-w-0 flex-1 items-start justify-between gap-2 p-3 rounded-md text-left ${menu ? 'pr-1' : ''}`}
                >
                  <span className="flex flex-col gap-1 min-w-0">
                    <span className={`max-w-full truncate self-start px-2 py-0.5 rounded-full font-label text-label-sm ${colorClasses.badge}`}>
                      {calLabel}
                    </span>
                    <span className="font-title text-title-sm text-light-on-surface dark:text-dark-on-surface truncate">
                      {ev.completed && '✓ '}{ev.title}
                    </span>
                    <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                      {ev.isAllDay ? tr('종일') : tr('{0} · {1} 스푼', formatSliceTime(slice), formatSignedSpoons(spoonsForSlice(slice)))}
                    </span>
                  </span>

                  {primaryMember && (
                    <span
                      title={primaryMember.name}
                      className={`inline-flex items-center justify-center w-6 h-6 rounded-full font-label text-label-sm shrink-0 mt-0.5 ${primaryMember.badgeClass}`}
                    >
                      {primaryMember.avatarText ?? (
                        <span className="material-symbols-outlined text-[13px]" aria-hidden="true">
                          {primaryMember.icon}
                        </span>
                      )}
                    </span>
                  )}
                </button>
                {menu?.button}
              </div>
            );
          })
        )}
      </div>

      <div className="flex flex-col gap-gutter-sm shrink-0 pt-1">
        <div className="p-3 rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-1.5">
          <div className="flex items-center justify-between gap-2">
            <span className="flex items-center gap-1.5 font-title text-title-sm text-light-on-surface dark:text-dark-on-surface">
              <span className="material-symbols-outlined text-[16px] text-light-primary dark:text-dark-primary" aria-hidden="true">
                description
              </span>
              <span>{tr('고정 메모')}</span>
            </span>
            <div className="flex items-center gap-2">
              <span className="font-label text-label-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                {tr('내 계정 · 이 기기')}
              </span>
              <button
                type="button"
                onClick={() => {
                  if (editingMemo) {
                    onSavePinnedMemo(memoDraft.trim());
                    setEditingMemo(false);
                  } else {
                    setMemoDraft(pinnedMemo);
                    setEditingMemo(true);
                  }
                }}
                className="font-label text-label-sm text-light-primary dark:text-dark-primary hover:underline"
              >
                {editingMemo ? tr('저장') : tr('수정')}
              </button>
            </div>
          </div>

          {editingMemo ? (
            <textarea
              rows={2}
              aria-label={tr('고정 메모 내용')}
              value={memoDraft}
              onChange={(e) => setMemoDraft(e.target.value)}
              className="w-full px-2 py-1.5 rounded bg-light-surface-container-low dark:bg-dark-surface-container-high border border-light-outline-variant dark:border-dark-outline-variant font-body text-body-sm text-light-on-surface dark:text-dark-on-surface focus:outline-none focus:ring-1 focus:ring-light-primary resize-none"
            />
          ) : (
            <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant text-pretty">
              {pinnedMemo || tr('수정을 눌러 내 메모를 남겨 보세요.')}
            </p>
          )}
        </div>
      </div>
    </div>
  );

  const desktopPanelBody = event ? renderEventDetailView(event, true) : renderScheduleOverview(true);
  const sheetPanelBody = event ? renderEventDetailView(event, false) : renderScheduleOverview(false);
  const netStress = Math.round((daySummary.drain - daySummary.recovery) * 10) / 10;
  const compactSpoonLabel =
    netStress < 0
      ? `-${formatSpoonCount(Math.abs(netStress))}`
      : `${formatSpoonCount(daySummary.netLoad)}`;

  return (
    <>
      <aside
        inert={sheetOpen}
        aria-label={tr('선택한 날짜 일정 및 상세')}
        className={`hidden md:flex flex-col shrink-0 bg-light-surface-container-low dark:bg-dark-surface-container-low border-l border-light-outline-variant dark:border-dark-outline-variant overflow-hidden transition-[width] duration-300 ease-[cubic-bezier(0.2,0,0,1)] ${
          rightPanelOpen ? 'w-[56px] lg:w-[320px]' : 'w-[56px]'
        }`}
      >
        <div className="px-3 pt-3 pb-1 flex items-center justify-end shrink-0">
          <button
            type="button"
            onClick={() => onToggleRightPanel(!rightPanelOpen)}
            aria-expanded={rightPanelOpen}
            aria-label={rightPanelOpen ? tr('일정 패널 접기') : tr('일정 패널 펼치기')}
            title={rightPanelOpen ? tr('일정 패널 접기') : tr('일정 패널 펼치기')}
            className="inline-flex items-center justify-center w-8 h-8 rounded-full bg-light-surface-container-high/70 dark:bg-dark-surface-container-high/70 text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high hover:text-light-on-surface dark:hover:text-dark-on-surface transition-colors duration-state-change shrink-0"
          >
            <span className="material-symbols-outlined text-[18px] transition-transform duration-200" aria-hidden="true">
              {rightPanelOpen ? 'chevron_right' : 'chevron_left'}
            </span>
          </button>
        </div>

        <div className="relative flex-1 min-h-0 overflow-hidden">
          <div
            inert={isDesktop && rightPanelOpen}
            className={`absolute inset-x-0 top-0 bottom-0 flex flex-col items-center gap-2.5 py-2 transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] ${
              rightPanelOpen
                ? 'opacity-100 lg:opacity-0 lg:pointer-events-none lg:translate-x-2'
                : 'opacity-100 translate-x-0'
            }`}
          >
            <button
              type="button"
              onClick={() => onCreateOnDate(selectedDate)}
              aria-label={tr('선택한 날짜에 일정 추가')}
              title={tr('새 일정')}
              className="w-10 h-10 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink shadow-xs hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover hover:scale-105 active:scale-95 flex items-center justify-center transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] cursor-pointer"
            >
              <span className="material-symbols-outlined text-[20px]" aria-hidden="true">
                add
              </span>
            </button>

            <button
              type="button"
              onClick={() => onToggleRightPanel(true)}
              aria-label={tr('{0} 요약 보기', formatMonthDay(selectedDate))}
              title={`${formatMonthDay(selectedDate)} · ${tone.label} (${compactSpoonLabel})`}
              className="w-9 h-9 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high hover:text-light-on-surface dark:hover:text-dark-on-surface flex flex-col items-center justify-center transition-colors duration-state-change"
            >
              <span className={`font-mono text-[0.6875rem] leading-none font-semibold tabular-nums ${tone.textClass}`}>
                {compactSpoonLabel}
              </span>
            </button>

            <div className="w-6 h-px bg-light-outline-variant/50 dark:bg-dark-outline-variant/50 my-0.5" />

            {sortedDayEvents.slice(0, 6).map((slice) => {
              const ev = slice.event;
              const colorClasses = getEventColorClasses(ev);
              const isSelected = ev.id === event?.id;
              return (
                <button
                  key={ev.id}
                  type="button"
                  {...eventMenu(ev)?.gestures}
                  onClick={() => onSelectEvent(ev)}
                  aria-label={tr('{0} 상세 보기', ev.title)}
                  title={`${ev.title} · ${formatSliceTime(slice)}`}
                  className={`w-9 h-9 rounded-full flex items-center justify-center transition-all duration-state-change ${
                    isSelected
                      ? 'bg-light-surface-container-high dark:bg-dark-surface-container-high ring-1 ring-light-ink dark:ring-dark-ink'
                      : 'hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                  }`}
                >
                  <span
                    className={`w-5 h-5 rounded-sm flex items-center justify-center ${colorClasses.badge}`}
                    aria-hidden="true"
                  >
                    <span className="material-symbols-outlined text-[12px]" aria-hidden="true">
                      {ev.icon}
                    </span>
                  </span>
                </button>
              );
            })}

            <button
              type="button"
              onClick={() => {
                onSelectEvent(null);
                onToggleRightPanel(true);
              }}
              aria-label={tr('고정 메모 보기')}
              title={tr('고정 메모')}
              className="mt-auto mb-2 w-10 h-10 rounded-full bg-light-surface-container-high/80 dark:bg-dark-surface-container-high/80 text-light-primary dark:text-dark-primary border border-light-outline-variant/60 dark:border-dark-outline-variant/60 hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high flex items-center justify-center transition-colors duration-state-change"
            >
              <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                description
              </span>
            </button>
          </div>

          <div
            inert={!rightPanelOpen}
            key={event?.id ?? 'overview'}
            className={`hidden lg:flex w-[320px] h-full px-gutter-lg pb-gutter-lg pt-2 flex-col min-h-0 overflow-hidden transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] ${
              rightPanelOpen
                ? 'opacity-100 translate-x-0 animate-view-enter'
                : 'opacity-0 translate-x-4 pointer-events-none'
            }`}
          >
            {desktopPanelBody}
          </div>
        </div>
      </aside>

      <div
        onClick={handleCloseMobile}
        inert={!mobileSheetOpen || overlayOpen}
        aria-hidden={!mobileSheetOpen}
        className={`hidden md:flex lg:hidden fixed inset-0 z-50 bg-light-on-surface/40 dark:bg-black/60 justify-end transition-opacity duration-200 ${
          mobileSheetOpen ? 'opacity-100 pointer-events-auto' : 'opacity-0 pointer-events-none'
        }`}
      >
        <aside
          ref={tablet}
          role={sheetOpen && window.matchMedia('(min-width: 48rem)').matches ? 'dialog' : undefined}
          aria-modal={sheetOpen && !overlayOpen}
          onKeyDown={onSheetKeyDown}
          onClick={(e) => e.stopPropagation()}
          aria-label={tr('선택한 날짜 일정 및 상세')}
          className={`w-[340px] h-full bg-light-surface-container-low dark:bg-dark-surface-container-low border-l border-light-outline-variant dark:border-dark-outline-variant p-gutter-lg flex flex-col overflow-y-auto transition-transform duration-300 ease-[cubic-bezier(0.2,0,0,1)] ${
            mobileSheetOpen ? 'translate-x-0' : 'translate-x-full'
          }`}
        >
          {sheetPanelBody}
        </aside>
      </div>

      <div
        onClick={handleCloseMobile}
        inert={!mobileSheetOpen || overlayOpen}
        aria-hidden={!mobileSheetOpen}
        className={`md:hidden fixed inset-0 z-50 bg-light-on-surface/40 dark:bg-black/60 flex items-end transition-opacity duration-200 ${
          mobileSheetOpen ? 'opacity-100 pointer-events-auto' : 'opacity-0 pointer-events-none'
        }`}
      >
        <div
          onClick={(e) => e.stopPropagation()}
          ref={phone}
          onKeyDown={onSheetKeyDown}
          role="dialog"
          aria-modal={mobileSheetOpen && !overlayOpen}
          aria-label={tr('선택한 날짜 일정 및 상세')}
          className={`w-full max-h-[85vh] rounded-t-xl bg-light-surface-container-low dark:bg-dark-surface-container-low border-t border-light-outline-variant dark:border-dark-outline-variant p-gutter-lg flex flex-col gap-gutter-md overflow-y-auto transition-transform duration-300 ease-[cubic-bezier(0.2,0,0,1)] ${
            mobileSheetOpen ? 'translate-y-0' : 'translate-y-full'
          }`}
        >
          <div className="w-10 h-1 rounded-full bg-light-outline-variant dark:bg-dark-outline-variant mx-auto shrink-0" />
          {sheetPanelBody}
        </div>
      </div>
    </>
  );
};
