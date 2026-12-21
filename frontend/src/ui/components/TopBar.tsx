import { DropPicture } from './DropPicture';
import React, { useEffect, useRef, useState } from 'react';
import { VIEW_LABELS } from '../data/calendarViews';
import { MEMBER_CONFIGS } from '../data/seedEvents';
import { type AppSection, type MemberConfig, type MemberId, type ViewMode } from '../types/calendar';
import { formatSpoonCount } from '../utils/calendarUtils';
import { MobileMonthPicker } from './MobileMonthPicker';
import { MonthNavigation } from './MonthNavigation';
import { PentaskHomeButton } from './PentaskLogo';
import { tr } from '../../i18n';

interface TopBarProps {
  activeSection: AppSection;
  onChangeSection: (section: AppSection) => void;
  onHome: () => void;
  selectedDate: string;
  viewMode: ViewMode;
  dayCount?: number;
  onViewModeChange: (mode: ViewMode) => void;
  onDayCountChange?: (count: number) => void;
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
  notificationSlot?: React.ReactNode;
  // 스푼 팝업 안에 넣는 내 이끼풀과 이끼풀·상점·진열장 버튼. close로 팝업을 닫아요
  spoonPopupSlot?: (close: () => void) => React.ReactNode;
}

export const TopBar: React.FC<TopBarProps> = ({
  activeSection,
  onChangeSection,
  onHome,
  selectedDate,
  viewMode,
  dayCount,
  onViewModeChange,
  onDayCountChange,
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
  weeklyCapacity,
  weeklyStatusText,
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
  notificationSlot,
  spoonPopupSlot,
}) => {
  const [viewMenuOpen, setViewMenuOpen] = useState(false);
  const [dayMenuOpen, setDayMenuOpen] = useState(false);
  const [customDaysOpen, setCustomDaysOpen] = useState(false);
  const [customDaysValue, setCustomDaysValue] = useState('');
  const [customDaysError, setCustomDaysError] = useState('');
  const [spoonMenuOpen, setSpoonMenuOpen] = useState(false);
  const viewMenuRef = useRef<HTMLDivElement | null>(null);
  const spoonMenuRef = useRef<HTMLDivElement | null>(null);
  const mobileSpoonMenuRef = useRef<HTMLDivElement | null>(null);

  const closeViewMenu = () => {
    setViewMenuOpen(false);
    setDayMenuOpen(false);
    setCustomDaysOpen(false);
    setCustomDaysError('');
  };

  useEffect(() => {
    if (!viewMenuOpen && !spoonMenuOpen) return;
    const handleClickOutside = (e: MouseEvent) => {
      if (viewMenuOpen && viewMenuRef.current && !viewMenuRef.current.contains(e.target as Node)) {
        closeViewMenu();
      }
      const target = e.target as Node;
      if (spoonMenuOpen && !spoonMenuRef.current?.contains(target) && !mobileSpoonMenuRef.current?.contains(target)) {
        setSpoonMenuOpen(false);
      }
    };
    const handleEscape = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        closeViewMenu();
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
  const headerHumanMembers = members.filter((m) => !m.isVirtual);

  const currentDayCount =
    viewMode === 'day' ? 1
      : viewMode === '2day' ? 2
      : viewMode === '3day' ? 3
      : viewMode === 'days' ? (dayCount ?? 7)
      : null;
  const viewLabel = viewMode === 'days'
    ? tr(VIEW_LABELS.days.label, dayCount ?? 7)
    : tr(VIEW_LABELS[viewMode].label);
  const period = viewMode === 'day' ? tr('날') : viewMode === 'week' ? tr('주') : viewMode === '2day' || viewMode === '3day' ? tr(VIEW_LABELS[viewMode].label) : viewMode === 'days' ? viewLabel : tr('달');
  const prevLabel = tr('이전 {0}', period);
  const nextLabel = tr('다음 {0}', period);

  const selectDayCount = (count: number) => {
    onDayCountChange?.(count);
    closeViewMenu();
  };
  const submitCustomDays = (e: React.FormEvent) => {
    e.preventDefault();
    const value = Number(customDaysValue);
    if (!/^\d{1,2}$/.test(customDaysValue.trim()) || !Number.isInteger(value) || value < 10 || value > 31) {
      setCustomDaysError(tr('10~31 사이의 날짜 수를 입력해 주세요.'));
      return;
    }
    selectDayCount(value);
  };

  // 이슬 버튼을 누르면 나오는 팝업. 내 이끼풀과 이끼풀·상점 버튼만 있어요
  function renderSpoonPopup() {
    return (
          <div
            role="dialog"
            aria-label={tr('주간 에너지 이슬 안내 및 목표 가이드')}
            aria-hidden={!spoonMenuOpen}
            className={`absolute right-0 mt-2 w-[330px] sm:w-[372px] max-md:fixed max-md:inset-x-3 max-md:top-16 max-md:w-auto max-w-[calc(100vw-24px)] rounded-lg bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant shadow-xl p-4 z-50 flex flex-col gap-3.5 text-left origin-top-right transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] ${
              spoonMenuOpen
                ? 'opacity-100 scale-100 translate-y-0 pointer-events-auto'
                : 'opacity-0 scale-95 -translate-y-1.5 pointer-events-none'
            }`}
          >
              {spoonMenuOpen && spoonPopupSlot?.(() => setSpoonMenuOpen(false))}
            </div>
    );
  }

  function renderLoadAndMembers() {
    return (
      <div className="hidden md:contents">
        <div ref={spoonMenuRef} className="relative shrink-0">
          <button
            type="button"
            onClick={() => {
              setViewMenuOpen(false);
              setSpoonMenuOpen((prev) => !prev);
            }}
            aria-haspopup="dialog"
            aria-expanded={spoonMenuOpen}
            aria-label={tr('주간 에너지 이슬 {0} / {1} 이슬, 상세 안내 열기', formattedLoad, weeklyCapacity)}
            title={tr('{0} · 클릭하여 이슬 가이드 보기', weeklyStatusText)}
            className={`inline-flex items-center gap-1 xl:gap-gutter-xs px-2 xl:px-3 py-1 rounded-full border transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] active:scale-[0.97] whitespace-nowrap shrink-0 cursor-pointer ${
              spoonMenuOpen
                ? 'bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink border-light-ink dark:border-dark-ink shadow-xs'
                : 'bg-light-surface-container-low dark:bg-dark-surface-container-low text-light-on-surface dark:text-dark-on-surface border-light-outline-variant dark:border-dark-outline-variant hover:bg-light-surface-container dark:hover:bg-dark-surface-container hover:border-light-ink/40 dark:hover:border-dark-ink/40'
            }`}
          >
            <DropPicture className="size-[18px] shrink-0" />
            <span className="font-mono text-mono-sm tabular-nums">
              <span className="xl:hidden">{formattedLoad}/{weeklyCapacity}</span>
              <span className="hidden xl:inline">{tr('{0} / {1} 이슬', formattedLoad, weeklyCapacity)}</span>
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
              className={`max-xl:hidden! material-symbols-outlined text-[14px] opacity-70 transition-transform duration-200 ease-[cubic-bezier(0.2,0,0,1)] ${
                spoonMenuOpen ? 'rotate-180' : 'rotate-0'
              }`}
              aria-hidden="true"
            >
              expand_more
            </span>
          </button>

          {renderSpoonPopup()}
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
              if (viewMenuOpen) closeViewMenu();
              else {
                setViewMenuOpen(true);
                setDayMenuOpen(false);
                setCustomDaysOpen(false);
                setCustomDaysError('');
              }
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
            <span>{viewLabel}</span>
            <span
              className={`max-lg:hidden! material-symbols-outlined text-[22px] transition-transform duration-200 ease-[cubic-bezier(0.2,0,0,1)] ${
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
            className={`absolute right-0 max-md:right-auto max-md:left-0 mt-1.5 w-48 rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant shadow-lg py-1 z-50 origin-top-right transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] ${
              viewMenuOpen
                ? 'opacity-100 scale-100 translate-y-0 pointer-events-auto'
                : 'opacity-0 scale-95 -translate-y-1.5 pointer-events-none'
            }`}
          >
            {viewMenuOpen && (<>
            {(['day', 'week', 'month'] as const).map((mode) => {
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
                    closeViewMenu();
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

            <div className="relative">
              <button
                type="button"
                role="menuitem"
                aria-haspopup="menu"
                aria-expanded={dayMenuOpen}
                tabIndex={viewMenuOpen ? 0 : -1}
                onClick={() => {
                  setDayMenuOpen((prev) => !prev);
                  setCustomDaysOpen(false);
                  setCustomDaysError('');
                }}
                className={`w-full px-3 py-2 text-left flex items-center justify-between font-label text-label-md transition-colors duration-150 ${
                  dayMenuOpen
                    ? 'bg-light-surface-container-low dark:bg-dark-surface-container-high text-light-on-surface dark:text-dark-on-surface'
                    : 'text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-high'
                }`}
              >
                <span className="flex items-center gap-2">
                  <span className="material-symbols-outlined text-[22px]" aria-hidden="true">
                    {viewMode === 'days' ? 'check' : VIEW_LABELS.days.icon}
                  </span>
                  <span>{tr('일수')}</span>
                </span>
                <span className="material-symbols-outlined text-[20px] text-light-on-surface-variant dark:text-dark-on-surface-variant" aria-hidden="true">
                  chevron_right
                </span>
              </button>

              {viewMenuOpen && dayMenuOpen && (
                <div
                  role="menu"
                  aria-label={tr('일수 선택')}
                  className="absolute right-full top-0 mr-1 w-44 rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant shadow-lg py-1 z-50"
                >
                  {Array.from({ length: 9 }, (_, index) => index + 1).map((count) => {
                    const selected = activeSection === 'calendar' && currentDayCount === count;
                    return (
                      <button
                        key={count}
                        type="button"
                        role="menuitemradio"
                        aria-checked={selected}
                        onClick={() => selectDayCount(count)}
                        className={`w-full px-3 py-1.5 text-left flex items-center justify-between gap-2 font-label text-label-md transition-colors duration-150 ${
                          selected
                            ? 'bg-light-primary-soft dark:bg-dark-primary-soft text-light-on-primary-soft dark:text-dark-on-primary-soft'
                            : 'text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-high'
                        }`}
                      >
                        <span>{tr(VIEW_LABELS.days.label, count)}</span>
                        {selected && <span className="material-symbols-outlined text-[18px]" aria-hidden="true">check</span>}
                      </button>
                    );
                  })}

                  <div role="separator" className="my-1 h-px bg-light-outline-variant dark:bg-dark-outline-variant" />

                  {customDaysOpen ? (
                    <form onSubmit={submitCustomDays} noValidate className="px-2 pb-2 pt-1 flex flex-col gap-1.5">
                      <label className="flex flex-col gap-1 font-label text-label-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                        {tr('일수 입력')}
                        <input
                          autoFocus
                          type="number"
                          min={10}
                          max={31}
                          step={1}
                          inputMode="numeric"
                          value={customDaysValue}
                          placeholder="10–31"
                          aria-label={tr('일수 입력')}
                          aria-invalid={customDaysError ? true : undefined}
                          onChange={(e) => {
                            setCustomDaysValue(e.target.value);
                            setCustomDaysError('');
                          }}
                          className="w-full min-h-8 rounded-md border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container-low px-2 py-1 font-mono text-mono-md text-light-on-surface dark:text-dark-on-surface"
                        />
                      </label>
                      {customDaysError && (
                        <p role="alert" className="text-[11px] leading-tight text-light-error dark:text-dark-error">
                          {customDaysError}
                        </p>
                      )}
                      <button
                        type="submit"
                        className="w-full min-h-8 rounded-md bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-sm hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover transition-colors"
                      >
                        {tr('적용')}
                      </button>
                    </form>
                  ) : (
                    <button
                      type="button"
                      role="menuitem"
                      onClick={() => {
                        setCustomDaysOpen(true);
                        setCustomDaysValue(currentDayCount !== null && currentDayCount > 9 ? String(currentDayCount) : '');
                        setCustomDaysError('');
                      }}
                      className="w-full px-3 py-1.5 text-left font-label text-label-md text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-high transition-colors duration-150"
                    >
                      {tr('직접 입력 (10~31일)')}
                    </button>
                  )}
                </div>
              )}
            </div>

            <div role="separator" className="my-1 h-px bg-light-outline-variant dark:bg-dark-outline-variant" />

            {(['schedule'] as const).map((mode) => {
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
                    closeViewMenu();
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
            </>)}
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
            <span className="hidden xl:inline">{tr('캘린더')}</span>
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
            <span className="hidden xl:inline">{tr('할 일')}</span>
          </button>
        </div>
      </div>
    );
  }

  return (
    <header inert={mobileDrawerOpen || featurePanelOpen} className="max-md:flex-wrap max-md:justify-end max-md:px-2 max-md:gap-1 max-md:min-h-14 max-[26rem]:px-1 max-[26rem]:gap-0 md:h-16 px-3 md:px-gutter-md border-b border-light-outline-variant/50 md:border-light-outline-variant dark:border-dark-outline-variant bg-light-surface dark:bg-dark-surface flex items-center justify-between gap-2 md:gap-gutter-md md:max-[56rem]:gap-1 md:max-[56rem]:px-2 sticky top-0 z-30 shrink-0">
      <div className="flex items-center gap-2 max-[56rem]:gap-0 lg:gap-gutter-md shrink-0 max-md:mr-auto">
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

      <div ref={mobileSpoonMenuRef} className="md:hidden relative">
        <button
          type="button"
          onClick={() => {
            setViewMenuOpen(false);
            setSpoonMenuOpen((prev) => !prev);
          }}
          aria-haspopup="dialog"
          aria-expanded={spoonMenuOpen}
          aria-label={tr('{0} / {1} 이슬', formattedLoad, weeklyCapacity)}
          className="inline-flex items-center gap-0.5 rounded-full border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-low dark:bg-dark-surface-container-low text-light-on-surface dark:text-dark-on-surface px-2 max-[26rem]:px-1 py-1 font-mono text-xs tabular-nums whitespace-nowrap"
        >
          <DropPicture className="size-4 shrink-0" />
          {formattedLoad} / {weeklyCapacity}
        </button>
        {renderSpoonPopup()}
      </div>

      <div className="flex items-center gap-2 md:gap-1 lg:gap-gutter-sm max-[56rem]:gap-0 max-md:flex-wrap max-md:justify-end max-[26rem]:[&>button]:w-9 md:min-w-0">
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
