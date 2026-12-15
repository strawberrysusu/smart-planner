// 이 파일 한눈에 보기: ProfileModal.tsx
// 윗줄의 프로필 버튼을 눌렀을 때 열리는 창이에요. 이름과 라벨을 보고 화면 설정을 바꿀 수 있어요.
// 예를 들어 하루 기준량 조절 막대를 10에서 12로 옮기면 onChangeDailyCapacity가 12를 부모에게 전달해요.
// PlannerApp.tsx는 같은 일정을 새 기준량으로 다시 계산하고 설정을 이 브라우저에 보관해요.
// 계정 정보나 실제 라벨을 고치려면 아래의 '계정 설정'을 눌러 SettingsPage.tsx의 설정 창을 열어요.

import React from 'react';
import { ScheduleAccountHelp } from './ScheduleAccountHelp';
import { type CalendarCategoryConfig } from '../types/calendar';
import { tr } from '../../i18n';

// Props에 부모로부터 받을 재료를 적어요. boolean은 켜짐/꺼짐 두 값, ?는 그 항목을 생략해도 된다는 뜻이에요.
// on으로 시작하는 이름에는 버튼을 눌렀을 때 실행할 함수가 들어 있어요.
interface ProfileModalProps {
  isOpen: boolean;
  onClose: () => void;
  dailyCapacity: number;
  onChangeDailyCapacity: (val: number) => void;
  isDark: boolean;
  onToggleTheme: () => void;
  nickname?: string;
  email?: string;
  teamName?: string | null;
  categories?: CalendarCategoryConfig[];
  onOpenPanel?: (panel: 'team' | 'goals' | 'interview' | 'recommend') => void;
  onOpenSettings?: () => void;
  onLogout?: () => void;
}

// 버튼마다 달라지는 정보만 배열에 모았어요. panel은 프로그램에서 구별하는 글자, label은 화면에 표시할 글자예요.
// 아래의 map에서 이 목록으로 팀·목표·면접·추천 네 버튼을 한꺼번에 만들어요.
// 계정 설정은 이 목록 위에 따로 두어 사용자 아이콘에서 가장 먼저 찾기 쉽게 해요.
const PANEL_LABELS: { panel: 'team' | 'goals' | 'interview' | 'recommend'; label: string; icon: string; hint: string }[] = [
  { panel: 'team', label: '팀', icon: 'groups', hint: '팀 만들기·초대 코드·팀원 보기' },
  { panel: 'goals', label: '목표', icon: 'flag', hint: 'D-day 목표와 달성 체크' },
  { panel: 'interview', label: '면접 연습', icon: 'record_voice_over', hint: '질문에 답하고 시간 재기' },
  { panel: 'recommend', label: '추천', icon: 'casino', hint: '룰렛으로 메뉴와 할 일 고르기' },
];

