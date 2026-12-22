import type { ComponentProps, Ref } from 'react'
import { tr } from './i18n'
import { SidebarContent, SidebarOptions } from './ui/components/SidebarContent'
import { RoulettePicture } from './ui/components/RoulettePicture'
import type {
  AppSection,
  CalendarCategoryConfig,
  CalendarEvent,
  TaskItem,
  ViewMode,
} from './ui/types/calendar'

export type SidebarOptionsData = ComponentProps<typeof SidebarOptions>

type DesktopProps = {
  activeSection: AppSection
  sidebarPinned: boolean
  inert?: boolean
  activeCalendars: Record<string, boolean>
  categories: CalendarCategoryConfig[]
  activeListFilter: string
  onChangeListFilter: (filter: string) => void
  onToggleCalendar: (id: string) => void
  onOpenCreate: () => void
  onOpenSearch: () => void
  onOpenRecovery: () => void
  sidebarOptions: SidebarOptionsData
  onHome: () => void
  onSelectDate: (date: string) => void
  events: CalendarEvent[]
  onSelectEvent: (event: CalendarEvent) => void
  onCreateEvent: () => void
  onCreateTask: () => void
  onSelectTask: (task: TaskItem) => void
  teamName: string | null
  onChangeScope: (scope: 'personal' | 'team') => void
  marketUnlocked?: boolean
  onOpenPanel: (panel: 'team' | 'goals' | 'interview' | 'recommend' | 'kokedama' | 'shop' | 'showcase' | 'settings') => void
}

export function PlannerDesktopSidebar({
  activeSection, sidebarPinned, inert, activeCalendars, categories,
  activeListFilter, onChangeListFilter, onToggleCalendar, onOpenCreate, onOpenSearch, onOpenRecovery,
  sidebarOptions, onHome, onSelectDate, events, onSelectEvent, onCreateEvent, onCreateTask,
  onSelectTask, teamName, onChangeScope, onOpenPanel, marketUnlocked,
}: DesktopProps) {
  return (
    <aside
      inert={inert}
      aria-label={tr('캘린더 및 할 일 사이드바')}
      className={`relative hidden md:flex flex-col shrink-0 bg-light-surface-container-low dark:bg-dark-surface-container-low border-r border-light-outline-variant dark:border-dark-outline-variant overflow-hidden transition-[width] duration-300 ease-[cubic-bezier(0.2,0,0,1)] ${
        sidebarPinned ? 'w-[232px] lg:w-[256px]' : 'w-[56px]'
      }`}
    >
      <div className="relative flex-1 min-h-0 overflow-hidden">
        <div
          inert={sidebarPinned}
          className={`absolute inset-x-0 top-0 bottom-0 flex flex-col items-center gap-2.5 pt-3 pb-2 overflow-y-auto transition-all ease-[cubic-bezier(0.2,0,0,1)] ${
            sidebarPinned
              ? 'opacity-0 pointer-events-none -translate-x-2 duration-100'
              : 'opacity-100 translate-x-0 duration-150 delay-100'
          }`}
        >
          <button
            type="button"
            onClick={onOpenCreate}
            aria-label={activeSection === 'tasks' ? tr('새 할 일') : tr('새 일정')}
            title={activeSection === 'tasks' ? tr('새 할 일') : tr('새 일정')}
            className="w-10 h-10 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink shadow-xs hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover hover:scale-105 active:scale-95 flex items-center justify-center transition-all duration-200 ease-[cubic-bezier(0.2,0,0,1)] cursor-pointer"
          >
            <span className="material-symbols-outlined text-[20px]" aria-hidden="true">
              {activeSection === 'tasks' ? 'add_task' : 'add'}
            </span>
          </button>

          <button
            type="button"
            onClick={onOpenSearch}
            aria-label={tr('캘린더, 일정 및 할 일 검색')}
            title={tr('검색 (⌘K)')}
            className="w-9 h-9 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high hover:text-light-on-surface dark:hover:text-dark-on-surface flex items-center justify-center transition-colors duration-state-change"
          >
            <span className="material-symbols-outlined text-[19px]" aria-hidden="true">
              search
            </span>
          </button>

          <div className="w-6 h-px bg-light-outline-variant/50 dark:bg-dark-outline-variant/50 my-0.5" />

          {activeSection === 'tasks' ? (
            <>
              <button
                type="button"
                onClick={() => onChangeListFilter('all')}
                aria-label={tr('전체 할 일')}
                aria-pressed={activeListFilter === 'all'}
                title={tr('전체 할 일')}
                className={`w-9 h-9 rounded-full flex items-center justify-center transition-colors ${
                  activeListFilter === 'all'
                    ? 'bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink'
                    : 'text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                }`}
              >
                <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                  checklist
                </span>
              </button>
              <button
                type="button"
                onClick={() => onChangeListFilter('starred')}
                aria-label={tr('중요')}
                aria-pressed={activeListFilter === 'starred'}
                title={tr('중요')}
                className={`w-9 h-9 rounded-full flex items-center justify-center transition-colors ${
                  activeListFilter === 'starred'
                    ? 'bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink'
                    : 'text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                }`}
              >
                <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                  star
                </span>
              </button>
            </>
          ) : (
            <>
              {categories.map((cal) => {
                const active = activeCalendars[cal.id]
                return (
                  <button
                    key={cal.id}
                    type="button"
                    onClick={() => onToggleCalendar(cal.id)}
                    aria-label={tr('{0} 라벨 {1}', cal.label, active ? tr('숨기기') : tr('표시'))}
                    aria-pressed={active}
                    title={cal.label}
                    className={`w-9 h-9 rounded-full flex items-center justify-center transition-all duration-state-change ${
                      active
                        ? 'bg-light-surface-container dark:bg-dark-surface-container text-light-on-surface dark:text-dark-on-surface'
                        : 'text-light-on-surface-variant/40 dark:text-dark-on-surface-variant/40 hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                    }`}
                  >
                    <span
                      className={`w-3 h-3 rounded-sm ${cal.swatchClass} ${active ? 'opacity-100' : 'opacity-35'}`}
                      aria-hidden="true"
                    />
                  </button>
                )
              })}

              <button
                type="button"
                onClick={onOpenRecovery}
                aria-label={tr('회복 미션')}
                title={tr('회복 미션')}
                className="mt-auto mb-2 w-10 h-10 rounded-full bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-tertiary dark:text-dark-tertiary border border-light-outline-variant/60 dark:border-dark-outline-variant/60 hover:bg-light-tertiary dark:hover:bg-dark-tertiary hover:text-light-on-tertiary dark:hover:text-dark-on-tertiary flex items-center justify-center transition-colors duration-state-change"
              >
                <RoulettePicture className="size-[18px]" />
              </button>
            </>
          )}
        </div>

        <div
          id="planner-sidebar"
          inert={!sidebarPinned}
          className={`hidden min-[56rem]:flex w-[232px] lg:w-[256px] h-full px-gutter-md pb-gutter-md pt-3 flex-col overflow-hidden transition-all ease-[cubic-bezier(0.2,0,0,1)] ${
            sidebarPinned
              ? 'opacity-100 translate-x-0 duration-150 delay-100'
              : 'opacity-0 -translate-x-4 pointer-events-none duration-100'
          }`}
        >
          <SidebarContent marketUnlocked={marketUnlocked}
            {...sidebarOptions}
            onHome={onHome}
            onSelectDate={onSelectDate}
            events={events}
            onSelectEvent={onSelectEvent}
            onCreateEvent={onCreateEvent}
            onCreateTask={onCreateTask}
            onSelectTask={onSelectTask}
            teamName={teamName}
            onChangeScope={onChangeScope}
            onOpenPanel={onOpenPanel}
          />
        </div>
      </div>
    </aside>
  )
}

