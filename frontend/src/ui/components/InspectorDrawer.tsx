// 이 파일 한눈에 보기: InspectorDrawer.tsx
// 달력에서 오른쪽에 붙거나 아래에서 올라오는 일정 상세 화면이에요.
// 예를 들어 월간 달력에서 12일을 누르면 renderScheduleOverview가 하루 목록을 보여 줘요.
// 거기서 '치과 예약'을 누르면 PlannerApp.tsx가 선택한 일정을 찾아 다시 넘겨주고,
// 이번에는 renderEventDetailView가 한 건의 기간과 메모를 자세히 보여 줘요.
//
// [헷갈리기 쉬운 두 쌍]
// • 하루 목록의 시간은 오늘에 해당하는 부분이에요. 상세는 시작일부터 종료일까지 원본 전체예요.
// • 일정 메모는 특정 일정과 함께 계정에 저장해요. 목록 아래의 고정 메모는 이 브라우저에만 남아요.
// 버튼 이름 옆의 on...은 '이런 동작이 생기면 불러 주세요'라고 부모가 건네준 함수예요.
// 실제로 저장·삭제 요청을 보내는 부분은 PlannerApp.tsx의 handleSaveEvent와 handleDeleteEvent예요.

import { originalEndTime, slicesForDay, spoonsForSlice } from '../utils/eventDay';
import React, { useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import type { DayLabel, SpoonStatus } from '../../types';
import { labelTheme } from '../data/calendarConfig';
import { dayLabelIds, type DayCustomization as OtherLabel } from '../../dayLabelChoices';
import { OtherLabelEditor, type CreateLabel } from './OtherLabelEditor';
import { useEventQuickMenu, type OpenEventMenu } from './useEventQuickMenu';
import SpoonStatusBar from '../../SpoonStatusBar';
import { type CalendarCategoryConfig, type CalendarEvent, type DaySpoonSummary } from '../types/calendar';
import { formatMonthDay, formatSignedSpoons, formatSpoonCount, formatEventSchedule, formatSliceTime, getCalendarLabel, getEventColorClasses, getPrimaryMemberConfig, getSpoonMeterTone, safeMeetingUrl } from '../utils/calendarUtils';

// 일정 메모, 장소, 회의 링크 부분만 따로 뽑은 작은 컴포넌트예요. TeamPage.tsx도 이 부분을 재사용해요.
// readOnly는 읽기 전용이라는 뜻이에요. 팀의 공개 범위는 먼저 서버가 판단해 보내고 이 화면은 받은 내용 안에서 표시해요.
export function ScheduleDetails({ event, readOnly = false }: { event: CalendarEvent; readOnly?: boolean }) {
  // 주소가 형식에 맞지 않으면 빈 문자열이라 링크가 생기지 않아요. 읽기 전용에서 보여 줄 게 없으면 null로 끝내요.
  const url = safeMeetingUrl(event.meetingUrl);
  if (readOnly && !event.notes && !event.address && !url) return null;
  return <section aria-label="일정 상세 정보" className="p-gutter-md rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-gutter-sm break-words">
    {(event.notes || !readOnly) && <div>
      <h3 className="font-title text-title-sm">일정 메모{!readOnly && (event.memoShared && !event.privateToMe ? ' · 팀 공개' : ' · 나만 보기')}</h3>
      <p className="whitespace-pre-wrap font-body text-body-md">{event.notes || '등록한 계정 메모가 없어요.'}</p>
    </div>}
    {/* 이 브라우저의 옛 메모는 내 일정 상세에서만 별도로 펼칠 수 있어요. 계정 메모에 복사하는 작업은 EventModal에서 해요. */}
    {!readOnly && event.legacyLocalNote && <details><summary>이 브라우저의 이전 메모</summary>
      <p className="whitespace-pre-wrap">{event.legacyLocalNote}</p></details>}
    {event.address && <div><h3 className="font-title text-title-sm">장소·주소</h3><p>{event.address}</p></div>}
    {/* 회의 주소는 새 탭으로 열어요. rel 설정으로 새 탭에서 원래 탭에 접근하지 못하게 하고 출발 페이지 정보 전송을 막아요. */}
    {url && <div><h3 className="font-title text-title-sm">회의 링크</h3>
      <a className="underline break-all" href={url} target="_blank" rel="noopener noreferrer">{url}</a></div>}
  </section>;
}

// Props는 이 화면이 받는 값들의 약속이에요. dayEvents는 목록, event는 그중 선택한 하나이고 없으면 null이에요.
// 삭제에는 번호만 필요하고 수정에는 제목 등 기존 내용을 전부 채워야 해서 두 함수의 입력이 달라요.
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

// 홈 로고로 새로고침할 때 편집창을 열기만 한 경우에는 묻지 않아요.
function useDraftWarning(dirty: boolean) {
  useEffect(() => {
    if (!dirty) return;
    const warn = (event: BeforeUnloadEvent) => event.preventDefault();
    window.addEventListener('beforeunload', warn);
    return () => window.removeEventListener('beforeunload', warn);
  }, [dirty]);
}

// 날짜를 key로 사용해 다른 날로 이동하면 저장하지 않은 초안만 지워요.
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
  const picked = day ? dayLabelIds(day).map(String) : dayLabelId ? [dayLabelId] : [];
  const savedOther = picked.find(id => id === '-1' || categories.some(c => c.id === id && OtherLabelEditor.matches(c)));
  return (
    <div className="flex flex-col gap-1.5 shrink-0">
      <span className="font-label text-label-sm tracking-wider text-light-on-surface-variant dark:text-dark-on-surface-variant">
        날짜 라벨 (여러 개 선택 가능)
      </span>
      <div className="flex flex-wrap gap-1.5">
        {categories.map((category) => {
          const isOther = OtherLabelEditor.matches(category);
          const active = picked.includes(category.id) || (isOther && Boolean(savedOther));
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
          onRemove={savedOther ? () => { onPickLabel(savedOther); setDraft(null); } : undefined} />
      ) : (
        <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
          라벨을 누르면 붙고 다시 누르면 해제돼요. 기타는 눌러서 편집해요.
        </p>
      )}
    </div>
  );
}

// React.FC는 React가 화면을 만들 때 부르는 함수의 모양이에요. 중괄호로 입력들을 꺼내며 생략할 수 있는 칸에는 기본값도 정해요.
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
  // useState로 고정 메모를 편집 중인지, 임시로 어떤 글을 쓰고 있는지 기억해요. 저장한 값과 분리해 둬야 입력을 바로 바꾸지 않아도 돼요.
  const day = dayLabels?.find(d => d.date === selectedDate);
  const [editingMemo, setEditingMemo] = useState(false);
  const [memoDraft, setMemoDraft] = useState(pinnedMemo);
  useDraftWarning(editingMemo && memoDraft.trim() !== pinnedMemo);
  const quickMenu = useEventQuickMenu(onOpenEventMenu);

  const canEditEvent = (ev: CalendarEvent) =>
    !readOnly && !ev.id.startsWith('t-') && !ev.isHoliday && ev.calendarId !== 'holiday' && ev.colorLabel !== 'holiday-red';

  // 제스처와 더보기 버튼은 같은 원본 일정에만 열어요. 버튼은 일정 선택 버튼과 나란히 둬요.
  const eventMenu = (ev: CalendarEvent) => {
    if (!onOpenEventMenu || !ev.id.startsWith('s-') || !canEditEvent(ev)) return null;
    const gestures = quickMenu(ev);
    return {
      gestures,
      button: (
        <button
          {...gestures}
          type="button"
          aria-label={`${ev.title} 일정 더보기`}
          onClick={(e) => {
            const trigger = e.currentTarget;
            const { left, bottom } = trigger.getBoundingClientRect();
            onOpenEventMenu(ev, left, bottom, trigger);
          }}
          className="inline-flex items-center justify-center w-10 h-10 shrink-0 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high transition-colors"
        >
          <span aria-hidden="true" className="text-[22px] leading-none">⋯</span>
        </button>
      ),
    };
  };

  // useMemo는 목록과 날짜가 그대로라면 지난 계산을 재사용해요. 하루 구간으로 잘라 종일 먼저, 나머지는 이른 시각부터 보여 줘요.
  const sortedDayEvents = useMemo(() => slicesForDay(dayEvents, selectedDate), [dayEvents, selectedDate]);

  // tone에는 하루 부담에 맞는 문구와 색이 있어요. 좁은 화면에서는 펼침 상태이거나 선택한 일정이 있으면 상세 창을 보여 줘요.
  const tone = getSpoonMeterTone(daySummary, dailyCapacity);
  const mobileSheetOpen = rightPanelOpen || Boolean(event);

  // 선택한 일정과 펼침 상태를 둘 다 해제해야 모바일 창이 닫혀요. null을 보내 선택 해제를 표현해요.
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

  // 일정 한 건을 자세히 보여 주는 함수예요. 한 건의 카드 색, 날짜 라벨, 대표 팀원을 각각 찾아요.
  // hideCollapseButton이 참이면 접기 버튼이 이미 바깥에 있으니 안쪽 버튼을 생략해요.
  const renderEventDetailView = (displayEvent: CalendarEvent, hideCollapseButton = false) => {
    const colorClasses = getEventColorClasses(displayEvent);
    const calLabel = getCalendarLabel(displayEvent);
    const primaryMember = getPrimaryMemberConfig(displayEvent);
    const editable = canEditEvent(displayEvent);
    const eventLabels = categories.filter((category) => displayEvent.labelIds?.includes(Number(category.id)));
    const dayNames = categories.filter((category) => displayEvent.dayLabelIds?.includes(Number(category.id)));
    const rewardDiffers = eventLabels.length > 0 && (eventLabels.some((category) => !dayNames.includes(category))
      || dayNames.some((category) => Number(category.id) > 0 && !eventLabels.includes(category)));
    const menu = eventMenu(displayEvent);

    // 목록의 하루치와 달리 여기서는 원래 기간과 전체 예상 부담을 보여 줘요. 종일은 부담 수치 대신 '종일'이라고 써요.
    const timeString = formatEventSchedule(displayEvent);

    const spoonString =
      displayEvent.isAllDay
        ? `${calLabel} · 종일`
        : `${calLabel} · ${formatSignedSpoons(displayEvent.spoons)} 스푼`;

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
            <span>돌아가기</span>
          </button>

          <div className="flex items-center gap-1">
            {/* 팀 일정과 공휴일에는 수정·삭제를 보여 주지 않아요. */}
            {editable && (<>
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

        {/* 제목과 기간에만 제스처를 연결해 메모 선택과 회의 링크 사용을 방해하지 않아요. */}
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
              {timeString}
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

        {/* 보상은 일정을 저장할 때의 날짜 라벨로 정해져요. 그 뒤 날짜 라벨이 바뀌어 서로 다를 때만 알려 줘요. */}
        {dayNames.length > 1 && (
          <p className="font-label text-label-sm text-light-on-surface dark:text-dark-on-surface">
            날짜 라벨: {dayNames.map((category) => category.label).join(', ')}
          </p>
        )}
        {rewardDiffers && (
          <p className="font-label text-label-sm text-light-on-surface dark:text-dark-on-surface">
            보상 라벨: {eventLabels.map((category) => category.label).join(', ')}
          </p>
        )}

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
              {displayEvent.completed ? '완료 취소' : '완료하기'}
            </button>
            <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
              {displayEvent.completed ? '완료한 일정이에요. 취소해도 받은 스푼은 그대로예요.'
                : displayEvent.spoonReward ? `처음 완료하면 보상 스푼 ${displayEvent.spoonReward}개를 받아요. (주간·월간 한도까지)`
                : '일정 수정에서 날짜 라벨을 고르면 완료할 때 보상 스푼을 받을 수 있어요.'}
            </p>
          </div>
        )}

        {editable && onManageRepeat && (
          <button type="button" onClick={onManageRepeat} aria-haspopup="dialog"
            className="flex items-center gap-2 self-start rounded-full border border-light-outline-variant dark:border-dark-outline-variant px-3 py-2 text-body-sm hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high">
            <span className="material-symbols-outlined text-[18px]" aria-hidden="true">repeat</span>
            반복 설정 · 범위별 수정 및 삭제
          </button>
        )}

        {/* 이 파일 위쪽의 ScheduleDetails에 원본 일정과 읽기 전용 여부를 그대로 전달해요. */}
        <ScheduleDetails event={displayEvent} readOnly={readOnly} />

        {/* 종료 시각이 확정된 내 시간 지정 일정에만 휴식 추가를 보여 줘요. 실제 시작 시각은 ../utils/restBuffer.ts에서 계산해요. */}
        {editable && !displayEvent.isAllDay && originalEndTime(displayEvent) && (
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

  // 한 건을 고르지 않았을 때 보여 줄 하루 전체예요. 날짜 → 라벨 → 부담 막대 → 일정 목록 → 고정 메모 순서로 읽어 보세요.
  const renderScheduleOverview = (hideCollapseButton = false) => (
    <div className="flex flex-col gap-gutter-md h-full min-h-0 overflow-y-auto">
      {/* 선택일에 +를 누르면 창을 여는 함수를 호출해요. 팀 달력이라면 부모가 내 달력으로 전환해요. */}
      <div className="flex items-start justify-between gap-2 shrink-0">
        <div>
          <p className="font-label text-label-sm tracking-wider text-light-primary dark:text-dark-primary">
            선택한 날짜
          </p>
          <h2 tabIndex={-1} ref={hideCollapseButton ? desktopHeading : undefined} className="font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface tabular-nums">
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

      {!readOnly && spoonStatus && <SpoonStatusBar status={spoonStatus} />}

      {!readOnly && onPickLabel && categories.length > 0 && (
        <DateLabelPicker key={selectedDate} categories={categories} onPickLabel={onPickLabel} onCreateLabel={onCreateLabel}
          day={day} dayLabelId={dayLabelId ?? day?.labelId.toString() ?? null} />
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

      {/* 하루 예상 소모와 회복을 비교해 막대 크기와 숫자를 보여 줘요. 회복이 더 크면 차이를 음수로 표시해요. */}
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

      {/* 일정 선택과 더보기를 별도 버튼으로 두고, 좁은 화면에서도 한 카드에 함께 표시해요. */}
      <div className="flex-1 min-h-24 overflow-y-auto flex flex-col gap-2 pr-0.5">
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
            // slice 안의 event가 원본이에요. 오늘 구간의 시간·부담을 짧게 보여 주되 선택할 때는 원본을 넘겨요.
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
                      {ev.isAllDay ? '종일' : `${formatSliceTime(slice)} · ${formatSignedSpoons(spoonsForSlice(slice))} 스푼`}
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

      {/* 고정 메모는 이 계정과 브라우저에서만 열어요. 일정에 붙이는 메모의 공유 설정은 별개예요. */}
      <div className="flex flex-col gap-gutter-sm shrink-0 pt-1">
        {/* 수정 버튼으로 입력 칸을 열고 같은 자리에 생긴 저장 버튼을 눌러야 임시 글이 전달돼요. */}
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
                내 계정 · 이 기기
              </span>
              <button
                type="button"
                onClick={() => {
                  // 내용을 전부 지우고 저장하면 다음에 열어도 비어 있어요.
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
                {editingMemo ? '저장' : '수정'}
              </button>
            </div>
          </div>

          {editingMemo ? (
            <textarea
              rows={2}
              aria-label="고정 메모 내용"
              value={memoDraft}
              onChange={(e) => setMemoDraft(e.target.value)}
              className="w-full px-2 py-1.5 rounded bg-light-surface-container-low dark:bg-dark-surface-container-high border border-light-outline-variant dark:border-dark-outline-variant font-body text-body-sm text-light-on-surface dark:text-dark-on-surface focus:outline-none focus:ring-1 focus:ring-light-primary resize-none"
            />
          ) : (
            <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant text-pretty">
              {pinnedMemo || '수정을 눌러 내 메모를 남겨 보세요.'}
            </p>
          )}
        </div>
      </div>
    </div>
  );

  // event가 있으면 상세를, 없으면 하루 목록을 골라요. 두 번째 인수로 작은 화면에만 내부 접기 버튼을 넣어요.
  const desktopPanelBody = event ? renderEventDetailView(event, true) : renderScheduleOverview(true);
  const sheetPanelBody = event ? renderEventDetailView(event, false) : renderScheduleOverview(false);
  const netStress = Math.round((daySummary.drain - daySummary.recovery) * 10) / 10;
  const compactSpoonLabel =
    netStress < 0
      ? `-${formatSpoonCount(Math.abs(netStress))}`
      : `${formatSpoonCount(daySummary.netLoad)}`;

  return (
    <>
      {/* 오른쪽에 붙는 메뉴예요. 중간 폭에서는 아이콘만, 넓은 화면에서는 펼쳤을 때 상세 내용까지 보여 줘요. */}
      <aside
        inert={sheetOpen}
        aria-label="선택한 날짜 일정 및 상세"
        className={`hidden md:flex flex-col shrink-0 bg-light-surface-container-low dark:bg-dark-surface-container-low border-l border-light-outline-variant dark:border-dark-outline-variant overflow-hidden transition-[width] duration-300 ease-[cubic-bezier(0.2,0,0,1)] ${
          rightPanelOpen ? 'w-[56px] lg:w-[320px]' : 'w-[56px]'
        }`}
      >
        {/* !로 현재 열림 여부를 반대로 바꿔 달라고 요청해요. aria-expanded는 현재 상태를 화면 읽기 도구에도 알려 줘요. */}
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

        {/* 접은 내용과 펼친 내용의 투명도 및 클릭 가능 여부를 맞바꿔요. */}
        <div className="relative flex-1 min-h-0 overflow-hidden">
          {/* 접으면 추가·요약·일정·메모 바로가기만 좁은 세로 줄에 배치해요. */}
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

            {/* 첫 여섯 건만 바로가기로 표시해요. 누르면 같은 원본을 선택하므로 펼친 목록의 상세와 연결돼요. */}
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

          {/* 충분히 넓을 때 위에서 만든 데스크톱용 본문을 넣는 자리예요. */}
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

      {/* 중간 폭에서는 오른쪽에서 밀려오는 창이에요. 안쪽 클릭은 stopPropagation으로 바깥의 닫기 동작까지 전달되지 않게 해요. */}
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
          aria-label="선택한 날짜 일정 및 상세"
          className={`w-[340px] h-full bg-light-surface-container-low dark:bg-dark-surface-container-low border-l border-light-outline-variant dark:border-dark-outline-variant p-gutter-lg flex flex-col overflow-y-auto transition-transform duration-300 ease-[cubic-bezier(0.2,0,0,1)] ${
            mobileSheetOpen ? 'translate-x-0' : 'translate-x-full'
          }`}
        >
          {sheetPanelBody}
        </aside>
      </div>

      {/* 작은 화면에서는 같은 본문을 아래에서 위로 올려요. 목록과 상세를 결정하는 코드는 위쪽의 한 곳을 공유해요. */}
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
