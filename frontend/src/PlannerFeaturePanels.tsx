import { Suspense, useLayoutEffect, useRef } from 'react'
import type { Logout, User } from './api'
import { ErrorBoundary } from './ErrorBoundary'
import { tr } from './i18n'
import { useSettingsPreferences } from './settingsPreferences'
import { showsSnow, type Panel } from './usePlannerNavigation'
import { useCalendarToday } from './ui/components/useSeoulClock'
import './Snowfall.css'
import { GoalsPage, InterviewPage, KokedamaPage, RecommendPage, SettingsPage, ShopPage, ShowcasePage, TeamPage } from './plannerLazy'
import type { KokedamaHealth } from './kokedamaHealth'
import type { RecoveryMissionOption } from './recoveryMissions'
import type { SpoonStatus, TeamBrief } from './types'
import type { SidebarOptionsData } from './PlannerSidebar'
import { LoadingScreen } from './ui/components/LoadingScreen'
import { SidebarOptions } from './ui/components/SidebarContent'

export type FeaturePanel = 'team' | 'goals' | 'interview' | 'recommend' | 'kokedama' | 'shop' | 'showcase' | 'settings' | null

export function Snowfall() {
  const month = Number(useCalendarToday().slice(5, 7))
  const { preferences } = useSettingsPreferences()
  if (!preferences.winterBackground || (month > 2 && month < 12)) return null
  return <div className="snowfall" aria-hidden="true">
    {Array.from({ length: 30 }, (_, i) => <svg key={i} viewBox="0 0 24 24" style={{ left: `${i * 37 % 100}%`, animationDelay: `-${i * 1.37}s`, animationDuration: `${11 + i % 7}s` }}>
      <path d="M12 1v22M8.5 3.5 12 7l3.5-3.5M8.5 20.5 12 17l3.5 3.5M2.5 6l19 12M2.5 18l19-12M3 10l4.7-.7L6 5M18 19l-1.7-4.3 4.7-.7M3 14l4.7.7L6 19M18 5l-1.7 4.3 4.7.7" />
    </svg>)}
  </div>
}

type Props = {
  health?: KokedamaHealth
  featurePanel: FeaturePanel
  panel: Panel | null
  me: User
  teams?: TeamBrief[]
  showHolidays: boolean
  dailyCapacity: number
  isMobile: boolean
  sidebarOptions: SidebarOptionsData
  onClose: () => void
  onTeamAddEvent: (date: string) => void
  onTeams: (teams: TeamBrief[]) => void
  onBackground?: () => void
  onSettingsSectionChange: (section: 'menu' | 'account' | 'interview') => void
  onMeChange: (id: number, fields: Partial<Pick<User, 'nickname' | 'situation' | 'useType'>>) => void
  onLogout: Logout
  beforePasswordChange: () => boolean
  vocaUrl: string
  onOpenFeature: (panel: 'kokedama' | 'shop' | 'showcase') => void // 이끼풀·상점·진열장 화면이 서로를 열 때
  onOpenCalendar: () => void // 이끼풀 머리말의 캘린더 단추와 세 화면의 돌아가기
  onSpoonsChange: (spoons: SpoonStatus) => void // 상점에서 스푼을 쓰면 달력 옆 스푼 현황도 바꿔요
  spoons: SpoonStatus | null // 이끼풀 화면 머리말의 보유 이슬
  recovery: {
    date: string
    onAdd: (title: string, spoons: number) => Promise<boolean>
    missions?: RecoveryMissionOption[]
    onMissionsChange?: (missions: RecoveryMissionOption[]) => void
  }
  recommendInitialTab: 'recovery' | null
}