type DrawerProps = {
  drawerOpen: boolean
  onCloseDrawer: () => void
  drawerCloseButton: Ref<HTMLButtonElement>
  sidebarOptions: SidebarOptionsData
  onHome: () => void
  onSelectDate: (date: string, lunar?: string) => void
  events: CalendarEvent[]
  onSelectEvent: (event: CalendarEvent) => void
  onCreateEvent: () => void
  onCreateTask: () => void
  onSelectTask: (task: TaskItem) => void
  teamName: string | null
  onChangeScope: (scope: 'personal' | 'team') => void
  marketUnlocked?: boolean
  onOpenPanel: (panel: 'team' | 'goals' | 'interview' | 'recommend' | 'kokedama' | 'shop' | 'showcase' | 'settings') => void
  mobileNavigation?: {
    nickname: string
    openProfile: () => void
    viewMode: ViewMode
    selectView: (view: ViewMode) => void
  }
  onSelectTasks: () => void
}

export function PlannerMobileDrawer({
  drawerOpen, onCloseDrawer, drawerCloseButton, sidebarOptions, onHome, onSelectDate, events,
  onSelectEvent, onCreateEvent, onCreateTask, onSelectTask, teamName, onChangeScope, onOpenPanel, marketUnlocked,
  mobileNavigation, onSelectTasks,
}: DrawerProps) {
  return (
    <div
      onClick={onCloseDrawer}
      inert={!drawerOpen}
      id="planner-drawer"
      role="dialog"
      aria-modal="true"
      aria-label={tr('사이드바 메뉴')}
      className={`planner-drawer-overlay min-[56rem]:hidden fixed inset-0 z-40 bg-light-on-surface/40 dark:bg-black/60 flex transition-opacity duration-200 ${
        drawerOpen ? 'opacity-100 pointer-events-auto' : 'opacity-0 pointer-events-none'
      }`}
    >
      <aside
        onClick={(e) => e.stopPropagation()}
        aria-label={tr('사이드바 메뉴')}
        className={`w-full h-full bg-light-surface-container-low dark:bg-dark-surface-container-low p-gutter-md flex flex-col gap-gutter-md overflow-hidden transition-transform duration-300 ease-[cubic-bezier(0.2,0,0,1)] ${
          drawerOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        <SidebarContent marketUnlocked={marketUnlocked}
          {...sidebarOptions}
          onHome={onHome}
          onSelectDate={onSelectDate}
          events={events}
          onSelectEvent={onSelectEvent}
          onCreateEvent={onCreateEvent}
          onCreateTask={onCreateTask}
          onSelectTask={onSelectTask}
          teamName={teamName}
          onChangeScope={onChangeScope}
          onOpenPanel={onOpenPanel}
          onCloseDrawer={onCloseDrawer}
          drawerCloseButton={drawerCloseButton}
          mobileNavigation={mobileNavigation}
          onSelectTasks={onSelectTasks}
          isDrawer
        />
      </aside>
    </div>
  )
}
