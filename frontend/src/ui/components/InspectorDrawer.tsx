import { originalEndTime, slicesForDay, spoonsForSlice } from '../utils/eventDay';
import React, { useEffect, useMemo, useState } from 'react';
import { type CalendarCategoryConfig, type CalendarEvent, type DaySpoonSummary } from '../types/calendar';
import { formatMonthDay, formatSignedSpoons, formatSpoonCount, formatEventSchedule, formatSliceTime, getCalendarLabel, getEventColorClasses, getPrimaryMemberConfig, getSpoonMeterTone, safeMeetingUrl } from '../utils/calendarUtils';

export function ScheduleDetails({ event, readOnly = false }: { event: CalendarEvent; readOnly?: boolean }) {
  const url = safeMeetingUrl(event.meetingUrl);
  if (readOnly && !event.notes && !event.address && !url) return null;
  return <section aria-label="일정 상세 정보" className="p-gutter-md rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-gutter-sm break-words">
    {(event.notes || !readOnly) && <div>
      <h3 className="font-title text-title-sm">일정 메모{!readOnly && (event.memoShared && !event.privateToMe ? ' · 팀 공개' : ' · 나만 보기')}</h3>
      <p className="whitespace-pre-wrap font-body text-body-md">{event.notes || '등록한 계정 메모가 없어요.'}</p>
    </div>}
    {!readOnly && event.legacyLocalNote && <details><summary>이 브라우저의 이전 메모</summary>
      <p className="whitespace-pre-wrap">{event.legacyLocalNote}</p></details>}
    {event.address && <div><h3 className="font-title text-title-sm">장소·주소</h3><p>{event.address}</p></div>}
    {url && <div><h3 className="font-title text-title-sm">회의 링크</h3>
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
  readOnly?: boolean;
  onToggleRightPanel: (open: boolean) => void;
  onSelectEvent: (event: CalendarEvent | null) => void;
  onCreateOnDate: (dateIso: string) => void;
  onAddRestBuffer: (event: CalendarEvent) => void;
  onEditEvent: (event: CalendarEvent) => void;
  onDeleteEvent: (eventId: string) => void;
  pinnedMemo: string;
  onSavePinnedMemo: (memo: string) => void;
  categories?: CalendarCategoryConfig[];
  dayLabelId?: string | null;
  onPickLabel?: (categoryId: string) => void;
  /** 팀 달력: 고른 날짜에 팀원마다 붙인 라벨 (읽기만) */
  teamDayLabels?: {
    userId: number;
    name: string;
    label: string | null;
    swatchClass: string;
    avatarText?: string;
    badgeClass: string;
  }[];
}

export const InspectorDrawer: React.FC<InspectorDrawerProps> = ({
  selectedDate,
  dayEvents,
  daySummary,
  dailyCapacity,
  event,
  rightPanelOpen,
  readOnly = false,
  onToggleRightPanel,
  onSelectEvent,
  onCreateOnDate,
  onAddRestBuffer,
  onEditEvent,
  onDeleteEvent,
  pinnedMemo,
  onSavePinnedMemo,
  categories = [],
  dayLabelId = null,
  onPickLabel,
  teamDayLabels = [],
}) => {
  const [editingMemo, setEditingMemo] = useState(false);
  const [memoDraft, setMemoDraft] = useState(pinnedMemo);

  useEffect(() => {
    setMemoDraft(pinnedMemo);
  }, [pinnedMemo]);

  const sortedDayEvents = useMemo(() => slicesForDay(dayEvents, selectedDate), [dayEvents, selectedDate]);

  const tone = getSpoonMeterTone(daySummary, dailyCapacity);
  const mobileSheetOpen = rightPanelOpen || Boolean(event);

  const handleCloseMobile = () => {
    if (event) {
      onSelectEvent(null);
    }
    onToggleRightPanel(false);
  };

  const renderEventDetailView = (displayEvent: CalendarEvent, hideCollapseButton = false) => {
    const colorClasses = getEventColorClasses(displayEvent);
    const calLabel = getCalendarLabel(displayEvent);
    const primaryMember = getPrimaryMemberConfig(displayEvent);

    const timeString = formatEventSchedule(displayEvent);

    const spoonString =
      displayEvent.isAllDay
        ? `${calLabel} · 종일`
        : `${calLabel} · ${formatSignedSpoons(displayEvent.spoons)} 스푼`;

    return (
      <div className="flex flex-col gap-gutter-md h-full">
        <div className="flex items-center justify-between gap-2">
          <button
            type="button"
            onClick={() => onSelectEvent(null)}
            className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high font-label text-label-sm transition-colors"
          >
            <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
              arrow_back
            </span>
            <span>일정 목록으로</span>
          </button>

          <div className="flex items-center gap-1">
            {!readOnly && (<>
              <button
                type="button"
                onClick={() => onEditEvent(displayEvent)}
                aria-label="일정 수정"
                className="inline-flex items-center justify-center w-8 h-8 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
              >
                <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                  edit
                </span>
              </button>
              <button
                type="button"
                onClick={() => onDeleteEvent(displayEvent.id)}
                aria-label="일정 삭제"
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
                aria-label="일정 패널 접기"
                className="inline-flex items-center justify-center w-8 h-8 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
              >
                <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                  chevron_right
                </span>
              </button>
            )}
          </div>
        </div>

        <div className="flex flex-col gap-gutter-xs">
          <h2 className="font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface text-balance">
            {displayEvent.title}
          </h2>
          <p className="font-mono text-mono-md text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
            {timeString}
          </p>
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

        <ScheduleDetails event={displayEvent} readOnly={readOnly} />

        {!readOnly && !displayEvent.isAllDay && originalEndTime(displayEvent) && (
          <div className="mt-auto pt-2 flex flex-col gap-gutter-sm">
            <button
              type="button"
              onClick={() => onAddRestBuffer(displayEvent)}
              className="w-full inline-flex items-center justify-center gap-gutter-sm px-gutter-lg py-gutter-sm min-h-[40px] rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-md hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover transition-colors duration-state-change whitespace-nowrap"
            >
              15분 휴식 버퍼 추가
            </button>
          </div>
        )}
      </div>
    );
  };

  const renderScheduleOverview = (hideCollapseButton = false) => (
    <div className="flex flex-col gap-gutter-md h-full min-h-0">
      {/* Header: Selected Day + Add (+ Collapse on mobile/tablet sheets) */}
      <div className="flex items-start justify-between gap-2 shrink-0">
        <div>
          <p className="font-label text-label-sm tracking-wider text-light-primary dark:text-dark-primary">
            선택한 날짜
          </p>
          <h2 className="font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface tabular-nums">
            {formatMonthDay(selectedDate)}
          </h2>
        </div>

        <div className="flex items-center gap-1 shrink-0">
          <button
            type="button"
            onClick={() => onCreateOnDate(selectedDate)}
            aria-label="선택한 날짜에 일정 추가"
            title="일정 추가"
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
              aria-label="일정 패널 접기"
              title="패널 접기"
              className="inline-flex items-center justify-center w-8 h-8 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high text-light-on-surface-variant dark:text-dark-on-surface-variant hover:text-light-on-surface dark:hover:text-dark-on-surface transition-colors"
            >
              <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                chevron_right
              </span>
            </button>
          )}
        </div>
      </div>

      {/* 날짜 라벨 고르기 (서버 저장) */}
      {onPickLabel && categories.length > 0 && (
        <div className="flex flex-col gap-1.5 shrink-0">
          <span className="font-label text-label-sm tracking-wider text-light-on-surface-variant dark:text-dark-on-surface-variant">
            날짜 라벨
          </span>
          <div className="flex flex-wrap gap-1.5">
            {categories.map((category) => {
              const active = dayLabelId === category.id;
              return (
                <button
                  key={category.id}
                  type="button"
                  onClick={() => onPickLabel(category.id)}
                  aria-pressed={active}
                  className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-full border font-label text-label-sm transition-colors ${
                    active
                      ? 'bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink border-light-ink dark:border-dark-ink'
                      : 'bg-light-surface-container-lowest dark:bg-dark-surface-container border-light-outline-variant dark:border-dark-outline-variant text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                  }`}
                >
                  <span className={`w-2 h-2 rounded-sm ${category.swatchClass}`} aria-hidden="true" />
                  {category.label}
                </button>
              );
            })}
          </div>
          <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
            같은 라벨을 다시 누르면 떨어져요.
          </p>
        </div>
      )}

      {/* 팀 달력: 팀원마다 그날 붙인 라벨을 읽기만 한다 */}
      {teamDayLabels.length > 0 && (
        <div className="flex flex-col gap-1.5 shrink-0">
          <span className="font-label text-label-sm tracking-wider text-light-on-surface-variant dark:text-dark-on-surface-variant">
            팀 날짜 라벨
          </span>
          <div className="flex flex-col gap-1">
            {teamDayLabels.map((row) => (
              <div
                key={row.userId}
                className="flex items-center justify-between gap-2 px-2.5 py-1 rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant"
              >
                <span className="flex items-center gap-1.5 min-w-0">
                  <span
                    className={`inline-flex items-center justify-center w-5 h-5 rounded-full font-label text-[10px] shrink-0 ${row.badgeClass}`}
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
                    라벨 없음
                  </span>
                )}
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Selected Day Compact Spoon Strip */}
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

      {/* Scrollable Day Events List */}
      <div className="flex-1 min-h-0 overflow-y-auto flex flex-col gap-2 pr-0.5">
        {sortedDayEvents.length === 0 ? (
          <div className="p-gutter-md rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant flex flex-col items-start gap-2">
            <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
              {formatMonthDay(selectedDate)}에는 예정된 일정이 없습니다.
            </p>
            <button
              type="button"
              onClick={() => onCreateOnDate(selectedDate)}
              className="inline-flex items-center gap-1 px-3 py-1 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-sm"
            >
              <span className="material-symbols-outlined text-[14px]" aria-hidden="true">
                add
              </span>
              <span>일정 추가</span>
            </button>
          </div>
        ) : (
          sortedDayEvents.map((slice) => {
            const ev = slice.event;
            const colorClasses = getEventColorClasses(ev);
            const calLabel = getCalendarLabel(ev);
            const primaryMember = getPrimaryMemberConfig(ev);
            return (
              <button
                key={ev.id}
                type="button"
                onClick={() => onSelectEvent(ev)}
                className="w-full text-left p-3 rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant hover:border-light-ink/40 dark:hover:border-dark-ink/40 transition-colors flex items-start justify-between gap-2"
              >
                <div className="flex flex-col gap-1 min-w-0">
                  <span className={`inline-flex self-start px-2 py-0.5 rounded-full font-label text-label-sm ${colorClasses.badge}`}>
                    {calLabel}
                  </span>
                  <p className="font-title text-title-sm text-light-on-surface dark:text-dark-on-surface truncate">
                    {ev.title}
                  </p>
                  <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                    {ev.isAllDay ? '종일' : `${formatSliceTime(slice)} · ${formatSignedSpoons(spoonsForSlice(slice))} 스푼`}
                  </span>
                </div>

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
            );
          })
        )}
      </div>

      {/* Bottom Card: Pinned Memo */}
      <div className="flex flex-col gap-gutter-sm shrink-0 pt-1">
        {/* Pinned Memo Card */}
        <div className="p-3 rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-1.5">
          <div className="flex items-center justify-between gap-2">
            <span className="flex items-center gap-1.5 font-title text-title-sm text-light-on-surface dark:text-dark-on-surface">
              <span className="material-symbols-outlined text-[16px] text-light-primary dark:text-dark-primary" aria-hidden="true">
                description
              </span>
              <span>고정 메모</span>
            </span>
            <div className="flex items-center gap-2">
              <span className="font-label text-label-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                팀 공용
              </span>
              <button
                type="button"
                onClick={() => {
                  if (editingMemo) {
                    onSavePinnedMemo(memoDraft.trim() || pinnedMemo);
                    setEditingMemo(false);
                  } else {
                    setEditingMemo(true);
                  }
                }}
                className="font-label text-label-sm text-light-primary dark:text-dark-primary hover:underline"
              >
                {editingMemo ? '저장' : '수정'}
              </button>
            </div>
          </div>

          {editingMemo ? (
            <textarea
              rows={2}
              value={memoDraft}
              onChange={(e) => setMemoDraft(e.target.value)}
              className="w-full px-2 py-1.5 rounded bg-light-surface-container-low dark:bg-dark-surface-container-high border border-light-outline-variant dark:border-dark-outline-variant font-body text-body-sm text-light-on-surface dark:text-dark-on-surface focus:outline-none focus:ring-1 focus:ring-light-primary resize-none"
            />
          ) : (
            <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant text-pretty">
              {pinnedMemo}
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
      {/* Desktop Collapsible Inline Right Panel (md+) — Mirrors Left Sidebar Rail */}
      <aside
        aria-label="선택한 날짜 일정 및 상세"
        className={`hidden md:flex flex-col shrink-0 bg-light-surface-container-low dark:bg-dark-surface-container-low border-l border-light-outline-variant dark:border-dark-outline-variant overflow-hidden transition-[width] duration-300 ease-[cubic-bezier(0.2,0,0,1)] ${
          rightPanelOpen ? 'w-[56px] lg:w-[320px]' : 'w-[56px]'
        }`}
      >
        {/* Top Row directly below TopBar: Panel Collapse/Expand Icon (mirrors left panel) */}
        <div className="px-3 pt-3 pb-1 flex items-center justify-end shrink-0">
          <button
            type="button"
            onClick={() => onToggleRightPanel(!rightPanelOpen)}
            aria-expanded={rightPanelOpen}
            aria-label={rightPanelOpen ? '일정 패널 접기' : '일정 패널 펼치기'}
            title={rightPanelOpen ? '일정 패널 접기' : '일정 패널 펼치기'}
            className="inline-flex items-center justify-center w-8 h-8 rounded-full bg-light-surface-container-high/70 dark:bg-dark-surface-container-high/70 text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high hover:text-light-on-surface dark:hover:text-dark-on-surface transition-colors duration-state-change shrink-0"
          >
            <span className="material-symbols-outlined text-[18px] transition-transform duration-200" aria-hidden="true">
              {rightPanelOpen ? 'chevron_right' : 'chevron_left'}
            </span>
          </button>
        </div>

        {/* Rail vs Expanded Content Crossfade */}
        <div className="relative flex-1 min-h-0 overflow-hidden">
          {/* Compact Collapsed Rail Icons (mirrors left 56px rail) */}
          <div
            className={`absolute inset-x-0 top-0 bottom-0 flex flex-col items-center gap-2.5 py-2 transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] ${
              rightPanelOpen
                ? 'opacity-100 lg:opacity-0 lg:pointer-events-none lg:translate-x-2'
                : 'opacity-100 translate-x-0'
            }`}
          >
            <button
              type="button"
              onClick={() => onCreateOnDate(selectedDate)}
              aria-label="선택한 날짜에 일정 추가"
              title="새 일정"
              className="w-10 h-10 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink shadow-xs hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover hover:scale-105 active:scale-95 flex items-center justify-center transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] cursor-pointer"
            >
              <span className="material-symbols-outlined text-[20px]" aria-hidden="true">
                add
              </span>
            </button>

            <button
              type="button"
              onClick={() => onToggleRightPanel(true)}
              aria-label={`${formatMonthDay(selectedDate)} 요약 보기`}
              title={`${formatMonthDay(selectedDate)} · ${tone.label} (${compactSpoonLabel})`}
              className="w-9 h-9 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high hover:text-light-on-surface dark:hover:text-dark-on-surface flex flex-col items-center justify-center transition-colors duration-state-change"
            >
              <span className={`font-mono text-[11px] leading-none font-semibold tabular-nums ${tone.textClass}`}>
                {compactSpoonLabel}
              </span>
            </button>

            <div className="w-6 h-px bg-light-outline-variant/50 dark:bg-dark-outline-variant/50 my-0.5" />

            {/* Day Events Quick-Access Icons */}
            {sortedDayEvents.slice(0, 6).map((slice) => {
              const ev = slice.event;
              const colorClasses = getEventColorClasses(ev);
              const isSelected = ev.id === event?.id;
              return (
                <button
                  key={ev.id}
                  type="button"
                  onClick={() => onSelectEvent(ev)}
                  aria-label={`${ev.title} 상세 보기`}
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
              aria-label="고정 메모 보기"
              title="고정 메모"
              className="mt-auto mb-2 w-10 h-10 rounded-full bg-light-surface-container-high/80 dark:bg-dark-surface-container-high/80 text-light-primary dark:text-dark-primary border border-light-outline-variant/60 dark:border-dark-outline-variant/60 hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high flex items-center justify-center transition-colors duration-state-change"
            >
              <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                description
              </span>
            </button>
          </div>

          {/* Full Expanded Panel Content */}
          <div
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

      {/* Tablet Slide-Over Right Drawer (md to lg) */}
      <div
        onClick={handleCloseMobile}
        aria-hidden={!mobileSheetOpen}
        className={`hidden md:flex lg:hidden fixed inset-0 z-50 bg-light-on-surface/40 dark:bg-black/60 justify-end transition-opacity duration-200 ${
          mobileSheetOpen ? 'opacity-100 pointer-events-auto' : 'opacity-0 pointer-events-none'
        }`}
      >
        <aside
          onClick={(e) => e.stopPropagation()}
          aria-label="선택한 날짜 일정 및 상세"
          className={`w-[340px] h-full bg-light-surface-container-low dark:bg-dark-surface-container-low border-l border-light-outline-variant dark:border-dark-outline-variant p-gutter-lg flex flex-col overflow-y-auto transition-transform duration-300 ease-[cubic-bezier(0.2,0,0,1)] ${
            mobileSheetOpen ? 'translate-x-0' : 'translate-x-full'
          }`}
        >
          {sheetPanelBody}
        </aside>
      </div>

      {/* Mobile Bottom Sheet (< md) */}
      <div
        onClick={handleCloseMobile}
        aria-hidden={!mobileSheetOpen}
        className={`md:hidden fixed inset-0 z-50 bg-light-on-surface/40 dark:bg-black/60 flex items-end transition-opacity duration-200 ${
          mobileSheetOpen ? 'opacity-100 pointer-events-auto' : 'opacity-0 pointer-events-none'
        }`}
      >
        <div
          onClick={(e) => e.stopPropagation()}
          role="dialog"
          aria-modal="true"
          aria-label="선택한 날짜 일정 및 상세"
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