// 중괄호로 받은 값들을 꺼내고 필요하면 기본값을 써요. 예를 들어 categories를 생략하면 빈 배열 []이 돼요.
export const ProfileModal: React.FC<ProfileModalProps> = ({
  isOpen,
  onClose,
  dailyCapacity,
  onChangeDailyCapacity,
  isDark,
  onToggleTheme,
  nickname = tr('나'),
  email = '',
  teamName = null,
  categories = [],
  onOpenPanel,
  onOpenSettings,
  onLogout,
}) => {
  // 닫혀 있을 때는 null을 반환해 아무것도 그리지 않아요. 창 안쪽은 클릭이 배경까지 전달되지 않게 막아요.
  if (!isOpen) return null;

  return (
    <div
      onClick={onClose}
      className="fixed inset-0 z-50 bg-light-on-surface/40 dark:bg-black/60 flex items-center justify-center p-4 animate-backdrop-enter"
    >
      <div
        onClick={(e) => e.stopPropagation()}
        role="dialog"
        aria-modal="true"
        aria-label={tr('프로필과 설정')}
        className="w-full max-w-md rounded-lg bg-light-surface dark:bg-dark-surface border border-light-outline-variant dark:border-dark-outline-variant shadow-xl p-gutter-lg flex flex-col gap-gutter-md max-h-[90vh] overflow-y-auto animate-modal-enter"
      >
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-3 min-w-0">
            <div className="w-10 h-10 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high text-light-on-surface dark:text-dark-on-surface border border-light-outline-variant dark:border-dark-outline-variant flex items-center justify-center font-label text-label-lg shrink-0">
              {nickname.slice(0, 1)}
            </div>
            <div className="min-w-0">
              <h2 className="font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface truncate">
                {nickname}
              </h2>
              <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant truncate">
                {teamName ? tr('{0} 팀', teamName) : tr('혼자 쓰는 달력')}
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label={tr('닫기')}
            className="w-8 h-8 rounded-full flex items-center justify-center text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high shrink-0"
          >
            <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
              close
            </span>
          </button>
        </div>

        {onLogout && email && <ScheduleAccountHelp email={email} onLogout={onLogout} />}

        {/* 상단의 사용자 아이콘을 누르면 이 창이 먼저 열리고, 여기서 계정 설정 창으로 이어져요. */}
        {onOpenSettings && (
          <button
            type="button"
            onClick={() => {
              onOpenSettings();
              onClose();
            }}
            className="w-full rounded-md border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-low dark:bg-dark-surface-container-low px-3 py-2.5 flex items-center gap-3 text-left hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high transition-colors"
          >
            <span className="grid size-8 shrink-0 place-items-center rounded-full bg-light-surface-container dark:bg-dark-surface-container-high text-light-on-surface-variant dark:text-dark-on-surface-variant" aria-hidden="true">
              <span className="material-symbols-outlined text-[18px]">manage_accounts</span>
            </span>
            <span className="flex min-w-0 flex-1 flex-col">
              <span className="font-body text-body-md text-light-on-surface dark:text-dark-on-surface">계정 설정</span>
              <span className="truncate font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                닉네임·비밀번호·달력·알림·라벨
              </span>
            </span>
            <span className="material-symbols-outlined shrink-0 text-[18px] text-light-on-surface-variant dark:text-dark-on-surface-variant" aria-hidden="true">
              chevron_right
            </span>
          </button>
        )}

        {/* 하루 스푼 목표는 계획한 부담을 비교하는 기준이에요. 현재 입력 범위는 6부터 16까지 한 칸씩이에요. */}
        {/* 하루 스푼 목표 */}
        <div className="p-gutter-md rounded-md bg-light-surface-container-low dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-2">
          <div className="flex items-center justify-between">
            <span className="font-title text-title-sm text-light-on-surface dark:text-dark-on-surface">
              {tr('하루 스푼 목표')}
            </span>
            <span className="font-mono text-mono-md text-light-primary dark:text-dark-primary tabular-nums">
              {tr('{0} 스푼 / 일', dailyCapacity)}
            </span>
          </div>
          {/* 입력 칸의 e.target.value는 글자예요. Number로 '12'를 12로 바꾼 뒤 부모 함수로 전달해요. */}
          <input
            type="range"
            min={6}
            max={16}
            step={1}
            value={dailyCapacity}
            onChange={(e) => onChangeDailyCapacity(Number(e.target.value))}
            className="w-full accent-light-primary dark:accent-dark-primary"
          />
          <div className="flex justify-between font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
            <span>{tr('6 (여유)')}</span>
            <span>{tr('10 (기본)')}</span>
            <span>{tr('16 (넉넉)')}</span>
          </div>
          <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
            {tr('스푼은 이 브라우저에만 저장되는 화면 설정이에요. 일정은 서버에 저장됩니다.')}
          </p>
        </div>

        {/* 기능 바로가기 */}
        {onOpenPanel && (
          <div className="flex flex-col gap-1">
            <span className="font-label text-label-sm tracking-wider text-light-on-surface-variant dark:text-dark-on-surface-variant px-1">
              {tr('더 보기')}
            </span>
            {/* 예를 들어 목표 버튼을 누르면 onOpenPanel('goals')로 목표 화면을 열고 onClose로 이 프로필 창을 닫아요. */}
            {PANEL_LABELS.map((item) => (
              <button
                key={item.panel}
                type="button"
                onClick={() => {
                  onOpenPanel(item.panel);
                  onClose();
                }}
                className="w-full px-2.5 py-2 rounded-md flex items-center gap-3 text-left hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high transition-colors"
              >
                <span className="material-symbols-outlined text-[19px] text-light-on-surface-variant dark:text-dark-on-surface-variant" aria-hidden="true">
                  {item.icon}
                </span>
                <span className="flex flex-col min-w-0">
                  <span className="font-body text-body-md text-light-on-surface dark:text-dark-on-surface">
                    {tr(item.label)}
                  </span>
                  <span className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant truncate">
                    {tr(item.hint)}
                  </span>
                </span>
              </button>
            ))}
          </div>
        )}

        {/* 라벨 팔레트 */}
        {/* 받은 라벨이 하나라도 있으면 색과 이름을 보여 줘요. category.id로 같은 이름도 구별할 수 있어요. */}
        {categories.length > 0 && (
          <div className="p-gutter-md rounded-md bg-light-surface-container-low dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-2">
            <span className="font-title text-title-sm text-light-on-surface dark:text-dark-on-surface">
              {tr('내 라벨')}
            </span>
            <div className="grid grid-cols-3 gap-1.5">
              {categories.map((category) => (
                <div key={category.id} className={`px-2 py-1.5 rounded-sm ${category.swatchClass}`}>
                  <p className="font-label text-label-sm truncate text-light-on-surface dark:text-dark-on-surface">
                    {category.label}
                  </p>
                </div>
              ))}
            </div>
          </div>
        )}

        {/* 테마 */}
        <div className="flex items-center justify-between py-1">
          <span className="font-body text-body-md text-light-on-surface dark:text-dark-on-surface">
            {tr('화면 테마')}
          </span>
          {/* 버튼 글자는 현재 테마예요. 누르면 부모가 반대 테마로 바꾸고 새 값이 isDark로 다시 넘어와요. */}
          <button
            type="button"
            onClick={onToggleTheme}
            className="inline-flex items-center gap-2 px-3 py-1.5 rounded-full border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container-low text-light-on-surface dark:text-dark-on-surface font-label text-label-md hover:bg-light-surface-container-low transition-colors whitespace-nowrap shrink-0"
          >
            <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
              {isDark ? 'light_mode' : 'dark_mode'}
            </span>
            <span>{isDark ? tr('다크 모드') : tr('라이트 모드')}</span>
          </button>
        </div>

        <div className="flex items-center justify-between pt-2 border-t border-light-outline-variant/50 dark:border-dark-outline-variant/50">
          {/* 로그아웃 함수를 넘겨받은 경우에만 버튼을 만들어요. 완료 버튼은 이 창만 닫아요. */}
          {onLogout ? (
            <button
              type="button"
              onClick={() => {
                onLogout();
                onClose();
              }}
              className="font-label text-label-md text-light-error dark:text-dark-error hover:underline whitespace-nowrap shrink-0"
            >
              {tr('로그아웃')}
            </button>
          ) : (
            <span />
          )}
          <button
            type="button"
            onClick={onClose}
            className="px-4 py-1.5 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-md hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover transition-all duration-200 active:scale-[0.97] whitespace-nowrap shrink-0"
          >
            {tr('완료')}
          </button>
        </div>
      </div>
    </div>
  );
};
