import { tr } from '../../i18n'
import type { TeamBrief } from '../../types'
import { AnchoredMenu, MenuItem } from './AnchoredMenu'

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

// 팀이 여럿이면 켜고 끄는 대신 보여 줄 팀을 하나씩 고른다.
export function ShareWithTeams({ teams, teamIds, compact = false, disabled = false, onChange }: {
  teams: TeamBrief[]
  teamIds: number[]
  compact?: boolean
  disabled?: boolean
  onChange: (teamIds: number[]) => void
}) {
  const chosen = teams.filter(team => teamIds.includes(team.id))
  const text = chosen.length === 0 ? tr('팀에 공유') : chosen.length === 1 ? chosen[0].name : tr('{0}개 팀에 공유', chosen.length)
  const color = chosen.length
    ? 'bg-light-primary-soft text-light-on-primary-soft dark:bg-dark-primary-soft dark:text-dark-on-primary-soft'
    : 'text-light-on-surface-variant hover:bg-light-surface-container-high dark:text-dark-on-surface-variant dark:hover:bg-dark-surface-container-high'
  return (
    <AnchoredMenu label={tr('보여 줄 팀')} align="right"
      buttonLabel={chosen.length ? tr('보여 줄 팀: {0}', chosen.map(team => team.name).join(', ')) : tr('팀에 공유')}
      buttonClass={`inline-flex shrink-0 items-center gap-1 rounded-full font-label text-label-sm transition-colors ${compact ? 'h-6 px-1.5' : 'px-3 py-1.5'} ${color}`}
      button={<>
        <span className={`material-symbols-outlined ${compact ? 'text-[14px]' : 'text-[16px]'}`} aria-hidden="true">{chosen.length ? 'groups' : 'share'}</span>
        {compact ? chosen.length > 0 && <span className="font-mono tabular-nums">{chosen.length}</span> : <span className="max-w-40 truncate">{text}</span>}
        <span className={`material-symbols-outlined ${compact ? 'text-[14px]' : 'text-[16px]'}`} aria-hidden="true">expand_more</span>
      </>}>
      <>
        <div className="px-3 py-1 font-label text-label-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">{tr('보여 줄 팀')}</div>
        {teams.map(team => {
          const on = teamIds.includes(team.id)
          return (
            <MenuItem key={team.id} role="menuitemcheckbox" aria-checked={on} aria-disabled={disabled || undefined}
              onClick={() => {
                if (!disabled) onChange(teams.filter(item => (item.id === team.id ? !on : teamIds.includes(item.id))).map(item => item.id))
              }}>
              <span className="material-symbols-outlined text-[20px] text-light-primary dark:text-dark-primary" aria-hidden="true">
                {on ? 'check_box' : 'check_box_outline_blank'}
              </span>
              <span className="min-w-0 flex-1 truncate">{team.name}</span>
            </MenuItem>
          )
        })}
      </>
    </AnchoredMenu>
  )
}
