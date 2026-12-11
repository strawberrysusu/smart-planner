import React, { useEffect, useRef, useState } from 'react';
import { MEMBER_CONFIGS } from '../data/seedEvents';
import { type AppSection, type MemberConfig, type MemberId, type ViewMode } from '../types/calendar';
import { formatSpoonCount, formatYearMonth } from '../utils/calendarUtils';
import { PentaskLogo } from './PentaskLogo';

interface TopBarProps {
  activeSection: AppSection;
  onChangeSection: (section: AppSection) => void;
  selectedDate: string;
  viewMode: ViewMode;
  onViewModeChange: (mode: ViewMode) => void;
  onOpenMobileDrawer: () => void;
  onOpenSearch: () => void;
  onToday: () => void;
  onPrev: () => void;
  onNext: () => void;
  weeklyTotalLoad: number;
  weeklyTotalDrain: number;
  weeklyTotalRecovery: number;
  weeklyCapacity: number;
  weeklyPercent: number;
  weeklyIdealMin: number;
  weeklyIdealMax: number;
  weeklyStatusText: string;
  dailyCapacity: number;
  taskCompletedCount: number;
  taskTotalCount: number;
  isDark: boolean;
  onToggleTheme: () => void;
  onOpenProfile: () => void;
  activeMembers: Record<MemberId, boolean>;
  onToggleMember: (memberId: MemberId) => void;
  onOpenSchedulePanel: () => void;
  members?: MemberConfig[];
  profileInitial?: string;
  notificationSlot?: React.ReactNode;
}

const VIEW_LABELS: Record<ViewMode, { label: string; shortcut: string }> = {
  day: { label: '일간', shortcut: 'D' },
  week: { label: '주간', shortcut: 'W' },
  month: { label: '월간', shortcut: 'M' },
};

