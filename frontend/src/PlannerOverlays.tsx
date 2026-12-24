import { useState, lazy, Suspense, type ComponentProps } from 'react'
import { ErrorBoundary } from './ErrorBoundary'
import { EventModal, ProfileModal, SettingsPage, TaskModal } from './plannerLazy'
import { ScopeDialog } from './review/OccurrenceScope'
import type { OccurrenceScope, ScopePrompt } from './review/seriesActions'
import { EventQuickMenu, type QuickAction } from './ui/components/EventQuickMenu'
import { LoadingScreen } from './ui/components/LoadingScreen'
import { SearchModal } from './ui/components/SearchModal'
import type { CalendarEvent } from './ui/types/calendar'
import { convertSlot, storageZone } from './ui/utils/calendarTimeZone'
import { useSettingsPreferences } from './settingsPreferences'

const EventShareDialog = lazy(() => import('./ui/components/EventShareDialog').then(m => ({ default: m.EventShareDialog })))

export type EventPopup = {
  id: string
  revision: number
  trigger: HTMLElement
} & ({ mode: 'menu'; x: number; y: number } | { mode: 'share' | 'copyText' | 'copying' })

type Props = {
  search: ComponentProps<typeof SearchModal>
  eventPopup: EventPopup | null
  popupEvent: CalendarEvent | undefined
  onQuickAction: (action: QuickAction) => void
  onCloseEventPopup: () => void
  onNotice: (message: string) => void
  scopePrompt: ScopePrompt | null
  onScopeClose: (choice: OccurrenceScope | null) => void
  allowTaskCreation: boolean
  eventModalOpen: boolean
  eventModal: Omit<ComponentProps<typeof EventModal>, 'isOpen'>
  taskModalOpen: boolean
  taskModal: Omit<ComponentProps<typeof TaskModal>, 'isOpen'>
  profileOpen: boolean
  profileModal: Omit<ComponentProps<typeof ProfileModal>, 'isOpen'>
  settingsOpen: boolean
  settingsModal: ComponentProps<typeof SettingsPage>
}

// 지난 날짜를 마감일로 켜 두면 다음에 열 때 바로 보관함으로 넘어간다. 마감일이 될 날짜가 오늘(서울)부터일 때만 켠다.
const dueOn = (date: string, { dueByDefault, todayIso }: Props['taskModal']) => Boolean(dueByDefault) && date >= todayIso

export function PlannerOverlays({
  search, eventPopup, popupEvent, onQuickAction, onCloseEventPopup, onNotice,
  scopePrompt, onScopeClose, eventModalOpen, eventModal, taskModalOpen, taskModal,
  profileOpen, profileModal, settingsOpen, settingsModal, allowTaskCreation,
}: Props) {
  return (
    <>
      <ErrorBoundary scope="search" resetKey={search.isOpen} overlay>
        <SearchModal {...search} />
      </ErrorBoundary>

      {popupEvent && eventPopup?.mode === 'menu' && (
        <ErrorBoundary scope="event-menu" resetKey={eventPopup.mode} overlay>
          <EventQuickMenu title={popupEvent.title} x={eventPopup.x} y={eventPopup.y}
            onAction={onQuickAction} onClose={onCloseEventPopup} />
        </ErrorBoundary>
      )}
      {popupEvent && (eventPopup?.mode === 'share' || eventPopup?.mode === 'copyText') && (
        <ErrorBoundary scope="event-share" resetKey={eventPopup.mode} overlay>
          <Suspense fallback={null}>
            <EventShareDialog event={popupEvent} mode={eventPopup.mode} onClose={onCloseEventPopup} onNotice={onNotice} />
          </Suspense>
        </ErrorBoundary>
      )}

      {scopePrompt && (
        <ErrorBoundary scope="scope-prompt" resetKey={Boolean(scopePrompt)} overlay>
          <ScopeDialog prompt={scopePrompt} onClose={onScopeClose} />
        </ErrorBoundary>
      )}

      {eventModalOpen && (
        <ErrorBoundary scope="event-modal" resetKey={eventModalOpen} overlay>
          <Suspense fallback={<LoadingScreen />}>
            <CalendarEditor eventModal={eventModal} taskModal={taskModal} allowTaskCreation={allowTaskCreation} />
          </Suspense>
        </ErrorBoundary>
      )}

      {taskModalOpen && (
        <ErrorBoundary scope="task-modal" resetKey={taskModalOpen} overlay>
          <Suspense fallback={<LoadingScreen />}>
            <TaskModal isOpen={taskModalOpen} {...taskModal} dueByDefault={dueOn(taskModal.defaultDate, taskModal)} />
          </Suspense>
        </ErrorBoundary>
      )}

      {profileOpen && (
        <ErrorBoundary scope="profile-modal" resetKey={profileOpen} overlay>
          <Suspense fallback={<LoadingScreen />}>
            <ProfileModal isOpen={profileOpen} {...profileModal} />
          </Suspense>
        </ErrorBoundary>
      )}

      {settingsOpen && (
        <ErrorBoundary scope="settings-modal" resetKey={settingsOpen} overlay>
          <Suspense fallback={<LoadingScreen />}>
            <SettingsPage {...settingsModal} />
          </Suspense>
        </ErrorBoundary>
      )}

    </>
  )
}

function CalendarEditor({ eventModal, taskModal, allowTaskCreation }: Pick<Props, 'eventModal' | 'taskModal' | 'allowTaskCreation'>) {
  const [draft, setDraft] = useState({ task: false, defaultTitle: eventModal.defaultTitle, defaultDate: eventModal.defaultDate })
  const { timeZone } = useSettingsPreferences().preferences
  const creating = !eventModal.initialEvent && !eventModal.duplicateFrom
  const shared = {
    defaultDate: draft.defaultDate, defaultTitle: draft.defaultTitle,
    anchorDate: eventModal.defaultDate, anchorHour: eventModal.defaultStartHour,
    switchKind: allowTaskCreation ? (title: string, date: string) => setDraft({
      task: !draft.task, defaultTitle: title, defaultDate: date || eventModal.defaultDate,
    }) : undefined,
  }
  // 달력에서 누른 칸 옆에 창을 띄우도록 서울 기준 시각을 화면의 시간대로 되돌린다.
  const cell = convertSlot(eventModal.defaultDate, eventModal.defaultStartHour ?? 10, storageZone, timeZone)
  if (draft.task) return <TaskModal isOpen {...taskModal} {...shared} {...(cell && { anchorDate: cell.date, anchorHour: cell.hour })} initialTask={null}
    dueByDefault={dueOn(draft.defaultDate, taskModal)}
    defaultListId={taskModal.taskLists[0]?.id ?? ''} onClose={eventModal.onClose} />
  return <EventModal isOpen {...eventModal} {...(creating && shared)} />
}
