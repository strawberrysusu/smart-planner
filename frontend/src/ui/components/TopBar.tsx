import React, { useEffect, useRef, useState } from 'react';
import { VIEW_LABELS } from '../data/calendarViews';
import { MEMBER_CONFIGS } from '../data/seedEvents';
import { type AppSection, type MemberConfig, type MemberId, type ViewMode } from '../types/calendar';
import { formatSpoonCount } from '../utils/calendarUtils';
import { MobileMonthPicker } from './MobileMonthPicker';
import { MonthNavigation } from './MonthNavigation';
import { PentaskHomeButton } from './PentaskLogo';
import { tr, trRich } from '../../i18n';

interface TopBarProps {
  activeSection: AppSection;
  onChangeSection: (section: AppSection) => void;
  onHome: () => void;
  selectedDate: string;
  viewMode: ViewMode;
  onViewModeChange: (mode: ViewMode) => void;
  mobileDrawerOpen: boolean;
  mobileCalendar?: { showHolidays: boolean; dateMenu?: React.ReactNode };
  featurePanelOpen?: boolean;
  menuButton: React.Ref<HTMLButtonElement>;
  onToggleMenu: () => void;
  menuLabel: string;
  menuExpanded: boolean;
  menuControls: string;
  onOpenSearch: () => void;
  onToday: () => void;
  onJumpDate: (iso: string) => void;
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
  members?: MemberConfig[];
  profileInitial?: string;
  calendarScope?: 'personal' | 'team';
  kokedamaSlot?: React.ReactNode;
  notificationSlot?: React.ReactNode;
  // 스푼 팝업 안에 넣는 내 이끼풀과 이끼풀·상점 버튼. close로 팝업을 닫아요
  spoonPopupSlot?: (close: () => void) => React.ReactNode;
}