export const TopBar: React.FC<TopBarProps> = ({
  activeSection,
  onChangeSection,
  selectedDate,
  viewMode,
  onViewModeChange,
  onOpenMobileDrawer,
  onOpenSearch,
  onToday,
  onPrev,
  onNext,
  weeklyTotalLoad,
  weeklyTotalDrain,
  weeklyTotalRecovery,
  weeklyCapacity,
  weeklyPercent,
  weeklyIdealMin,
  weeklyIdealMax,
  weeklyStatusText,
  dailyCapacity,
  taskCompletedCount,
  taskTotalCount,
  isDark,
  onToggleTheme,
  onOpenProfile,
  activeMembers,
  onToggleMember,
  onOpenSchedulePanel,
  members = MEMBER_CONFIGS,
  profileInitial = '나',
  notificationSlot,
}) => {
  const [viewMenuOpen, setViewMenuOpen] = useState(false);
  const [spoonMenuOpen, setSpoonMenuOpen] = useState(false);
  const viewMenuRef = useRef<HTMLDivElement | null>(null);
  const spoonMenuRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (!viewMenuOpen && !spoonMenuOpen) return;
    const handleClickOutside = (e: MouseEvent) => {
      if (viewMenuOpen && viewMenuRef.current && !viewMenuRef.current.contains(e.target as Node)) {
        setViewMenuOpen(false);
      }
      if (spoonMenuOpen && spoonMenuRef.current && !spoonMenuRef.current.contains(e.target as Node)) {
        setSpoonMenuOpen(false);
      }
    };
    const handleEscape = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setViewMenuOpen(false);
        setSpoonMenuOpen(false);
      }
    };
    document.addEventListener('mousedown', handleClickOutside);
    window.addEventListener('keydown', handleEscape);
    return () => {
      document.removeEventListener('mousedown', handleClickOutside);
      window.removeEventListener('keydown', handleEscape);
    };
  }, [viewMenuOpen, spoonMenuOpen]);

  const monthLabel = formatYearMonth(selectedDate);
  const formattedLoad = formatSpoonCount(weeklyTotalLoad);
  const formattedDrain = formatSpoonCount(weeklyTotalDrain);
  const formattedRecovery = formatSpoonCount(weeklyTotalRecovery);
  const formattedIdealMin = formatSpoonCount(weeklyIdealMin);
  const formattedIdealMax = formatSpoonCount(weeklyIdealMax);
  const headerHumanMembers = members.filter((m) => !m.isVirtual);

  let idealGuidance =
    '현재 권장 구간 안에 있어 집중 업무와 회복의 균형이 안정적으로 유지되고 있습니다.';
  if (weeklyPercent > 90) {
    idealGuidance =
      '주간 한도에 근접했습니다. 산책이나 휴식 버퍼(-)를 배치해 과부하를 낮추는 것을 권장합니다.';
  } else if (weeklyPercent > 75) {
    idealGuidance =
      '권장 상한(75%)을 넘었습니다. 추가 업무 배치보다 짧은 회복 블록을 끼워 넣는 편이 좋습니다.';
  } else if (weeklyPercent < 35) {
    idealGuidance =
      '여유로운 페이스입니다. 중요 업무를 더 배정하거나 현재처럼 회복 중심으로 보낼 수 있습니다.';
  }

  const prevLabel = viewMode === 'month' ? '이전 달' : viewMode === 'day' ? '이전 날' : '이전 주';
  const nextLabel = viewMode === 'month' ? '다음 달' : viewMode === 'day' ? '다음 날' : '다음 주';

  return (
    <header className="h-14 md:h-16 px-3 md:px-gutter-md border-b border-light-outline-variant/50 md:border-light-outline-variant dark:border-dark-outline-variant bg-light-surface dark:bg-dark-surface flex items-center justify-between gap-2 md:gap-gutter-md sticky top-0 z-30 shrink-0">
      {/* Left Zone */}
      <div className="flex items-center gap-2 md:gap-gutter-md min-w-0">
        {/* Mobile Menu Button */}
        <button
          type="button"
          onClick={onOpenMobileDrawer}
          aria-label="메뉴 열기"
          className="md:hidden inline-flex items-center justify-center w-9 h-9 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high hover:text-light-on-surface dark:hover:text-dark-on-surface transition-colors duration-state-change shrink-0"
        >
          <span className="material-symbols-outlined text-[20px]" aria-hidden="true">
            menu
          </span>
        </button>

        {/* Brand Logo (pentask) */}
        <div className="flex items-center gap-1.5 md:gap-gutter-sm lg:pr-gutter-sm shrink-0">
          <div className="w-7 h-7 md:w-8 md:h-8 lg:w-9 lg:h-9 rounded-md bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink flex items-center justify-center shadow-xs">
            <PentaskLogo className="w-4 h-4 md:w-[18px] md:h-[18px] lg:w-5 lg:h-5" />
          </div>
          <span className="hidden lg:inline font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface tracking-tight whitespace-nowrap">
            pentask
          </span>
          <h1 className="lg:hidden font-headline text-title-md md:text-headline-md text-light-on-surface dark:text-dark-on-surface tabular-nums whitespace-nowrap">
            {activeSection === 'tasks' ? '할 일' : monthLabel}
          </h1>
        </div>

        {/* Date Navigation (when in Calendar mode) */}
        {activeSection === 'calendar' ? (
          <div className="hidden md:flex items-center gap-1 lg:gap-gutter-sm shrink-0">
            <button
              type="button"
              onClick={onToday}
              className="inline-flex items-center justify-center px-3 lg:px-gutter-md py-gutter-xs min-h-[36px] rounded-full bg-light-surface-container-lowest dark:bg-dark-surface-container-low text-light-on-surface dark:text-dark-on-surface border border-light-outline-variant dark:border-dark-outline-variant font-label text-label-md hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-high transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] active:scale-[0.97] whitespace-nowrap shrink-0"
            >
              오늘
            </button>

            <div className="flex items-center gap-0.5 lg:gap-gutter-xs">
              <button
                type="button"
                onClick={onPrev}
                aria-label={prevLabel}
                className="inline-flex items-center justify-center w-9 h-9 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high hover:text-light-on-surface dark:hover:text-dark-on-surface transition-all duration-200 active:scale-95"
              >
                <span className="material-symbols-outlined text-[18px] lg:text-[20px]" aria-hidden="true">
                  chevron_left
                </span>
              </button>
              <button
                type="button"
                onClick={onNext}
                aria-label={nextLabel}
                className="inline-flex items-center justify-center w-9 h-9 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high hover:text-light-on-surface dark:hover:text-dark-on-surface transition-all duration-200 active:scale-95"
              >
                <span className="material-symbols-outlined text-[18px] lg:text-[20px]" aria-hidden="true">
                  chevron_right
                </span>
              </button>
            </div>

            <h1 className="hidden lg:block font-headline text-headline-lg text-light-on-surface dark:text-dark-on-surface pl-gutter-xs tabular-nums whitespace-nowrap">
              {monthLabel}
            </h1>
          </div>
        ) : (
          <div className="hidden lg:flex items-center gap-2 pl-gutter-xs">
            <h1 className="font-headline text-headline-lg text-light-on-surface dark:text-dark-on-surface whitespace-nowrap">
              할 일
            </h1>
            <span className="font-mono text-mono-md text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums whitespace-nowrap">
              · {taskCompletedCount} / {taskTotalCount} 완료
            </span>
          </div>
        )}
      </div>

      {/* Right Zone */}
      <div className="flex items-center gap-1.5 md:gap-2 lg:gap-gutter-sm shrink-0">
        {/* Mobile Today button (calendar only) */}
        {activeSection === 'calendar' && (
          <button
            type="button"
            onClick={onToday}
            className="md:hidden inline-flex items-center justify-center px-2.5 min-h-[34px] rounded-full bg-light-surface-container-lowest dark:bg-dark-surface-container-low text-light-on-surface dark:text-dark-on-surface border border-light-outline-variant dark:border-dark-outline-variant font-label text-label-sm hover:bg-light-surface-container-low transition-colors whitespace-nowrap shrink-0"
          >
            오늘
          </button>
        )}

        {/* Weekly Spoon Counter (Interactive Button + Breakdown Popover) */}
        <div ref={spoonMenuRef} className="relative hidden xl:block shrink-0">
          <button
            type="button"
            onClick={() => {
              setViewMenuOpen(false);
              setSpoonMenuOpen((prev) => !prev);
            }}
            aria-haspopup="dialog"
            aria-expanded={spoonMenuOpen}
            aria-label={`주간 에너지 스푼 ${formattedLoad} / ${weeklyCapacity} 스푼, 상세 안내 열기`}
            title={`${weeklyStatusText} · 클릭하여 스푼 가이드 보기`}
            className={`inline-flex items-center gap-1 md:gap-1.5 lg:gap-gutter-xs px-2.5 md:px-3 py-1 rounded-full border transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] active:scale-[0.97] whitespace-nowrap shrink-0 cursor-pointer ${
              spoonMenuOpen
                ? 'bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink border-light-ink dark:border-dark-ink shadow-xs'
                : 'bg-light-surface-container-low dark:bg-dark-surface-container-low text-light-on-surface dark:text-dark-on-surface border-light-outline-variant dark:border-dark-outline-variant hover:bg-light-surface-container dark:hover:bg-dark-surface-container hover:border-light-ink/40 dark:hover:border-dark-ink/40'
            }`}
          >
            <span
              className={`material-symbols-outlined material-symbols-filled text-[14px] md:text-[15px] transition-colors duration-200 ${
                spoonMenuOpen
                  ? 'text-light-on-ink dark:text-dark-on-ink'
                  : 'text-light-tertiary dark:text-dark-tertiary'
              }`}
              aria-hidden="true"
            >
              bolt
            </span>
            <span className="font-mono text-mono-sm tabular-nums">
              <span className="lg:hidden">{formattedLoad}/{weeklyCapacity}</span>
              <span className="hidden lg:inline">{formattedLoad} / {weeklyCapacity} 스푼</span>
            </span>
            <span
              className={`hidden 2xl:inline font-body text-body-sm transition-colors duration-200 ${
                spoonMenuOpen
                  ? 'text-light-on-ink/85 dark:text-dark-on-ink/85'
                  : 'text-light-on-surface-variant dark:text-dark-on-surface-variant'
              }`}
            >
              · {weeklyStatusText}
            </span>
            <span
              className={`material-symbols-outlined text-[14px] opacity-70 transition-transform duration-200 ease-[cubic-bezier(0.2,0,0,1)] ${
                spoonMenuOpen ? 'rotate-180' : 'rotate-0'
              }`}
              aria-hidden="true"
            >
              expand_more
            </span>
          </button>

          <div
            role="dialog"
            aria-label="주간 에너지 스푼 안내 및 목표 가이드"
            aria-hidden={!spoonMenuOpen}
            className={`absolute right-0 mt-2 w-[330px] sm:w-[372px] max-w-[calc(100vw-24px)] rounded-lg bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant shadow-xl p-4 z-50 flex flex-col gap-3.5 text-left origin-top-right transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] ${
              spoonMenuOpen
                ? 'opacity-100 scale-100 translate-y-0 pointer-events-auto'
                : 'opacity-0 scale-95 -translate-y-1.5 pointer-events-none'
            }`}
          >
              {/* Popover Header */}
              <div className="flex items-start justify-between gap-2">
                <div>
                  <p className="font-label text-label-sm tracking-wider text-light-primary dark:text-dark-primary">
                    주간 에너지 스푼 요약
                  </p>
                  <div className="flex items-baseline gap-2 mt-0.5">
                    <span className="font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface tabular-nums">
                      {formattedLoad} / {weeklyCapacity}
                    </span>
                    <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                      ({weeklyPercent}%)
                    </span>
                  </div>
                </div>
                <span className="px-2.5 py-1 rounded-full bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft font-label text-label-sm whitespace-nowrap shrink-0">
                  {weeklyStatusText}
                </span>
              </div>

              {/* Weekly Progress Bar with Ideal 35%~75% Zone Marker */}
              <div className="flex flex-col gap-1.5">
                <div className="relative h-2.5 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high overflow-hidden">
                  {/* Ideal Band (35% - 75%) */}
                  <div
                    title="이상적인 주간 권장 구간 (35% ~ 75%)"
                    className="absolute inset-y-0 left-[35%] w-[40%] bg-light-tertiary/20 dark:bg-dark-tertiary/25 border-x border-light-tertiary/40 dark:border-dark-tertiary/50"
                  />
                  <div
                    className="relative h-full rounded-full bg-gradient-to-r from-[#529E81] via-[#2B5B78] to-[#181A1A] dark:from-[#6DB89C] dark:via-[#8AB8D4] dark:to-[#F2F2F2] transition-all duration-300"
                    style={{ width: `${weeklyPercent}%` }}
                  />
                </div>
                <div className="flex items-center justify-between font-mono text-[10.5px] text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                  <span>0</span>
                  <span className="text-light-tertiary dark:text-dark-tertiary font-medium">
                    권장 구간 {formattedIdealMin}~{formattedIdealMax}
                  </span>
                  <span>{weeklyCapacity}</span>
                </div>
              </div>

              {/* 3-Column Breakdown */}
              <div className="grid grid-cols-3 gap-2">
                <div className="p-2 rounded-md bg-light-surface-container-low dark:bg-dark-surface-container border border-light-outline-variant/60 dark:border-dark-outline-variant/60 flex flex-col gap-0.5">
                  <span className="font-label text-[10.5px] text-light-on-surface-variant dark:text-dark-on-surface-variant">
                    누적 부하 (+)
                  </span>
                  <span className="font-mono text-mono-md text-light-on-surface dark:text-dark-on-surface tabular-nums font-semibold">
                    +{formattedDrain}
                  </span>
                </div>
                <div className="p-2 rounded-md bg-light-surface-container-low dark:bg-dark-surface-container border border-light-outline-variant/60 dark:border-dark-outline-variant/60 flex flex-col gap-0.5">
                  <span className="font-label text-[10.5px] text-light-on-surface-variant dark:text-dark-on-surface-variant">
                    회복 감산 (-)
                  </span>
                  <span className="font-mono text-mono-md text-light-tertiary dark:text-dark-tertiary tabular-nums font-semibold">
                    -{formattedRecovery}
                  </span>
                </div>
                <div className="p-2 rounded-md bg-light-surface-container-low dark:bg-dark-surface-container border border-light-outline-variant/60 dark:border-dark-outline-variant/60 flex flex-col gap-0.5">
                  <span className="font-label text-[10.5px] text-light-on-surface-variant dark:text-dark-on-surface-variant">
                    순 주간 부하
                  </span>
                  <span className="font-mono text-mono-md text-light-on-surface dark:text-dark-on-surface tabular-nums font-semibold">
                    {formattedLoad}
                  </span>
                </div>
              </div>

              {/* Meaning & Ideal Setting Guidance */}
              <div className="p-3 rounded-md bg-light-surface-container-low dark:bg-dark-surface-container border border-light-outline-variant/70 dark:border-dark-outline-variant/70 flex flex-col gap-2">
                <div className="flex flex-col gap-1">
                  <span className="font-title text-label-md text-light-on-surface dark:text-dark-on-surface">
                    수치 의미
                  </span>
                  <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant leading-relaxed">
                    업무·협업으로 쌓이는 스트레스(<strong className="font-mono text-light-on-surface dark:text-dark-on-surface">+</strong>)에서 산책·휴식으로 해소한 수치(<strong className="font-mono text-light-tertiary dark:text-dark-tertiary">-</strong>)를 뺀 일별 순 부하를 합산해, 주간 기준({dailyCapacity} 스푼 × 5일 = {weeklyCapacity})과 비교합니다.
                  </p>
                </div>

                <div className="pt-2 border-t border-light-outline-variant/50 dark:border-dark-outline-variant/50 flex flex-col gap-1">
                  <span className="font-title text-label-md text-light-on-surface dark:text-dark-on-surface">
                    목표 대비 이상적인 범위 ({dailyCapacity} 스푼/일 설정)
                  </span>
                  <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant leading-relaxed">
                    주간 <strong className="font-mono text-light-tertiary dark:text-dark-tertiary">{formattedIdealMin}~{formattedIdealMax} 스푼(35~75%)</strong>을 유지하면 돌발 업무와 충분한 회복 여유를 함께 확보할 수 있습니다. {idealGuidance}
                  </p>
                </div>
              </div>

              {/* Footer Action to Adjust Goal */}
              <div className="flex items-center justify-between gap-2 pt-0.5">
                <span className="font-mono text-[11px] text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                  일일 목표: {dailyCapacity} 스푼 / 일
                </span>
                <button
                  type="button"
                  tabIndex={spoonMenuOpen ? 0 : -1}
                  onClick={() => {
                    setSpoonMenuOpen(false);
                    onOpenProfile();
                  }}
                  className="inline-flex items-center gap-1 px-3 py-1.5 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-sm hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover transition-all duration-200 active:scale-[0.97] whitespace-nowrap shrink-0"
                >
                  <span className="material-symbols-outlined text-[14px]" aria-hidden="true">
                    tune
                  </span>
                  <span>목표 스푼 설정 변경</span>
                </button>
              </div>
            </div>
        </div>

        {/* Shared Member Avatars Stack */}
        {activeSection === 'calendar' && (
          <div className="hidden xl:flex items-center -space-x-1.5 px-1 shrink-0" aria-label="공유 캘린더 멤버">
            {headerHumanMembers.map((member) => {
              const active = activeMembers[member.id];
              return (
                <button
                  key={member.id}
                  type="button"
                  onClick={() => onToggleMember(member.id)}
                  aria-pressed={active}
                  title={`${member.name} 일정 ${active ? '숨기기' : '표시'}`}
                  className={`inline-flex items-center justify-center w-7 h-7 rounded-full ring-2 ring-light-surface dark:ring-dark-surface font-label text-label-sm transition-opacity ${member.badgeClass} ${
                    active ? 'opacity-100' : 'opacity-35'
                  }`}
                >
                  {member.avatarText}
                </button>
              );
            })}
          </div>
        )}

        {/* Day / Week / Month Dropdown Menu (to the left of Calendar/Tasks toggle) */}
        <div ref={viewMenuRef} className="relative shrink-0">
          <button
            type="button"
            onClick={() => {
              setSpoonMenuOpen(false);
              setViewMenuOpen((prev) => !prev);
            }}
            aria-haspopup="menu"
            aria-expanded={viewMenuOpen}
            aria-label="캘린더 보기 방식"
            className={`inline-flex items-center gap-1 px-2.5 md:px-3.5 min-h-[34px] md:min-h-[36px] rounded-full border font-label text-label-sm md:text-label-md transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] active:scale-[0.97] whitespace-nowrap shrink-0 cursor-pointer ${
              activeSection === 'calendar'
                ? 'bg-light-surface-container-lowest dark:bg-dark-surface-container-low text-light-on-surface dark:text-dark-on-surface border-light-outline-variant dark:border-dark-outline-variant hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-high'
                : 'bg-light-surface-container-low/60 dark:bg-dark-surface-container-low/60 text-light-on-surface-variant dark:text-dark-on-surface-variant border-light-outline-variant/60 dark:border-dark-outline-variant/60 hover:text-light-on-surface dark:hover:text-dark-on-surface'
            }`}
          >
            <span>{VIEW_LABELS[viewMode].label}</span>
            <span
              className={`material-symbols-outlined text-[16px] transition-transform duration-200 ease-[cubic-bezier(0.2,0,0,1)] ${
                viewMenuOpen ? 'rotate-180' : 'rotate-0'
              }`}
              aria-hidden="true"
            >
              expand_more
            </span>
          </button>

          <div
            role="menu"
            aria-label="캘린더 보기 선택"
            aria-hidden={!viewMenuOpen}
            className={`absolute right-0 mt-1.5 w-36 rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant shadow-lg py-1 z-50 origin-top-right transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] ${
              viewMenuOpen
                ? 'opacity-100 scale-100 translate-y-0 pointer-events-auto'
                : 'opacity-0 scale-95 -translate-y-1.5 pointer-events-none'
            }`}
          >
            {(['day', 'week', 'month'] as ViewMode[]).map((mode) => {
              const selected = viewMode === mode && activeSection === 'calendar';
              return (
                <button
                  key={mode}
                  type="button"
                  role="menuitemradio"
                  aria-checked={selected}
                  tabIndex={viewMenuOpen ? 0 : -1}
                  onClick={() => {
                    onViewModeChange(mode);
                    onChangeSection('calendar');
                    setViewMenuOpen(false);
                  }}
                  className={`w-full px-3 py-2 text-left flex items-center justify-between font-label text-label-md transition-colors duration-150 ${
                    selected
                      ? 'bg-light-primary-soft dark:bg-dark-primary-soft text-light-on-primary-soft dark:text-dark-on-primary-soft'
                      : 'text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-high'
                  }`}
                >
                  <span className="flex items-center gap-2">
                    <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
                      {selected ? 'check' : mode === 'day' ? 'view_day' : mode === 'week' ? 'calendar_view_week' : 'calendar_view_month'}
                    </span>
                    <span>{VIEW_LABELS[mode].label}</span>
                  </span>
                  <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                    {VIEW_LABELS[mode].shortcut}
                  </span>
                </button>
              );
            })}
          </div>
        </div>

        {/* Calendar / Tasks Toggle with Sliding Pill Indicator */}
        <div
          role="group"
          aria-label="캘린더 및 할 일 전환"
          className="relative grid grid-cols-2 items-center p-0.5 rounded-full bg-light-surface-container dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant shrink-0"
        >
          <span
            aria-hidden="true"
            className={`pointer-events-none absolute top-0.5 bottom-0.5 left-0.5 w-[calc(50%-2px)] rounded-full bg-light-ink dark:bg-dark-ink shadow-xs transition-transform duration-[250ms] ease-[cubic-bezier(0.2,0,0,1)] ${
              activeSection === 'tasks' ? 'translate-x-full' : 'translate-x-0'
            }`}
          />

          <button
            type="button"
            onClick={() => onChangeSection('calendar')}
            aria-pressed={activeSection === 'calendar'}
            aria-label="캘린더"
            title="캘린더"
            className={`relative z-10 inline-flex items-center justify-center gap-1.5 px-2.5 md:px-3 min-h-[30px] md:min-h-[32px] rounded-full font-label text-label-sm md:text-label-md transition-colors duration-200 ease-[cubic-bezier(0.2,0,0,1)] active:scale-[0.97] whitespace-nowrap cursor-pointer ${
              activeSection === 'calendar'
                ? 'text-light-on-ink dark:text-dark-on-ink'
                : 'text-light-on-surface-variant dark:text-dark-on-surface-variant hover:text-light-on-surface dark:hover:text-dark-on-surface'
            }`}
          >
            <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
              calendar_month
            </span>
            <span className="hidden md:inline">캘린더</span>
          </button>

          <button
            type="button"
            onClick={() => onChangeSection('tasks')}
            aria-pressed={activeSection === 'tasks'}
            aria-label="할 일"
            title="할 일"
            className={`relative z-10 inline-flex items-center justify-center gap-1.5 px-2.5 md:px-3 min-h-[30px] md:min-h-[32px] rounded-full font-label text-label-sm md:text-label-md transition-colors duration-200 ease-[cubic-bezier(0.2,0,0,1)] active:scale-[0.97] whitespace-nowrap cursor-pointer ${
              activeSection === 'tasks'
                ? 'text-light-on-ink dark:text-dark-on-ink'
                : 'text-light-on-surface-variant dark:text-dark-on-surface-variant hover:text-light-on-surface dark:hover:text-dark-on-surface'
            }`}
          >
            <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
              task_alt
            </span>
            <span className="hidden md:inline">할 일</span>
          </button>
        </div>

        {/* Tablet/Mobile Day Schedule Drawer Button (hidden on xl where inline right panel exists) */}
        {activeSection === 'calendar' && (
          <button
            type="button"
            onClick={onOpenSchedulePanel}
            aria-label="일정 패널 열기"
            title="오늘 일정"
            className="xl:hidden inline-flex items-center justify-center w-8 h-8 md:w-9 md:h-9 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high hover:text-light-on-surface dark:hover:text-dark-on-surface transition-colors duration-state-change shrink-0"
          >
            <span className="material-symbols-outlined text-[18px] md:text-[20px]" aria-hidden="true">
              view_sidebar
            </span>
          </button>
        )}

        {/* Search Button */}
        <button
          type="button"
          onClick={onOpenSearch}
          aria-label="일정 및 할 일 검색"
          title="검색 (⌘K)"
          className="inline-flex items-center justify-center w-8 h-8 md:w-9 md:h-9 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high hover:text-light-on-surface dark:hover:text-dark-on-surface transition-colors duration-state-change shrink-0"
        >
          <span className="material-symbols-outlined text-[18px] md:text-[20px]" aria-hidden="true">
            search
          </span>
        </button>

        {/* 알림 종 (기존 스마트 플래너 기능) */}
        {notificationSlot && (
          <span className="topbar-bell relative inline-flex shrink-0">{notificationSlot}</span>
        )}

        {/* Theme Toggle */}
        <button
          type="button"
          onClick={onToggleTheme}
          aria-label={isDark ? '라이트 모드로 전환' : '다크 모드로 전환'}
          className="hidden sm:inline-flex items-center justify-center w-8 h-8 md:w-9 md:h-9 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high transition-colors duration-state-change shrink-0"
        >
          <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
            {isDark ? 'light_mode' : 'dark_mode'}
          </span>
        </button>

        {/* Member Profile */}
        <button
          type="button"
          onClick={onOpenProfile}
          aria-label="설정 및 프로필"
          className="w-8 h-8 md:w-9 md:h-9 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high text-light-on-surface dark:text-dark-on-surface border border-light-outline-variant dark:border-dark-outline-variant flex items-center justify-center font-label text-label-sm md:text-label-md hover:bg-light-surface-container-highest dark:hover:bg-dark-surface-container-highest transition-colors duration-state-change shrink-0"
        >
          {profileInitial}
        </button>
      </div>
    </header>
  );
};
