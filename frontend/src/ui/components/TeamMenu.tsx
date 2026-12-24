import type { ReactNode } from 'react'
import { tr } from '../../i18n'
import type { TeamBrief } from '../../types'
import { AnchoredMenu, MenuItem } from './AnchoredMenu'

type Props = {
  teams: TeamBrief[]
  currentId: number
  button: ReactNode
  buttonLabel?: string
  buttonClass: string
  disabled?: boolean
  busy?: boolean
  onSelect: (id: number) => void
  actions: { icon: string; label: string; onClick: () => void }[]
}

// 지금 보는 팀을 바꾸는 메뉴. 메인 달력과 팀 관리 화면에서 함께 쓴다.
export function TeamMenu({ teams, currentId, onSelect, actions, ...trigger }: Props) {
  return (
    <AnchoredMenu label={tr('팀 바꾸기')} {...trigger}>
      <>
        {teams.map(team => (
          <MenuItem key={team.id} role="menuitemradio" aria-checked={team.id === currentId}
            onClick={() => onSelect(team.id)}>
            <span className="material-symbols-outlined w-5 shrink-0 text-[18px] text-light-primary dark:text-dark-primary" aria-hidden="true">
              {team.id === currentId ? 'check' : ''}
            </span>
            <span className={`min-w-0 flex-1 truncate ${team.id === currentId ? 'font-semibold' : ''}`}>{team.name}</span>
            <span className="shrink-0 font-label text-label-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
              {tr('팀원 {0}명', team.memberCount)}
            </span>
          </MenuItem>
        ))}
        <div role="separator" className="my-1.5 border-t border-light-outline-variant dark:border-dark-outline-variant" />
        {actions.map(action => (
          <MenuItem key={action.label} onClick={action.onClick}>
            <span className="material-symbols-outlined w-5 shrink-0 text-[18px]" aria-hidden="true">{action.icon}</span>
            <span className="min-w-0 flex-1">{action.label}</span>
          </MenuItem>
        ))}
      </>
    </AnchoredMenu>
  )
}
