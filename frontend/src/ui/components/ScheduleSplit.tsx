import type { useTeamMemo } from '../../useTeamMemo';
import { useId, useState, type ReactNode } from 'react';
import { tr } from '../../i18n';

const splitKey = 'smart-planner:inspector-split:v1';
const foldKey = 'smart-planner:mobile-memo-folded:v1';
const min = 30, max = 70;

function initialRatio() {
  try {
    const value = Number(localStorage.getItem(splitKey));
    if (value >= min && value <= max) return value;
  } catch { /* Device preferences are optional. */ }
  return 60;
}

export interface PinnedMemoProps {
  teamMemo?: ReturnType<typeof useTeamMemo>;
  pinnedMemo: string;
  onSavePinnedMemo: (memo: string) => void;
  memoStatus?: 'saving' | 'saved' | 'failed';
  onRetryMemo?: () => void;
}

export function ScheduleSplit({ desktop, children, teamMemo, pinnedMemo, onSavePinnedMemo, memoStatus, onRetryMemo }:
  PinnedMemoProps & { desktop: boolean; children: ReactNode }) {
  const [ratio, setRatio] = useState(initialRatio);
  const [mobileFolded, setMobileFolded] = useState(() => {
    try { return localStorage.getItem(foldKey) === 'true'; } catch { return false; }
  });
  const folded = !desktop && mobileFolded;
  const toggleFold = () => {
    setMobileFolded(!folded);
    try { localStorage.setItem(foldKey, String(!folded)); } catch { /* Keep the in-memory state. */ }
  };
  const id = useId();
  const phase = teamMemo?.phase;
  const reload = phase === 'denied' || phase === 'left' || phase === 'conflict' || (phase === 'failed' && !teamMemo?.dirty);
  const status = phase === 'loading' ? tr('불러오는 중…') : phase === 'saving' ? tr('저장 중…')
    : phase === 'saved' ? tr('저장됨') : phase === 'failed' ? (teamMemo?.dirty ? tr('저장 실패') : tr('불러오기 실패'))
    : phase === 'denied' || phase === 'left' ? tr('접근 불가') : phase === 'conflict' ? tr('수정 충돌')
    : teamMemo?.dirty ? tr('저장 전') : memoStatus === 'failed' ? tr('저장 실패') : memoStatus === 'saving' ? tr('저장 중…') : memoStatus === 'saved' ? tr('저장됨') : '';
  const title = <><span className="material-symbols-outlined text-[18px] text-light-primary dark:text-dark-primary" aria-hidden="true">description</span>{teamMemo ? tr('팀 고정 메모') : tr('고정 메모')}</>;
  const resize = (value: number, persist: boolean) => {
    const next = Math.max(min, Math.min(max, Math.round(value)));
    setRatio(next);
    if (persist) {
      try { localStorage.setItem(splitKey, String(next)); } catch { /* Keep the in-memory ratio. */ }
    }
  };
  return (
    <div className="grid flex-1 min-h-[20rem]" style={{ gridTemplateRows: desktop
      ? `minmax(0, ${ratio}fr) 24px minmax(7.5rem, ${100 - ratio}fr)`
      : folded ? 'minmax(0, 1fr) auto' : 'minmax(0, 3fr) minmax(9rem, 2fr)' }}>
      <div id={id} className="min-h-0 overflow-y-auto overscroll-contain flex flex-col gap-2 pr-0.5">
        {children}
      </div>
      {desktop && <div role="separator" tabIndex={0} aria-orientation="horizontal" aria-controls={id}
        aria-label={tr('일정과 메모 높이 조절')} aria-valuemin={min} aria-valuemax={max} aria-valuenow={ratio}
        aria-valuetext={tr('일정 {0}%, 메모 {1}%', ratio, 100 - ratio)}
        title={tr('드래그하거나 위아래 화살표로 조절')}
        className="group flex items-center justify-center cursor-row-resize touch-none select-none rounded focus-visible:ring-2 focus-visible:ring-light-primary dark:focus-visible:ring-dark-primary"
        onPointerDown={e => {
          if (e.button !== 0 || !e.isPrimary) return;
          e.currentTarget.focus({ preventScroll: true });
          e.currentTarget.setPointerCapture(e.pointerId);
        }}
        onPointerMove={e => {
          const grip = e.currentTarget;
          if (!grip.hasPointerCapture(e.pointerId)) return;
          const box = grip.parentElement!.getBoundingClientRect();
          resize((e.clientY - box.top - grip.offsetHeight / 2) * 100 / (box.height - grip.offsetHeight), false);
        }}
        onLostPointerCapture={() => resize(ratio, true)}
        onKeyDown={e => {
          const next = { ArrowUp: ratio - 5, ArrowDown: ratio + 5, Home: min, End: max }[e.key];
          if (next === undefined) return;
          e.preventDefault();
          resize(next, true);
        }}>
        <span className="h-px flex-1 bg-light-outline-variant dark:bg-dark-outline-variant" />
        <span className="mx-2 w-10 h-1 rounded-full bg-light-outline dark:bg-dark-outline group-hover:bg-light-primary dark:group-hover:bg-dark-primary" />
        <span className="h-px flex-1 bg-light-outline-variant dark:bg-dark-outline-variant" />
      </div>}
      <section className={`flex flex-col min-h-0 rounded-md border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container px-3 ${desktop ? 'pt-2' : 'mt-2'}`}>
        <div className="flex items-center justify-between gap-1 font-title text-title-sm">
          {desktop ? <span className="flex items-center gap-1.5">{title}</span> : (
            <button type="button" aria-expanded={!folded} aria-controls={`${id}-memo`} onClick={toggleFold}
              className="inline-flex items-center gap-1.5 min-h-[44px] flex-1">
              {title}<span className="material-symbols-outlined text-[20px]" aria-hidden="true">{folded ? 'expand_more' : 'expand_less'}</span>
            </button>
          )}
          <span role="status" className={`font-body text-body-sm ${memoStatus === 'failed' || phase === 'conflict' || phase === 'failed' ? 'text-light-error dark:text-dark-error' : 'text-light-on-surface-variant dark:text-dark-on-surface-variant'}`}>{status}</span>
          {teamMemo && !folded && <button type="button" disabled={!reload && (!teamMemo.dirty || teamMemo.disabled)}
            className="shrink-0 rounded-full px-2 min-h-[44px] lg:min-h-8 text-light-primary dark:text-dark-primary disabled:opacity-50"
            onClick={reload ? teamMemo.reload : teamMemo.save}>{reload ? tr('다시 불러오기') : tr('저장')}</button>}
          {memoStatus === 'failed' && onRetryMemo && <button type="button" className="min-h-[44px] min-w-[44px] lg:min-h-8 text-light-primary dark:text-dark-primary underline" onClick={onRetryMemo}>{tr('다시 시도')}</button>}
        </div>
        <div id={`${id}-memo`} hidden={folded} className="flex flex-col flex-1 min-h-0 pb-2 pt-1 gap-1.5">
          <textarea key={teamMemo ? 'team' : 'personal'} disabled={teamMemo?.disabled} readOnly={phase === 'left'} maxLength={teamMemo ? 4000 : undefined}
            aria-label={teamMemo ? tr('팀 고정 메모') : tr('고정 메모 내용')} placeholder={tr('메모를 입력하세요.')} value={pinnedMemo}
            onChange={e => onSavePinnedMemo(e.target.value)}
            className="flex-1 min-h-[44px] w-full resize-none! overflow-y-auto overscroll-contain border-0! rounded! py-1.5! px-1! bg-transparent! text-base! lg:text-sm! leading-relaxed! text-light-on-surface! dark:text-dark-on-surface!" />
          <span className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">{phase === 'conflict' ? tr('다른 팀원이 수정했어요. 내 글을 복사한 뒤 다시 불러오세요.')
            : phase === 'left' ? (teamMemo?.dirty ? tr('이제 이 팀의 팀원이 아니어서 저장할 수 없어요. 필요하면 글을 복사해 두세요.') : tr('이제 이 팀의 팀원이 아니어서 메모를 볼 수 없어요.'))
            : teamMemo ? tr('저장하면 팀원 전체에게 공개돼요.') : tr('내 계정 · 이 기기')}</span>
        </div>
      </section>
    </div>
  );
}