export const TopBar: React.FC<TopBarProps> = ({
  activeSection,
  onChangeSection,
  onHome,
  selectedDate,
  viewMode,
  onViewModeChange,
  mobileDrawerOpen,
  mobileCalendar,
  featurePanelOpen = false,
  menuButton,
  onToggleMenu,
  menuLabel,
  menuExpanded,
  menuControls,
  onOpenSearch,
  onToday,
  onJumpDate,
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
  members = MEMBER_CONFIGS,
  profileInitial = tr('나'),
  calendarScope = 'personal',
  kokedamaSlot,
  notificationSlot,
  spoonPopupSlot,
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

  const formattedLoad = formatSpoonCount(weeklyTotalLoad);
  const formattedDrain = formatSpoonCount(weeklyTotalDrain);
  const formattedRecovery = formatSpoonCount(weeklyTotalRecovery);
  const formattedIdealMin = formatSpoonCount(weeklyIdealMin);
  const formattedIdealMax = formatSpoonCount(weeklyIdealMax);
  const headerHumanMembers = members.filter((m) => !m.isVirtual);

  let idealGuidance =
    tr('현재 권장 구간 안에 있어 집중 업무와 회복의 균형이 안정적으로 유지되고 있습니다.');
  if (weeklyPercent > 90) {
    idealGuidance =
      tr('주간 한도에 근접했습니다. 산책이나 휴식 버퍼(-)를 배치해 과부하를 낮추는 것을 권장합니다.');
  } else if (weeklyPercent > 75) {
    idealGuidance =
      tr('권장 상한(75%)을 넘었습니다. 추가 업무 배치보다 짧은 회복 블록을 끼워 넣는 편이 좋습니다.');
  } else if (weeklyPercent < 35) {
    idealGuidance =
      tr('여유로운 페이스입니다. 중요 업무를 더 배정하거나 현재처럼 회복 중심으로 보낼 수 있습니다.');
  }

  const period = viewMode === 'day' ? tr('날') : viewMode === 'week' ? tr('주') : viewMode === '2day' || viewMode === '3day' ? tr(VIEW_LABELS[viewMode].label) : tr('달');
  const prevLabel = tr('이전 {0}', period);
  const nextLabel = tr('다음 {0}', period);

  function renderLoadAndMembers() {
    return (
      <div className="hidden md:contents">
        <div ref={spoonMenuRef} className="relative hidden xl:block shrink-0">
          <button
            type="button"
            onClick={() => {
              setViewMenuOpen(false);
              setSpoonMenuOpen((prev) => !prev);
            }}
            aria-haspopup="dialog"
            aria-expanded={spoonMenuOpen}
            aria-label={tr('주간 에너지 스푼 {0} / {1} 스푼, 상세 안내 열기', formattedLoad, weeklyCapacity)}
            title={tr('{0} · 클릭하여 스푼 가이드 보기', weeklyStatusText)}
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
              <span className="hidden lg:inline">{tr('{0} / {1} 스푼', formattedLoad, weeklyCapacity)}</span>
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
            aria-label={tr('주간 에너지 스푼 안내 및 목표 가이드')}
            aria-hidden={!spoonMenuOpen}
            className={`absolute right-0 mt-2 w-[330px] sm:w-[372px] max-w-[calc(100vw-24px)] rounded-lg bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant shadow-xl p-4 z-50 flex flex-col gap-3.5 text-left origin-top-right transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] ${
              spoonMenuOpen
                ? 'opacity-100 scale-100 translate-y-0 pointer-events-auto'
                : 'opacity-0 scale-95 -translate-y-1.5 pointer-events-none'
            }`}
          >
              <div className="flex items-start justify-between gap-2">
                <div>
                  <p className="font-label text-label-sm tracking-wider text-light-primary dark:text-dark-primary">
                    {tr('주간 에너지 스푼 요약')}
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

              <div className="flex flex-col gap-1.5">
                <div className="relative h-2.5 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high overflow-hidden">
                  <div
                    title={tr('이상적인 주간 권장 구간 (35% ~ 75%)')}
                    className="absolute inset-y-0 left-[35%] w-[40%] bg-light-tertiary/20 dark:bg-dark-tertiary/25 border-x border-light-tertiary/40 dark:border-dark-tertiary/50"
                  />
                  <div
                    className="relative h-full rounded-full bg-gradient-to-r from-[#529E81] via-[#2B5B78] to-[#181A1A] dark:from-[#6DB89C] dark:via-[#8AB8D4] dark:to-[#F2F2F2] transition-all duration-300"
                    style={{ width: `${weeklyPercent}%` }}
                  />
                </div>
                <div className="flex items-center justify-between font-mono text-[0.6563rem] text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                  <span>0</span>
                  <span className="text-light-tertiary dark:text-dark-tertiary font-medium">
                    {tr('권장 구간 {0}~{1}', formattedIdealMin, formattedIdealMax)}
                  </span>
                  <span>{weeklyCapacity}</span>
                </div>
              </div>

              <div className="grid grid-cols-3 gap-2">
                <div className="p-2 rounded-md bg-light-surface-container-low dark:bg-dark-surface-container border border-light-outline-variant/60 dark:border-dark-outline-variant/60 flex flex-col gap-0.5">
                  <span className="font-label text-[10.5px] text-light-on-surface-variant dark:text-dark-on-surface-variant">
                    {tr('누적 부하 (+)')}
                  </span>
                  <span className="font-mono text-mono-md text-light-on-surface dark:text-dark-on-surface tabular-nums font-semibold">
                    +{formattedDrain}
                  </span>
                </div>
                <div className="p-2 rounded-md bg-light-surface-container-low dark:bg-dark-surface-container border border-light-outline-variant/60 dark:border-dark-outline-variant/60 flex flex-col gap-0.5">
                  <span className="font-label text-[10.5px] text-light-on-surface-variant dark:text-dark-on-surface-variant">
                    {tr('회복 감산 (-)')}
                  </span>
                  <span className="font-mono text-mono-md text-light-tertiary dark:text-dark-tertiary tabular-nums font-semibold">
                    -{formattedRecovery}
                  </span>
                </div>
                <div className="p-2 rounded-md bg-light-surface-container-low dark:bg-dark-surface-container border border-light-outline-variant/60 dark:border-dark-outline-variant/60 flex flex-col gap-0.5">
                  <span className="font-label text-[10.5px] text-light-on-surface-variant dark:text-dark-on-surface-variant">
                    {tr('순 주간 부하')}
                  </span>
                  <span className="font-mono text-mono-md text-light-on-surface dark:text-dark-on-surface tabular-nums font-semibold">
                    {formattedLoad}
                  </span>
                </div>
              </div>

              {spoonMenuOpen && spoonPopupSlot?.(() => setSpoonMenuOpen(false))}

              <div className="p-3 rounded-md bg-light-surface-container-low dark:bg-dark-surface-container border border-light-outline-variant/70 dark:border-dark-outline-variant/70 flex flex-col gap-2">
                <div className="flex flex-col gap-1">
                  <span className="font-title text-label-md text-light-on-surface dark:text-dark-on-surface">
                    {tr('수치 의미')}
                  </span>
                  <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant leading-relaxed">
                    {trRich('일정과 할 일로 쌓이는 스트레스({0})에서 산책·휴식으로 해소한 수치({1})를 뺀 일별 순 부하를 합산해, 주간 기준({2} 스푼 × 5일 = {3})과 비교합니다.',
                      <strong className="font-mono text-light-on-surface dark:text-dark-on-surface">+</strong>,
                      <strong className="font-mono text-light-tertiary dark:text-dark-tertiary">-</strong>,
                      dailyCapacity, weeklyCapacity)}
                  </p>
                </div>

                <div className="pt-2 border-t border-light-outline-variant/50 dark:border-dark-outline-variant/50 flex flex-col gap-1">
                  <span className="font-title text-label-md text-light-on-surface dark:text-dark-on-surface">
                    {tr('목표 대비 이상적인 범위 ({0} 스푼/일 설정)', dailyCapacity)}
                  </span>
                  <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant leading-relaxed">
                    {trRich('주간 {0} 스푼(35~75%)을 유지하면 돌발 업무와 충분한 회복 여유를 함께 확보할 수 있습니다. {1}',
                      <strong className="font-mono text-light-tertiary dark:text-dark-tertiary">{formattedIdealMin}~{formattedIdealMax}</strong>,
                      idealGuidance)}
                  </p>
                </div>
              </div>

              <div className="flex items-center justify-between gap-2 pt-0.5">
                <span className="font-mono text-[11px] text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                  {tr('일일 목표: {0} 스푼 / 일', dailyCapacity)}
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
                  <span>{tr('목표 스푼 설정 변경')}</span>
                </button>
              </div>
            </div>
        </div>

        {activeSection === 'calendar' && calendarScope === 'team' && (
          <div className="hidden xl:flex items-center -space-x-1.5 px-1 shrink-0" aria-label={tr('공유 캘린더 멤버')}>
            {headerHumanMembers.map((member) => {
              const active = activeMembers[member.id];
              return (
                <button
                  key={member.id}
                  type="button"
                  onClick={() => onToggleMember(member.id)}
                  aria-pressed={active}
                  title={tr('{0} 일정 {1}', member.name, active ? tr('숨기기') : tr('표시'))}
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
      </div>
    );
  }

  function renderViewControls() {
    return (
      <div className="hidden md:contents">
        <div ref={viewMenuRef} className="relative shrink-0">
          <button
            type="button"
            onClick={() => {
              setSpoonMenuOpen(false);
              setViewMenuOpen((prev) => !prev);
            }}
            aria-haspopup="menu"
            aria-expanded={viewMenuOpen}
            aria-label={tr('캘린더 보기 방식')}
            className={`inline-flex items-center gap-1 px-2.5 max-[360px]:px-1.5 lg:px-3.5 min-h-[34px] md:min-h-[36px] rounded-full border font-label text-label-sm md:text-label-md transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] active:scale-[0.97] whitespace-nowrap shrink-0 cursor-pointer ${
              activeSection === 'calendar'
                ? 'bg-light-surface-container-lowest dark:bg-dark-surface-container-low text-light-on-surface dark:text-dark-on-surface border-light-outline-variant dark:border-dark-outline-variant hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-high'
                : 'bg-light-surface-container-low/60 dark:bg-dark-surface-container-low/60 text-light-on-surface-variant dark:text-dark-on-surface-variant border-light-outline-variant/60 dark:border-dark-outline-variant/60 hover:text-light-on-surface dark:hover:text-dark-on-surface'
            }`}
          >
            <span>{tr(VIEW_LABELS[viewMode].label)}</span>
            <span
              className={`material-symbols-outlined text-[22px] transition-transform duration-200 ease-[cubic-bezier(0.2,0,0,1)] ${
                viewMenuOpen ? 'rotate-180' : 'rotate-0'
              }`}
              aria-hidden="true"
            >
              expand_more
            </span>
          </button>

          <div
            role="menu"
            aria-label={tr('캘린더 보기 선택')}
            aria-hidden={!viewMenuOpen}
            className={`absolute right-0 max-md:right-auto max-md:left-0 mt-1.5 w-36 rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant shadow-lg py-1 z-50 origin-top-right transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] ${
              viewMenuOpen
                ? 'opacity-100 scale-100 translate-y-0 pointer-events-auto'
                : 'opacity-0 scale-95 -translate-y-1.5 pointer-events-none'
            }`}
          >
            {(['day', 'week', 'month', 'schedule'] as const).map((mode) => {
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
                    <span className="material-symbols-outlined text-[22px]" aria-hidden="true">
                      {selected ? 'check' : VIEW_LABELS[mode].icon}
                    </span>
                    <span>{tr(VIEW_LABELS[mode].label)}</span>
                  </span>
                  <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                    {VIEW_LABELS[mode].shortcut}
                  </span>
                </button>
              );
            })}
          </div>
        </div>

        <div
          role="group"
          aria-label={tr('캘린더 및 할 일 전환')}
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
            aria-label={tr('캘린더')}
            title={tr('캘린더')}
            className={`relative z-10 inline-flex items-center justify-center gap-1.5 px-2.5 md:max-lg:px-2 lg:px-3 min-h-[30px] md:min-h-[32px] rounded-full font-label text-label-sm md:text-label-md transition-colors duration-200 ease-[cubic-bezier(0.2,0,0,1)] active:scale-[0.97] whitespace-nowrap cursor-pointer ${
              activeSection === 'calendar'
                ? 'text-light-on-ink dark:text-dark-on-ink'
                : 'text-light-on-surface-variant dark:text-dark-on-surface-variant hover:text-light-on-surface dark:hover:text-dark-on-surface'
            }`}
          >
            <span className="material-symbols-outlined text-[22px]" aria-hidden="true">
              calendar_month
            </span>
            <span className="hidden min-[56rem]:inline">{tr('캘린더')}</span>
          </button>

          <button
            type="button"
            onClick={() => onChangeSection('tasks')}
            aria-pressed={activeSection === 'tasks'}
            aria-label={tr('할 일')}
            title={tr('할 일')}
            className={`relative z-10 inline-flex items-center justify-center gap-1.5 px-2.5 md:max-lg:px-2 lg:px-3 min-h-[30px] md:min-h-[32px] rounded-full font-label text-label-sm md:text-label-md transition-colors duration-200 ease-[cubic-bezier(0.2,0,0,1)] active:scale-[0.97] whitespace-nowrap cursor-pointer ${
              activeSection === 'tasks'
                ? 'text-light-on-ink dark:text-dark-on-ink'
                : 'text-light-on-surface-variant dark:text-dark-on-surface-variant hover:text-light-on-surface dark:hover:text-dark-on-surface'
            }`}
          >
            <span className="material-symbols-outlined text-[22px]" aria-hidden="true">
              task_alt
            </span>
            <span className="hidden min-[56rem]:inline">{tr('할 일')}</span>
          </button>
        </div>
      </div>
    );
  }

  return (
    <header inert={mobileDrawerOpen || featurePanelOpen} className="max-md:grid max-md:grid-cols-[minmax(0,1fr)_auto_auto] max-md:px-2 max-md:gap-1 h-14 md:h-16 px-3 md:px-gutter-md border-b border-light-outline-variant/50 md:border-light-outline-variant dark:border-dark-outline-variant bg-light-surface dark:bg-dark-surface flex items-center justify-between gap-2 md:gap-gutter-md md:max-[56rem]:gap-1 md:max-[56rem]:px-2 sticky top-0 z-30 shrink-0">
      <div className="flex items-center gap-2 max-[56rem]:gap-0 lg:gap-gutter-md shrink-0">
        <button
          type="button"
          ref={menuButton}
          onClick={onToggleMenu}
          aria-label={menuLabel}
          title={menuLabel}
          aria-expanded={menuExpanded}
          aria-controls={menuControls}
          className="inline-flex items-center justify-center w-9 h-9 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high hover:text-light-on-surface dark:hover:text-dark-on-surface transition-colors duration-state-change shrink-0"
        >
          <span className="material-symbols-outlined text-[22px]" aria-hidden="true">
            menu
          </span>
        </button>

        <div className="flex items-center gap-1.5 md:gap-gutter-sm lg:pr-gutter-sm min-w-0 md:shrink-0">
          <div className="hidden md:contents"><PentaskHomeButton activeSection={activeSection} onClick={onHome} /></div>
          {activeSection === 'tasks' && <h1 className="lg:hidden font-headline text-title-md md:text-headline-md text-light-on-surface dark:text-dark-on-surface whitespace-nowrap">{tr('할 일')}</h1>}
        </div>

        {activeSection === 'calendar' && mobileCalendar ? (
          <MobileMonthPicker selectedDate={selectedDate} showHolidays={mobileCalendar.showHolidays}
            viewMode={viewMode} onJumpDate={onJumpDate} onToday={onToday} />
        ) : activeSection === 'calendar' ? (
          <MonthNavigation
            selectedDate={selectedDate}
            onToday={onToday}
            onPrev={onPrev}
            onNext={onNext}
            onJumpDate={onJumpDate}
            prevLabel={prevLabel}
            nextLabel={nextLabel}
            onOpen={() => {
              setViewMenuOpen(false);
              setSpoonMenuOpen(false);
            }}
          />
        ) : (
          <div className="hidden lg:flex items-center gap-2 pl-gutter-xs">
            <h1 className="font-headline text-headline-lg text-light-on-surface dark:text-dark-on-surface whitespace-nowrap">
              {tr('할 일')}
            </h1>
            <span className="font-mono text-mono-md text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums whitespace-nowrap">
              {tr('· {0} / {1} 완료', taskCompletedCount, taskTotalCount)}
            </span>
          </div>
        )}
      </div>

      <span
        role="img"
        aria-label={tr('{0} / {1} 스푼', formattedLoad, weeklyCapacity)}
        className="md:hidden inline-flex items-center gap-0.5 rounded-full border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-low dark:bg-dark-surface-container-low text-light-on-surface dark:text-dark-on-surface px-2 max-[360px]:px-1 py-1 font-mono text-xs tabular-nums whitespace-nowrap"
      >
        <span aria-hidden="true" className="max-[360px]:hidden material-symbols-outlined material-symbols-filled text-[14px] text-light-tertiary dark:text-dark-tertiary">bolt</span>
        {formattedLoad} / {weeklyCapacity}
      </span>

      <div className="flex items-center gap-2 md:gap-1 lg:gap-gutter-sm max-[56rem]:gap-0 max-md:justify-self-end md:min-w-0">
        {renderLoadAndMembers()}
        {mobileCalendar && activeSection === 'calendar' && (
          <button type="button" onClick={onToday} aria-label={tr('오늘')} title={tr('오늘')}
            className="md:hidden inline-flex items-center justify-center size-11 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant active:scale-95">
            <span aria-hidden="true" className="material-symbols-outlined text-[22px]">today</span>
          </button>
        )}

        {activeSection === 'calendar' && mobileCalendar?.dateMenu}
        <button
          type="button"
          onClick={onOpenSearch}
          aria-label={tr('일정 및 할 일 검색')}
          title={tr('검색 (⌘K)')}
          className="inline-flex items-center justify-center size-11 md:size-9 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high hover:text-light-on-surface dark:hover:text-dark-on-surface transition-colors duration-state-change shrink-0"
        >
          <span className="material-symbols-outlined text-[22px]" aria-hidden="true">
            search
          </span>
        </button>

        {kokedamaSlot}
        {notificationSlot && (
          <div className="hidden md:contents">
            <span className="topbar-bell relative inline-flex shrink-0">{notificationSlot}</span>
          </div>
        )}

        <button
          type="button"
          onClick={onToggleTheme}
          aria-label={isDark ? tr('라이트 모드로 전환') : tr('다크 모드로 전환')}
          className="hidden md:inline-flex items-center justify-center w-8 h-8 md:w-9 md:h-9 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high transition-colors duration-state-change shrink-0"
        >
          <span className="material-symbols-outlined text-[22px]" aria-hidden="true">
            {isDark ? 'light_mode' : 'dark_mode'}
          </span>
        </button>

        {renderViewControls()}

        <button
          type="button"
          onClick={onOpenProfile}
          aria-label={tr('설정 및 프로필')}
          className="size-9 shrink-0 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high text-light-on-surface dark:text-dark-on-surface border border-light-outline-variant dark:border-dark-outline-variant flex items-center justify-center font-label text-label-sm md:text-label-md hover:bg-light-surface-container-highest dark:hover:bg-dark-surface-container-highest transition-colors duration-state-change shrink-0"
        >
          {profileInitial}
        </button>
      </div>
    </header>
  );
};
