import React from 'react';
import { ScheduleAccountHelp } from './ScheduleAccountHelp';
import { type CalendarCategoryConfig } from '../types/calendar';
import { tr } from '../../i18n';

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

const PANEL_LABELS: { panel: 'team' | 'goals' | 'interview' | 'recommend'; label: string; icon: string; hint: string }[] = [
  { panel: 'team', label: '팀', icon: 'groups', hint: '팀 만들기·초대 코드·팀원 보기' },
  { panel: 'goals', label: '목표', icon: 'flag', hint: 'D-day 목표와 달성 체크' },
  { panel: 'interview', label: '면접 연습', icon: 'record_voice_over', hint: '질문에 답하고 시간 재기' },
  { panel: 'recommend', label: '추천', icon: 'casino', hint: '룰렛으로 메뉴와 할 일 고르기' },
];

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

        <div className="p-gutter-md rounded-md bg-light-surface-container-low dark:bg-dark-surface-container-low border border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-2">
          <div className="flex items-center justify-between">
            <span className="font-title text-title-sm text-light-on-surface dark:text-dark-on-surface">
              {tr('하루 스푼 목표')}
            </span>
            <span className="font-mono text-mono-md text-light-primary dark:text-dark-primary tabular-nums">
              {tr('{0} 스푼 / 일', dailyCapacity)}
            </span>
          </div>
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

        {onOpenPanel && (
          <div className="flex flex-col gap-1">
            <span className="font-label text-label-sm tracking-wider text-light-on-surface-variant dark:text-dark-on-surface-variant px-1">
              {tr('더 보기')}
            </span>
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

        <div className="flex items-center justify-between py-1">
          <span className="font-body text-body-md text-light-on-surface dark:text-dark-on-surface">
            {tr('화면 테마')}
          </span>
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
