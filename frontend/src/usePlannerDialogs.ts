import { useRef, useState } from 'react'
import { todayKey } from './dates'
import type { SeriesView, ScopePrompt, OccurrenceScope } from './review/seriesActions'
import { SEED_TASK_LISTS } from './ui/data/seedTasks'
import type { CalendarEvent, TaskItem } from './ui/types/calendar'

type Options = {
  openOverlay: (cancel: () => void) => void
}

export function usePlannerDialogs({ openOverlay }: Options) {
  const editingRevision = useRef<number | null>(null)
  const [editingSeries, setEditingSeries] = useState<SeriesView | null>(null)
  const [scopePrompt, setScopePrompt] = useState<ScopePrompt | null>(null)
  const [editingEvent, setEditingEvent] = useState<CalendarEvent | null>(null)
  const [duplicateFrom, setDuplicateFrom] = useState<CalendarEvent | null>(null)
  const [modalDefaultDate, setModalDefaultDate] = useState<string>(() => todayKey())
  const [modalDefaultHour, setModalDefaultHour] = useState(10)
  const [modalDefaultTitle, setModalDefaultTitle] = useState('')
  const [editingTask, setEditingTask] = useState<TaskItem | null>(null)
  const [modalDefaultListId, setModalDefaultListId] = useState<string>(SEED_TASK_LISTS[0].id)
  const [modalDefaultTaskTitle, setModalDefaultTaskTitle] = useState('')
  const [recoveryOpen, setRecoveryOpen] = useState(false)

  function askScope(view: SeriesView, deleting: boolean, notice?: string) {
    return new Promise<OccurrenceScope | null>(resolve => {
      const finish = (choice: OccurrenceScope | null) => {
        setScopePrompt(null)
        resolve(choice)
      }
      openOverlay(() => finish(null))
      setScopePrompt({ view, deleting, memoNotice: notice, resolve: finish })
    })
  }

  function beginCreateEvent(dateIso: string, hour = 10, defaultTitle = '', copy?: CalendarEvent | null) {
    editingRevision.current = null
    setEditingSeries(null)
    setEditingEvent(null)
    setDuplicateFrom(copy ?? null)
    setModalDefaultDate(dateIso)
    setModalDefaultHour(hour)
    setModalDefaultTitle(defaultTitle)
  }

  function beginEditEvent(event: CalendarEvent, series: SeriesView | null, revision: number) {
    editingRevision.current = revision
    setEditingSeries(series)
    setDuplicateFrom(null)
    setEditingEvent(event)
    setModalDefaultDate(event.date)
    setModalDefaultTitle('')
  }

  function beginCreateTask(listId: string, defaultTitle = '') {
    setEditingTask(null)
    setModalDefaultListId(listId)
    setModalDefaultTaskTitle(defaultTitle)
  }

  function beginEditTask(task: TaskItem) {
    setEditingTask(task)
    setModalDefaultListId(task.listId)
    setModalDefaultTaskTitle('')
  }

  return {
    editingRevision, editingSeries, scopePrompt, askScope,
    editingEvent, duplicateFrom, clearDuplicateFrom: () => setDuplicateFrom(null),
    modalDefaultDate, modalDefaultHour, modalDefaultTitle,
    editingTask, modalDefaultListId, modalDefaultTaskTitle,
    beginCreateEvent, beginEditEvent, beginCreateTask, beginEditTask,
    recoveryOpen, setRecoveryOpen,
  }
}
