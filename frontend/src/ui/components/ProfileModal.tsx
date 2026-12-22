import React from 'react';
import { ScheduleAccountHelp } from './ScheduleAccountHelp';
import { RoulettePicture } from './RoulettePicture';
import { type CalendarCategoryConfig } from '../types/calendar';
import {
  SETTINGS_GROUP_TITLE,
  SETTINGS_LOGOUT_ROW,
  SETTINGS_ROW,
  SETTINGS_ROW_ICON,
} from '../settingsStyles';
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
  { panel: 'recommend', label: '추천', icon: '', hint: '룰렛으로 메뉴와 할 일 고르기' },
];

const CARD = 'overflow-hidden rounded-lg border border-light-outline-variant bg-light-surface-container-lowest dark:border-dark-outline-variant dark:bg-dark-surface-container-low';
const CARD_TITLE = 'm-0 font-title text-title-md font-bold text-light-on-surface dark:text-dark-on-surface';
const CARD_HINT = 'font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant';
const PREF_ICON = 'grid size-8 shrink-0 place-items-center rounded-full bg-light-surface-container text-light-on-surface-variant dark:bg-dark-surface-container-high dark:text-dark-on-surface-variant';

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
        className="w-full max-w-2xl rounded-lg bg-light-surface dark:bg-dark-surface border border-light-outline-variant dark:border-dark-outline-variant shadow-xl flex flex-col max-h-[90vh] animate-modal-enter"
      >
        <header className="flex items-center gap-3 border-b border-light-outline-variant dark:border-dark-outline-variant px-5 py-4 shrink-0">
          <div className="w-10 h-10 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high text-light-on-surface dark:text-dark-on-surface border border-light-outline-variant dark:border-dark-outline-variant flex items-center justify-center font-label text-label-lg shrink-0">
            {nickname.slice(0, 1)}
          </div>
          <div className="min-w-0 flex-1">
            <h2 className="truncate font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface">
              {nickname}
            </h2>
            <p className="mt-0.5 truncate font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
              {teamName ? tr('{0} 팀', teamName) : tr('혼자 쓰는 달력')}
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label={tr('닫기')}
            className="inline-flex size-8 shrink-0 items-center justify-center rounded-full text-light-on-surface-variant hover:bg-light-surface-container-high dark:text-dark-on-surface-variant dark:hover:bg-dark-surface-container-high"
          >
            <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
              close
            </span>
          </button>
        </header>

        <div className="min-h-0 flex-1 overflow-y-auto p-4 sm:p-5 flex flex-col gap-4">
          {(onOpenSettings || (onLogout && email)) && (
            <section className="flex flex-col gap-2">
              <h3 className={SETTINGS_GROUP_TITLE}>{tr('계정')}</h3>
              {onOpenSettings && (
                <button
                  type="button"
                  onClick={() => {
                    onOpenSettings();
                    onClose();
                  }}
                  className={SETTINGS_ROW}
                >
                  <span className={SETTINGS_ROW_ICON} aria-hidden="true">manage_accounts</span>
                  <span className="flex min-w-0 flex-col">
                    <span className="font-body text-body-md font-medium">{tr('계정 설정')}</span>
                    <small className="mt-0.5 font-body text-body-sm font-normal text-light-on-surface-variant dark:text-dark-on-surface-variant">
                      {tr('닉네임·비밀번호·Google 연결·알림')}
                    </small>
                  </span>
                  <span className={`${SETTINGS_ROW_ICON} ml-auto`} aria-hidden="true">chevron_right</span>
                </button>
              )}
              {onLogout && email && <ScheduleAccountHelp email={email} onLogout={onLogout} variant="row" />}
            </section>
          )}

          <section className="flex flex-col gap-2">
            <h3 className={SETTINGS_GROUP_TITLE}>{tr('화면')}</h3>

            <div className={CARD}>
              <div className="flex items-center gap-3 px-3 py-3 transition-colors hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container sm:px-4">
                <span className={PREF_ICON} aria-hidden="true">
                  <span className="material-symbols-outlined text-[18px]">contrast</span>
                </span>
                <span className="min-w-0 flex-1">
                  <span className="block font-body text-body-md font-medium text-light-on-surface dark:text-dark-on-surface">
                    {tr('화면 테마')}
                  </span>
                  <span className={`mt-0.5 block ${CARD_HINT}`}>
                    {isDark ? tr('다크 모드') : tr('라이트 모드')}
                  </span>
                </span>
                <button
                  type="button"
                  role="switch"
                  aria-checked={isDark}
                  aria-label={tr('화면 테마')}
                  onClick={onToggleTheme}
                  className="inline-flex min-h-11 shrink-0 items-center rounded-full p-0 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-light-primary dark:focus-visible:outline-dark-primary"
                >
                  <span
                    className={`relative inline-flex h-6 w-11 shrink-0 items-center rounded-full p-0.5 transition-colors duration-100 ${
                      isDark
                        ? 'bg-light-primary-container dark:bg-dark-primary-container'
                        : 'border border-light-outline-variant bg-light-surface-container-highest dark:border-dark-outline-variant dark:bg-dark-surface-container-highest'
                    }`}
                  >
                    <span
                      className={`inline-block size-4 rounded-full bg-white shadow-sm transition-transform duration-100 ${
                        isDark ? 'translate-x-5' : 'translate-x-0'
                      }`}
                    />
                  </span>
                </button>
              </div>
            </div>

            <section className={CARD} aria-label={tr('하루 예상 부하 기준')}>
              <header className="px-4 pb-3 pt-4">
                <div className="flex items-start justify-between gap-3">
                  <h4 className={CARD_TITLE}>{tr('하루 예상 부하 기준')}</h4>
                  <span className="whitespace-nowrap font-mono text-mono-md tabular-nums text-light-primary dark:text-dark-primary">
                    {tr('{0} 점 / 일', dailyCapacity)}
                  </span>
                </div>
                <p className={`mt-1 ${CARD_HINT}`}>
                  {tr('예상 부하 기준은 이 브라우저에만 저장되며 새싹에 영향을 주지 않아요.')}
                </p>
              </header>
              <div className="flex flex-col gap-2 border-t border-light-outline-variant/70 px-4 py-4 dark:border-dark-outline-variant/70">
                <input
                  type="range"
                  min={6}
                  max={16}
                  step={1}
                  value={dailyCapacity}
                  aria-label={tr('하루 예상 부하 기준')}
                  onChange={(e) => onChangeDailyCapacity(Number(e.target.value))}
                  className="w-full accent-light-primary dark:accent-dark-primary"
                />
                <div className="flex justify-between font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                  <span>{tr('6 (여유)')}</span>
                  <span>{tr('10 (기본)')}</span>
                  <span>{tr('16 (넉넉)')}</span>
                </div>
              </div>
            </section>
          </section>

          {categories.length > 0 && (
            <section className="flex flex-col gap-2">
              <h3 className={SETTINGS_GROUP_TITLE}>{tr('내 라벨')}</h3>
              <div className={`${CARD} px-3 py-3 sm:px-4`}>
                <div className="grid grid-cols-2 gap-1.5 sm:grid-cols-3">
                  {categories.map((category) => (
                    <div
                      key={category.id}
                      className="flex min-w-0 items-center gap-2 rounded-md border border-light-outline-variant/70 bg-light-surface-container-low px-2.5 py-2 dark:border-dark-outline-variant/70 dark:bg-dark-surface-container"
                    >
                      <span
                        className={`size-2.5 shrink-0 rounded-full ring-1 ring-inset ring-black/5 dark:ring-white/10 ${category.swatchClass}`}
                        aria-hidden="true"
                      />
                      <span className="truncate font-body text-body-sm font-medium text-light-on-surface dark:text-dark-on-surface">
                        {category.label}
                      </span>
                    </div>
                  ))}
                </div>
              </div>
            </section>
          )}

          {onOpenPanel && (
            <section className="flex flex-col gap-2">
              <h3 className={SETTINGS_GROUP_TITLE}>{tr('더 보기')}</h3>
              <nav className="flex flex-col gap-2" aria-label={tr('더 보기')}>
                {PANEL_LABELS.map((item) => (
                  <button
                    key={item.panel}
                    type="button"
                    onClick={() => {
                      onOpenPanel(item.panel);
                      onClose();
                    }}
                    className={SETTINGS_ROW}
                  >
                    {item.panel === 'recommend'
                      ? <RoulettePicture className="size-5 shrink-0" />
                      : <span className={SETTINGS_ROW_ICON} aria-hidden="true">{item.icon}</span>}
                    <span className="flex min-w-0 flex-col">
                      <span className="font-body text-body-md font-medium">{tr(item.label)}</span>
                      <small className="mt-0.5 font-body text-body-sm font-normal text-light-on-surface-variant dark:text-dark-on-surface-variant">
                        {tr(item.hint)}
                      </small>
                    </span>
                    <span className={`${SETTINGS_ROW_ICON} ml-auto`} aria-hidden="true">chevron_right</span>
                  </button>
                ))}
              </nav>
            </section>
          )}

          {onLogout && (
            <button
              type="button"
              onClick={onLogout}
              className={SETTINGS_LOGOUT_ROW}
            >
              <span className="material-symbols-outlined shrink-0 text-[20px]" aria-hidden="true">logout</span>
              <span className="min-w-0 font-body text-body-md font-medium">{tr('로그아웃')}</span>
            </button>
          )}
        </div>
      </div>
    </div>
  );
};