export function PlannerFeaturePanels({
  health, featurePanel, panel, me, teams, showHolidays, dailyCapacity, isMobile, sidebarOptions,
  onClose, onTeamAddEvent, onTeams, onBackground, onSettingsSectionChange, onMeChange, onLogout, beforePasswordChange, vocaUrl,
  onOpenFeature, onOpenCalendar, onSpoonsChange, spoons, recovery, recommendInitialTab,
}: Props) {
  if (featurePanel === 'recommend') {
    return (
      <ErrorBoundary scope="recommend" resetKey={featurePanel} overlay>
        <RouletteDialog onClose={onClose} recovery={recovery} initialTab={recommendInitialTab} />
      </ErrorBoundary>
    )
  }
  if (featurePanel === null) return null

  return (
    <div
      className={featurePanel === 'team' ? 'feature-shell feature-shell-wide' : 'feature-shell'}
      role="dialog"
      aria-modal="true"
      aria-label={featurePanel === 'goals' ? tr('목표') : tr('더 보기')}
    >
      {showsSnow(panel) && <Snowfall />}
      <div className="feature-shell-inner">
        <ErrorBoundary scope={featurePanel} resetKey={`${featurePanel}:${panel}`}>
          <Suspense fallback={<LoadingScreen />}>
            {featurePanel === 'team' && (
              <TeamPage
                meId={me.id}
                showHolidays={showHolidays}
                dailyCapacity={dailyCapacity}
                onBack={onClose}
                onAddEvent={onTeamAddEvent}
                onTeams={onTeams}
              />
            )}
            {featurePanel === 'goals' && <GoalsPage onBack={onClose} teams={teams} />}
            {featurePanel === 'interview' && <InterviewPage onBack={onClose} />}
            {featurePanel === 'shop' && <ShopPage onBack={onOpenCalendar} onOpenKokedama={() => onOpenFeature('kokedama')} onOpenShowcase={() => onOpenFeature('showcase')} onOpenCalendar={onOpenCalendar} onSpoonsChange={onSpoonsChange} spoons={spoons} />}
            {featurePanel === 'showcase' && <ShowcasePage onBack={onOpenCalendar} onOpenKokedama={() => onOpenFeature('kokedama')} onOpenShop={() => onOpenFeature('shop')} onOpenCalendar={onOpenCalendar} spoons={spoons} />}
            {featurePanel === 'kokedama' && <KokedamaPage health={health} onBack={onOpenCalendar} onOpenShop={() => onOpenFeature('shop')} onOpenShowcase={() => onOpenFeature('showcase')} onOpenCalendar={onOpenCalendar} spoons={spoons} />}
            {featurePanel === 'settings' && (
              <SettingsPage
                onBackground={onBackground}
                plannerOptions={isMobile && <SidebarOptions {...sidebarOptions} onDone={onClose} />}
                section={panel === 'settings-account' ? 'account' : panel === 'settings-interview' ? 'interview' : 'menu'}
                onSectionChange={onSettingsSectionChange}
                onMeChange={onMeChange}
                onBack={onClose}
                onLogout={onLogout}
                beforePasswordChange={beforePasswordChange}
                vocaUrl={vocaUrl}
              />
            )}
          </Suspense>
        </ErrorBoundary>
        {featurePanel === 'team' && (
          <button type="button" className="feature-close" onClick={onClose}>
            {tr('돌아가기')}
          </button>
        )}
      </div>
    </div>
  )
}

function RouletteDialog({ onClose, recovery, initialTab }: {
  onClose: () => void
  recovery: {
    date: string
    onAdd: (title: string, spoons: number) => Promise<boolean>
    missions?: RecoveryMissionOption[]
    onMissionsChange?: (missions: RecoveryMissionOption[]) => void
  }
  initialTab: 'recovery' | null
}) {
  const dialog = useRef<HTMLDialogElement>(null)
  const closeButton = useRef<HTMLButtonElement>(null)

  useLayoutEffect(() => {
    const el = dialog.current!
    el.showModal()
    closeButton.current?.focus({ preventScroll: true })
    return () => el.close()
  }, [])

  return (
    <dialog
      ref={dialog}
      className="feature-shell rw-shell"
      aria-label={tr('추천 룰렛')}
      aria-modal="true"
      onCancel={event => {
        event.preventDefault()
        onClose()
      }}
      onKeyDown={event => {
        if (event.key !== 'Escape' || event.defaultPrevented) return
        event.preventDefault()
        if (!event.nativeEvent.isComposing) onClose()
      }}
      onClick={event => {
        if (event.target !== event.currentTarget) return
        const rect = event.currentTarget.getBoundingClientRect()
        const { clientX: x, clientY: y } = event
        if (x < rect.left || x >= rect.right || y < rect.top || y >= rect.bottom) onClose()
      }}
    >
      <div className="feature-shell-inner">
        <Suspense fallback={<LoadingScreen />}>
          <RecommendPage date={recovery.date} onAdd={recovery.onAdd} onClose={onClose} initialTab={initialTab}
            recoveryMissions={recovery.missions} onRecoveryMissionsChange={recovery.onMissionsChange} />
        </Suspense>
        <button ref={closeButton} type="button" className="feature-close" aria-label={tr('닫기')} onClick={onClose}>
          <svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round">
            <path d="M6 6l12 12M18 6L6 18" />
          </svg>
        </button>
      </div>
    </dialog>
  )
}
