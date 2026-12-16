// 설정 화면과 프로필 창이 같은 행·묶음 모양을 쓰도록 한곳에 둔다.
export const SETTINGS_ROW_BASE = 'settings-row flex w-full min-h-14 items-center gap-3 rounded-lg border border-light-outline-variant bg-light-surface-container-lowest px-4 py-3 text-left transition-colors hover:bg-light-surface-container-high dark:border-dark-outline-variant dark:bg-dark-surface-container-low dark:hover:bg-dark-surface-container-high'
export const SETTINGS_ROW = `${SETTINGS_ROW_BASE} text-light-on-surface dark:text-dark-on-surface`
export const SETTINGS_LOGOUT_ROW = `${SETTINGS_ROW_BASE} text-light-error hover:bg-light-error/5 dark:text-dark-error dark:hover:bg-dark-error/10`
export const SETTINGS_GROUP_TITLE = 'px-1 font-label text-label-sm font-semibold uppercase tracking-wider text-light-on-surface-variant dark:text-dark-on-surface-variant'
export const SETTINGS_ROW_ICON = 'material-symbols-outlined shrink-0 text-[20px] text-light-on-surface-variant dark:text-dark-on-surface-variant'
