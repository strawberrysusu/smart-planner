import { useEffect, useRef, useState, type ReactNode } from 'react'
import type { User } from './api'
import NotificationBell from './NotificationBell'

export type PlannerTab = 'calendar' | 'goals' | 'team' | 'recommend' | 'menu'

type ShellProps = {
  me: User
  tab: PlannerTab
  onNavigate: (tab: PlannerTab) => void
  children: ReactNode
}

function Brand() {
  return (
    <span className="shell-brand">
      <span className="shell-mark" aria-hidden="true">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinejoin="round" strokeLinecap="round">
          <path d="m12 3 8.3 6.2-3.2 9.9H6.9L3.7 9.2Z" />
          <path d="m8.8 11.6 2.2 2.3 4.3-4.5" />
        </svg>
      </span>
      <span className="shell-wordmark">pentask</span>
    </span>
  )
}

export function AuthShell({ children }: { children: ReactNode }) {
  return (
    <div className="shell-auth">
      <header className="shell-masthead"><Brand /></header>
      {children}
    </div>
  )
}

const tabInfo = {
  calendar: { text: '캘린더', name: '내 캘린더', icon: <><rect x="3.4" y="5" width="17.2" height="16" rx="2.7" /><path d="M7.7 3v4M16.3 3v4M3.7 10h16.6m-13 4h.4m3.9 0h.4m3.9 0h.4m-9 3.4h.4m3.9 0h.4" /></> },
  goals: { text: '할 일', name: '할 일 (목표)', icon: <><path d="M20.5 11.1v.9a8.6 8.6 0 1 1-5.1-7.9" /><path d="m8.8 10.8 3.4 3.4 8-8.5" /></> },
  team: { text: '팀', name: '팀', icon: <><circle cx="9.1" cy="8" r="3" /><path d="M3 19v-1.1a5.8 5.8 0 0 1 11.6 0V19m1.1-13.8a2.9 2.9 0 0 1 0 5.7m1.1 2.2a5 5 0 0 1 4.2 4.9v1" /></> },
  recommend: { text: '추천', name: '추천', icon: <><rect x="3.4" y="3.4" width="17.2" height="17.2" rx="3.7" /><g fill="currentColor" stroke="none"><circle cx="8" cy="8" r="1.4" /><circle cx="16" cy="8" r="1.4" /><circle cx="12" cy="12" r="1.4" /><circle cx="8" cy="16" r="1.4" /><circle cx="16" cy="16" r="1.4" /></g></> },
  menu: { text: '메뉴', name: '메뉴', icon: <path d="M4 6h16M4 12h16M4 18h16" /> },
} satisfies Record<PlannerTab, { text: string; name: string; icon: ReactNode }>

function Profile({ me }: { me: User }) {
  const [open, setOpen] = useState(false)
  const box = useRef<HTMLDivElement>(null)
  const button = useRef<HTMLButtonElement>(null)
  const name = me.nickname.trim() || me.email
  const initial = Array.from(name)[0] || '나'

  useEffect(() => {
    if (!open) return
    function outside(event: Event) {
      if (event.target instanceof Node && !box.current?.contains(event.target)) setOpen(false)
    }
    function escape(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        setOpen(false)
        button.current?.focus()
      }
    }
    document.addEventListener('pointerdown', outside)
    document.addEventListener('focusin', outside)
    document.addEventListener('keydown', escape)
    return () => {
      document.removeEventListener('pointerdown', outside)
      document.removeEventListener('focusin', outside)
      document.removeEventListener('keydown', escape)
    }
  }, [open])

  return (
    <div className="shell-profile" ref={box}>
      <button type="button" className="shell-avatar" title={`${name} 프로필`} aria-label={`${name} 프로필`} aria-controls="planner-profile" aria-expanded={open} ref={button} onClick={() => setOpen(!open)}>
        {initial}
      </button>
      {open && (
        <section id="planner-profile" className="shell-profile-card" aria-label="내 계정">
          <span className="shell-profile-caption">내 계정</span>
          <strong>{name}</strong>
          <span>{me.email}</span>
        </section>
      )}
    </div>
  )
}

export function PlannerShell({ me, tab, onNavigate, children }: ShellProps) {
  // The portal host must be in the document even on the very first calendar render.
  // A stable callback ref also resets the host cleanly when the account changes.
  const [toolbar, setToolbar] = useState<HTMLDivElement | null>(null)
  const calendar = tab === 'calendar'

  function tabButton(key: PlannerTab) {
    const item = tabInfo[key]
    return (
      <button key={key} type="button" className="shell-tab" title={item.name} aria-label={item.name} aria-current={tab === key ? 'page' : undefined} onClick={() => onNavigate(key)}>
        <svg viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">{item.icon}</svg>
        <span>{item.text}</span>
      </button>
    )
  }

  return (
    <div className={`app pentask-shell${calendar ? ' shell-calendar' : ''}`}>
      <header className="shell-masthead">
        <button type="button" className="shell-home" aria-label="pentask 홈" onClick={() => onNavigate('calendar')}><Brand /></button>
        <div id="calendar-toolbar" ref={setToolbar} hidden={!calendar} />
        <nav className="shell-nav" aria-label="플래너 메뉴">
          <div className="shell-tools">{tabButton('team')}{tabButton('recommend')}{tabButton('menu')}</div>
          <div className="shell-views">{tabButton('calendar')}{tabButton('goals')}</div>
        </nav>
        <div className="shell-account"><NotificationBell /><Profile me={me} /></div>
      </header>
      <main className="app-main">{(!calendar || toolbar !== null) && children}</main>
    </div>
  )
}
