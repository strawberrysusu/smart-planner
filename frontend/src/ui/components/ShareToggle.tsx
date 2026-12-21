import { tr } from '../../i18n'

type Props = {
  checked: boolean
  disabled?: boolean
  compact?: boolean
  label?: string
  onChange: (next: boolean) => void
}

// 목록·목표를 팀원에게 보여 줄지 화면 오른쪽 위에서 켜고 끈다.
export default function ShareToggle({ checked, disabled = false, compact = false, label = '팀에 공유', onChange }: Props) {
  const text = tr(label)
  if (compact) {
    return (
      <button
        type="button"
        role="switch"
        aria-checked={checked}
        aria-label={text}
        title={checked ? tr('공유 중') : text}
        disabled={disabled}
        onClick={() => onChange(!checked)}
        className={`inline-flex h-6 shrink-0 items-center gap-1 rounded-full px-1.5 transition-colors disabled:opacity-50 ${
          checked
            ? 'bg-light-primary-soft text-light-primary dark:bg-dark-primary-soft dark:text-dark-primary'
            : 'text-light-on-surface-variant hover:bg-light-surface-container-high dark:text-dark-on-surface-variant dark:hover:bg-dark-surface-container-high'
        }`}
      >
        <span className="material-symbols-outlined text-[14px]" aria-hidden="true">
          {checked ? 'groups' : 'share'}
        </span>
        <span
          className={`relative inline-flex h-3.5 w-6 rounded-full transition-colors ${
            checked ? 'bg-light-primary dark:bg-dark-primary' : 'bg-light-surface-container-highest dark:bg-dark-surface-container-highest'
          }`}
          aria-hidden="true"
        >
          <span
            className={`absolute left-0.5 top-0.5 h-2.5 w-2.5 rounded-full bg-white transition-transform ${
              checked ? 'translate-x-2.5' : ''
            }`}
          />
        </span>
      </button>
    )
  }
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      disabled={disabled}
      onClick={() => onChange(!checked)}
      className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1.5 font-label text-label-sm whitespace-nowrap transition-colors disabled:opacity-50 ${
        checked
          ? 'bg-light-primary-soft text-light-on-primary-soft dark:bg-dark-primary-soft dark:text-dark-on-primary-soft'
          : 'text-light-on-surface-variant hover:bg-light-surface-container-high dark:text-dark-on-surface-variant dark:hover:bg-dark-surface-container-high'
      }`}
    >
      <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
        {checked ? 'groups' : 'share'}
      </span>
      <span>{text}</span>
      <span
        className={`relative inline-flex h-5 w-9 rounded-full transition-colors ${
          checked ? 'bg-light-primary dark:bg-dark-primary' : 'bg-light-surface-container-highest dark:bg-dark-surface-container-highest'
        }`}
        aria-hidden="true"
      >
        <span
          className={`absolute left-0.5 top-0.5 h-4 w-4 rounded-full bg-white transition-transform ${
            checked ? 'translate-x-4' : ''
          }`}
        />
      </span>
    </button>
  )
}
