// 이 파일 한눈에 보기: TopBar.tsx
// 화면 위쪽의 'Today', 앞뒤 화살표, 보기 방식, 검색, 알림, 프로필 등을 모아 놓은 곳이에요.
// 예를 들어 월간 달력에서 오른쪽 화살표를 누르면 이 파일의 onNext를 거쳐 PlannerApp.tsx의 handleNext가 실행돼요.
// 부모가 선택일을 한 달 옮기면 바뀐 selectedDate가 다시 이곳에 전달되고 위에 표시할 연월도 바뀌어요.
// 화살표는 같은 자리라도 일간·주간에서는 이동하는 날짜 수가 달라져요.
//
// [먼저 구별할 것]
// activeSection은 달력과 할 일 중 어디인지, viewMode는 달력 안의 일간·주간·월간·목록 중 무엇인지 나타내요.
// 부모가 이 값들을 기억해요. 보기 메뉴와 에너지 설명이 펼쳐져 있는지는 여기서 따로 기억해요.
// 함수 안 return 아래에서 보고 싶은 버튼 글자를 찾은 뒤 가까운 onClick을 따라가면 좋아요.

import React, { useEffect, useRef, useState } from 'react';
import { MEMBER_CONFIGS } from '../data/seedEvents';
import { type AppSection, type MemberConfig, type MemberId, type ViewMode } from '../types/calendar';
import { formatSpoonCount } from '../utils/calendarUtils';
import { DateJump } from './DateJump';
import { PentaskHomeButton } from './PentaskLogo';
import { tr, trRich } from '../../i18n';

// 부모와 주고받는 항목의 모양이에요. on...은 동작을 맡길 함수예요. () => void는 값을 넘기지 않고 호출해요.
// (section: AppSection) => void에는 달력 또는 할 일 중 고른 값을 함께 넘겨야 해요.
interface TopBarProps {
  activeSection: AppSection;
  onChangeSection: (section: AppSection) => void;
  onHome: () => void;
  selectedDate: string;
  viewMode: ViewMode;
  onViewModeChange: (mode: ViewMode) => void;
  mobileDrawerOpen: boolean;
  featurePanelOpen?: boolean;
  // 위쪽 왼쪽의 세 줄 메뉴 버튼이에요. 넓은 화면에서는 왼쪽 메뉴를 접고 펼치며,
  // 좁은 화면에서는 달력을 덮는 메뉴를 엽니다. 두 경우 모두 같은 버튼을 써요.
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
  // 이름이 weekly로 시작하는 숫자는 한 주에 대한 값이에요. ../utils/calendarUtils.ts의 calculateWeekSpoons에서
  // 계산한 결과를 부모가 전달해요. 여기서는 받아 둔 수치를 글자와 막대로 바꿔요.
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
  // 팀원 번호로 표시 상태를 찾는 표와 프로필 한 글자, App.tsx가 준비한 알림 종 등을 받아요.
  // ReactNode는 글자나 다른 컴포넌트처럼 화면 안에 넣을 수 있는 값이에요.
  activeMembers: Record<MemberId, boolean>;
  onToggleMember: (memberId: MemberId) => void;
  members?: MemberConfig[];
  profileInitial?: string;
  notificationSlot?: React.ReactNode;
}

// Record는 '찾을 이름 → 꺼낼 내용'의 표예요. 예를 들어 VIEW_LABELS.week.label은 '주간'이에요.
// shortcut의 D·W·M·A는 여기서 메뉴에 붙이는 글자예요. 아래의 키 감시 함수는 Escape만 처리해요.
const VIEW_LABELS: Record<ViewMode, { label: string; shortcut: string; icon: string }> = {
  day: { label: '일간', shortcut: 'D', icon: 'view_day' },
  week: { label: '주간', shortcut: 'W', icon: 'calendar_view_week' },
  month: { label: '월간', shortcut: 'M', icon: 'calendar_view_month' },
  agenda: { label: '목록', shortcut: 'A', icon: 'format_list_bulleted' },
};

