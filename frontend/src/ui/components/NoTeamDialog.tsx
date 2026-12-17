import { tr } from '../../i18n'

export function NoTeamDialog({ onDismiss, onCreateTeam }: {
  onDismiss: () => void
  onCreateTeam: () => void
}) {
  return (
    <div
      className="fixed inset-0 z-50 flex items-start justify-center px-4 pt-[14vh] sm:pt-[18vh] pb-6 overflow-y-auto bg-light-on-surface/40 dark:bg-black/60 backdrop-blur-sm animate-backdrop-enter"
      onClick={onDismiss}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="no-team-title"
        onClick={(e) => e.stopPropagation()}
        className="relative w-full max-w-md p-gutter-lg rounded-xl border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container-low shadow-2xl text-center flex flex-col items-center gap-4 animate-modal-enter"
      >
        <button
          type="button"
          onClick={onDismiss}
          aria-label={tr('내 달력으로 돌아가기')}
          title={tr('내 달력으로 돌아가기')}
          className="absolute right-3 top-3 inline-flex items-center justify-center w-8 h-8 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high transition-colors"
        >
          <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
            close
          </span>
        </button>

        <span className="w-14 h-14 rounded-full bg-light-primary-soft dark:bg-dark-primary-soft text-light-primary dark:text-dark-primary flex items-center justify-center" aria-hidden="true">
          <span className="material-symbols-outlined material-symbols-filled text-[30px]">
            groups
          </span>
        </span>

        <div className="flex flex-col gap-1.5">
          <h2 id="no-team-title" className="font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface">
            {tr('아직 팀이 없어요')}
          </h2>
          <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
            {tr('팀을 만들거나 초대 코드로 들어가면 팀원의 라벨과 일정을 함께 볼 수 있어요.')}
          </p>
        </div>

        <button
          type="button"
          onClick={onCreateTeam}
          className="w-full px-4 py-2.5 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-md hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover transition-colors"
        >
          {tr('팀 만들기 / 들어가기')}
        </button>

        <button
          type="button"
          onClick={onDismiss}
          className="font-label text-label-sm text-light-on-surface-variant dark:text-dark-on-surface-variant hover:text-light-on-surface dark:hover:text-dark-on-surface hover:underline"
        >
          {tr('돌아가기')}
        </button>
      </div>
    </div>
  )
}