// 상단 한 줄을 그리는 함수예요. {} 안에서 필요한 값들을 이름별로 꺼내고, 생략할 수 있는 값에는 기본값도 둬요.
export const TopBar: React.FC<TopBarProps> = ({
  activeSection,
  onChangeSection,
  onHome,
  selectedDate,
  viewMode,
  onViewModeChange,
  mobileDrawerOpen,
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
  notificationSlot,
}) => {
  // useState가 돌려준 첫 번째 값은 현재 열림 상태, 두 번째는 그 상태를 바꿔 다음 화면을 그리게 할 함수예요.
  const [viewMenuOpen, setViewMenuOpen] = useState(false);
  const [spoonMenuOpen, setSpoonMenuOpen] = useState(false);
  // useRef로 두 메뉴의 실제 화면 요소를 가리켜요. 나중에 클릭한 곳이 메뉴 내부인지 판단하는 기준이에요.
  const viewMenuRef = useRef<HTMLDivElement | null>(null);
  const spoonMenuRef = useRef<HTMLDivElement | null>(null);

  // useEffect는 화면이 바뀐 뒤에 할 일을 등록해요. 둘 다 닫혀 있으면 마우스나 키보드를 감시할 필요가 없어요.
  useEffect(() => {
    if (!viewMenuOpen && !spoonMenuOpen) return;
    // contains는 클릭한 곳(e.target)이 메뉴 안인지 확인해요. 앞의 !는 결과를 뒤집으므로 바깥을 누를 때 닫아요.
    const handleClickOutside = (e: MouseEvent) => {
      if (viewMenuOpen && viewMenuRef.current && !viewMenuRef.current.contains(e.target as Node)) {
        setViewMenuOpen(false);
      }
      if (spoonMenuOpen && spoonMenuRef.current && !spoonMenuRef.current.contains(e.target as Node)) {
        setSpoonMenuOpen(false);
      }
    };
    // Escape를 누르면 두 열림 상태를 모두 false로 돌려요.
    const handleEscape = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setViewMenuOpen(false);
        setSpoonMenuOpen(false);
      }
    };
    // 열릴 때 감시를 붙여요. 아래 정리 함수가 상태가 바뀌거나 화면이 없어질 때 전에 붙인 감시를 떼어 중복 실행을 막아요.
    document.addEventListener('mousedown', handleClickOutside);
    window.addEventListener('keydown', handleEscape);
    return () => {
      document.removeEventListener('mousedown', handleClickOutside);
      window.removeEventListener('keydown', handleEscape);
    };
  }, [viewMenuOpen, spoonMenuOpen]);

  // 스푼 숫자는 소수 첫째 자리까지 표현해요. 이름 그림은 가상 항목을 뺀 사람만 나열해요.
  const formattedLoad = formatSpoonCount(weeklyTotalLoad);
  const formattedDrain = formatSpoonCount(weeklyTotalDrain);
  const formattedRecovery = formatSpoonCount(weeklyTotalRecovery);
  const formattedIdealMin = formatSpoonCount(weeklyIdealMin);
  const formattedIdealMax = formatSpoonCount(weeklyIdealMax);
  const headerHumanMembers = members.filter((m) => !m.isVirtual);

  // 긴 도움말은 주간 백분율을 보고 골라요. 예를 들어 80이면 90 초과는 거짓, 75 초과는 참이라 두 번째 안내가 나와요.
  // 짧은 weeklyStatusText는 부모가 넘긴 별도 문구라 경계 수치가 조금 달라요.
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

  // 월간과 목록은 한 달씩 이동해요.
  const period = viewMode === 'day' ? tr('날') : viewMode === 'week' ? tr('주') : tr('달');
  const prevLabel = tr('이전 {0}', period);
  const nextLabel = tr('다음 {0}', period);

  return (
    // 좁은 화면은 날짜와 로고 아래에 조작 버튼을 두어 마크를 가리지 않게 해요.
    <header inert={mobileDrawerOpen || featurePanelOpen} className="max-[568px]:flex-col max-[568px]:h-auto max-[568px]:items-stretch max-[568px]:gap-1 max-[568px]:px-2 max-[568px]:py-1.5 h-14 md:h-16 px-3 md:px-gutter-md border-b border-light-outline-variant/50 md:border-light-outline-variant dark:border-dark-outline-variant bg-light-surface dark:bg-dark-surface flex items-center justify-between gap-2 md:gap-gutter-md sticky top-0 z-30 shrink-0">
      {/* 왼쪽 영역은 어떤 탭인지에 따라 이동 버튼과 제목을 바꿔요. */}
      <div className="flex items-center gap-2 lg:gap-gutter-md min-w-0">
        {/* 왼쪽 메뉴를 여닫는 세 줄 버튼이에요. 로고 왼쪽에서 넓은 화면은 레일을 접고,
            좁은 화면은 덮어 여는 메뉴를 엽니다. 실제 내용은 SidebarContent.tsx에 있어요. */}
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
          <span className="material-symbols-outlined text-[20px]" aria-hidden="true">
            menu
          </span>
        </button>

        {/* 같은 로고를 두 곳에서 쓰도록 PentaskLogo.tsx에 따로 그려 두었어요. */}
        <div className="flex items-center gap-1.5 md:gap-gutter-sm lg:pr-gutter-sm shrink-0">
          <PentaskHomeButton activeSection={activeSection} onClick={onHome} />
          {activeSection === 'tasks' && <h1 className="lg:hidden font-headline text-title-md md:text-headline-md text-light-on-surface dark:text-dark-on-surface whitespace-nowrap">{tr('할 일')}</h1>}
        </div>

        {/* 달력에서는 오늘·이전·다음을, 할 일에서는 전체 중 완료 개수를 보여 줘요. 이동 요청은 위에서 받은 함수에 맡겨요. */}
        {activeSection === 'calendar' ? (
          <div className="flex items-center gap-1 lg:gap-gutter-sm shrink-0">
            <button
              type="button"
              onClick={onToday}
              className="hidden md:inline-flex items-center justify-center px-3 lg:px-gutter-md py-gutter-xs min-h-[36px] rounded-full bg-light-surface-container-lowest dark:bg-dark-surface-container-low text-light-on-surface dark:text-dark-on-surface border border-light-outline-variant dark:border-dark-outline-variant font-label text-label-md hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container-high transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] active:scale-[0.97] whitespace-nowrap shrink-0"
            >
              {tr('Today')}
            </button>

            <div className="hidden md:flex items-center gap-0.5 lg:gap-gutter-xs">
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

            <DateJump selectedDate={selectedDate} onJumpDate={onJumpDate} onOpen={() => {
              setViewMenuOpen(false);
              setSpoonMenuOpen(false);
            }} />
          </div>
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

      {/* 오른쪽에는 여러 화면에서 공통으로 쓸 버튼과 설명 창을 놓아요. */}
      <div className="flex items-center gap-1 lg:gap-gutter-sm shrink-0 max-[568px]:justify-between max-[568px]:gap-0.5">
        {/* 좁은 화면일 때 따로 배치한 오늘 버튼도 같은 onToday를 사용해요. */}
        {activeSection === 'calendar' && (
          <button
            type="button"
            onClick={onToday}
            className="md:hidden inline-flex items-center justify-center px-2.5 max-[360px]:px-1.5 min-h-[34px] rounded-full bg-light-surface-container-lowest dark:bg-dark-surface-container-low text-light-on-surface dark:text-dark-on-surface border border-light-outline-variant dark:border-dark-outline-variant font-label text-label-sm hover:bg-light-surface-container-low transition-colors whitespace-nowrap shrink-0"
          >
            {tr('Today')}
          </button>
        )}

        {/* 주간 숫자를 누르면 보기 선택 메뉴는 닫고 에너지 설명의 열림 상태를 뒤집어요. ref는 바깥 클릭을 구별할 기준이에요. */}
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
              {/* 주간 총량·기준량과 백분율을 보여 줘요. 예를 들어 50 중 20이면 40%예요. */}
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

              {/* 안쪽 막대의 너비를 weeklyPercent에 맞춰요. 예를 들어 40이면 width에 '40%'를 써요. */}
              <div className="flex flex-col gap-1.5">
                <div className="relative h-2.5 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high overflow-hidden">
                  {/* 왼쪽에서 35% 떨어진 지점부터 너비 40%를 칠해 35~75% 범위를 표시해요. */}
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

              {/* 소모와 회복의 주간 합계, 날마다 계산한 부담의 합을 나란히 놓아요.
                  하루 부담은 최소 0이므로 월요일의 초과 회복으로 화요일의 부담을 줄이지 않아요. */}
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

              {/* 앱이 정한 하루 기준과 주간 표시 방식을 설명해요. 하루 기준이 10이면 이 화면에서 주간 기준은 50이에요. */}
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

              {/* 설명 창을 닫고 목표를 바꿀 수 있는 ProfileModal을 열어 달라고 요청해요. */}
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

        {/* 달력에서 팀원 이름 그림을 누르면 그 사람의 일정 표시 필터가 켜지거나 꺼져요. 팀에서 빠지는 기능은 아니에요. */}
        {activeSection === 'calendar' && (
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

        {/* 보기 방식을 고르는 메뉴예요. 이 메뉴를 열 때는 에너지 설명을 닫아 두 창이 겹치지 않게 해요. */}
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
            aria-label={tr('캘린더 보기 선택')}
            aria-hidden={!viewMenuOpen}
            className={`absolute right-0 max-[568px]:right-auto max-[568px]:left-0 mt-1.5 w-36 rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant shadow-lg py-1 z-50 origin-top-right transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] ${
              viewMenuOpen
                ? 'opacity-100 scale-100 translate-y-0 pointer-events-auto'
                : 'opacity-0 scale-95 -translate-y-1.5 pointer-events-none'
            }`}
          >
            {/* 보기 이름을 map으로 돌며 버튼을 만들어요. '주간'을 누르면 보기 방식을 week로 바꾸고 달력 탭으로 이동한 뒤 메뉴를 닫아요. */}
            {(Object.keys(VIEW_LABELS) as ViewMode[]).map((mode) => {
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

        {/* 두 버튼 아래에 둔 배경을 선택한 탭 쪽으로 움직여요. 실제 전환은 onChangeSection이 부모에게 요청해요. */}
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
            <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
              calendar_month
            </span>
            <span className="hidden md:inline">{tr('캘린더')}</span>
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
            <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
              task_alt
            </span>
            <span className="hidden md:inline">{tr('할 일')}</span>
          </button>
        </div>

        {/* 돋보기에서 부모에게 SearchModal을 열어 달라고 해요. Ctrl+K도 부모에서 같은 창을 열어요. */}
        <button
          type="button"
          onClick={onOpenSearch}
          aria-label={tr('일정 및 할 일 검색')}
          title={tr('검색 (⌘K)')}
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

        {/* 밝은 화면과 어두운 화면을 바꿔요. aria-label은 버튼을 누른 뒤 전환할 쪽을 읽어 줘요. */}
        <button
          type="button"
          onClick={onToggleTheme}
          aria-label={isDark ? tr('라이트 모드로 전환') : tr('다크 모드로 전환')}
          className="hidden sm:inline-flex items-center justify-center w-8 h-8 md:w-9 md:h-9 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high transition-colors duration-state-change shrink-0"
        >
          <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
            {isDark ? 'light_mode' : 'dark_mode'}
          </span>
        </button>

        {/* 프로필 한 글자를 누르면 하루 목표와 계정 설정 등을 볼 수 있는 창이 열려요. */}
        <button
          type="button"
          onClick={onOpenProfile}
          aria-label={tr('설정 및 프로필')}
          className="w-8 h-8 md:w-9 md:h-9 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high text-light-on-surface dark:text-dark-on-surface border border-light-outline-variant dark:border-dark-outline-variant flex items-center justify-center font-label text-label-sm md:text-label-md hover:bg-light-surface-container-highest dark:hover:bg-dark-surface-container-highest transition-colors duration-state-change shrink-0"
        >
          {profileInitial}
        </button>
      </div>
    </header>
  );
};
