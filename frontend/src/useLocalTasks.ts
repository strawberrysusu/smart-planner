import { useEffect, useEffectEvent, useMemo, useRef, useState } from 'react'
import { api, getCurrentUserId } from './api'
import { tr } from './i18n'
import { LocalChangeConflict, type LocalPlanner, type PlannerStore } from './plannerStorage'
import { newRequestId } from './requestIds'
import type { SettingsLanguage } from './settingsPreferences'
import { showTask, showTaskList } from './ui/data/seedTasks'
import {
  includesBoard,
  toTaskItem,
  toTaskList,
  toTaskPayload,
  uploadLegacyBoard,
  type ServerTask,
  type ServerTaskBoard,
} from './ui/data/serverTasks'
import type { EnergyLayer, TaskItem, TaskList } from './ui/types/calendar'
import { overdueForArchive } from './ui/utils/taskArchive'

type TaskPreferences = {
  pinnedMemo: string
  walkAdded: boolean
  dailyCapacity: number
  showHolidays: boolean
  isDark: boolean
  hideDDay: boolean
  hideCalendarList: boolean
}

type Options = {
  meId: number
  initial: LocalPlanner
  store: PlannerStore | null
  onlineRetryKey: number
  todayIso: string
  selectedDate: string
  language: SettingsLanguage
  editingTask: TaskItem | null
  preferences: TaskPreferences
  showToast: (message: string) => void
}

export function useLocalTasks({
  meId, initial, store, onlineRetryKey, todayIso, selectedDate, language, editingTask, preferences, showToast,
}: Options) {
  const [saveError, setSaveError] = useState('')
  const localSavePending = useRef(false)
  const [taskLists, setTaskLists] = useState<TaskList[]>([])
  const [tasks, setTasks] = useState<TaskItem[]>([])
  const [seenTaskDeadlines, setSeenTaskDeadlines] = useState<string[]>(initial.seenTaskDeadlines ?? [])
  const [pendingTaskUpload, setPendingTaskUpload] = useState(!!initial.pendingTaskUpload)
  const [tasksReady, setTasksReady] = useState(false)
  const [tasksFromServer, setTasksFromServer] = useState(false)
  const [activeListFilter, setActiveListFilter] = useState<'all' | 'starred' | string>('all')
  const missingTaskStore = !store && (!tasksFromServer || taskLists.length === 0)

  const {
    pinnedMemo, walkAdded, dailyCapacity, showHolidays, isDark, hideDDay, hideCalendarList,
  } = preferences
  const localPlanner = useMemo(() => ({
    tasks: tasksReady ? tasks : initial.tasks,
    taskLists: tasksReady ? taskLists : initial.taskLists,
    ...(pendingTaskUpload && { pendingTaskUpload }),
    ...(seenTaskDeadlines.length && { seenTaskDeadlines }),
    pinnedMemo, walkAdded, dailyCapacity, showHolidays, isDark, hideDDay,
    ...(hideCalendarList && { hideCalendarList }),
  }), [initial, tasksReady, taskLists, tasks, pendingTaskUpload, seenTaskDeadlines,
    pinnedMemo, walkAdded, dailyCapacity, showHolidays, isDark, hideDDay, hideCalendarList])

  const prepareUpload = useEffectEvent(async (target: PlannerStore) => {
    setPendingTaskUpload(true)
    // 첫 POST 전에 복구 상태부터 저장해야 목록만 올라간 채 탭이 닫혀도 이어서 보낼 수 있다.
    await target.save({ ...localPlanner, pendingTaskUpload: true })
  })

  useEffect(() => {
    let cancelled = false
    const active = () => !cancelled && getCurrentUserId() === meId
    const post = async (path: string, body: unknown) =>
      active() ? api<unknown>('POST', path, body) : { ok: false }
    const getBoard = () => api<ServerTaskBoard>('GET', '/api/tasks')
    function restoreBackup() {
      setTaskLists(store ? initial.taskLists : [])
      setTasks(store ? initial.tasks : [])
      setTasksFromServer(false)
      setTasksReady(true)
    }
    async function load() {
      const result = await getBoard()
      if (cancelled) return
      if (!result.ok || !result.data) return restoreBackup()
      let board = result.data
      const serverEmpty = board.lists.length === 0 && board.tasks.length === 0
      if (store && (serverEmpty || initial.pendingTaskUpload)) {
        const listIds = new Set(board.lists.map(list => list.id))
        const taskIds = new Set(board.tasks.map(task => task.id))
        const lists = initial.taskLists.filter(list => !listIds.has(list.id))
        const items = initial.tasks.filter(task => !taskIds.has(task.id))
        if (lists.length || items.length) {
          try {
            await prepareUpload(store)
          } catch {
            if (!cancelled) restoreBackup()
            return
          }
          if (!active()) return
          const migrated = await uploadLegacyBoard(lists, items, post, getBoard)
          if (!active()) return
          if (!migrated || !includesBoard(migrated, initial)) return restoreBackup()
          board = migrated
        }
        setPendingTaskUpload(false)
      }
      setTaskLists(board.lists.map(toTaskList))
      setTasks(board.tasks.map(toTaskItem))
      setTasksFromServer(true)
      setTasksReady(true)
    }
    void load()
    return () => { cancelled = true }
  }, [meId, initial, store, onlineRetryKey])

  useEffect(() => {
    if (!store) return
    let cancelled = false
    localSavePending.current = true
    store.save(localPlanner)
      .then(() => { if (!cancelled) setSaveError('') })
      .catch((error) => {
        if (cancelled) return
        setSaveError(error instanceof LocalChangeConflict
          ? tr('다른 탭에서 자료가 바뀌어 이 탭의 변경을 저장하지 못했어요. 필요한 내용을 복사한 뒤 새로고침해 주세요.')
          : tr('이 기기에 할 일·고정 메모·보기 설정을 저장하지 못했어요. 창을 닫기 전에 필요한 내용을 복사해 주세요.'))
      })
      .finally(() => { if (!cancelled) localSavePending.current = false })
    return () => { cancelled = true }
  }, [store, localPlanner])

  const persistTask = async (task: TaskItem, success?: string, method: 'PUT' | 'DELETE' = 'PUT') => {
    if (task.revision === undefined) {
      showToast(tr('내 할 일을 확인할 수 없어요. 새로고침한 뒤 다시 시도해 주세요.'))
      return
    }
    const path = `/api/tasks/${encodeURIComponent(task.id)}`
    const result = method === 'DELETE'
      ? await api<ServerTask>('DELETE', `${path}?revision=${task.revision}`)
      : await api<ServerTask>('PUT', path, toTaskPayload(task))
    if (!result.ok) {
      showToast(result.message)
      if (result.status === 404) {
        setTasks(prev => prev.filter(t => t.id !== task.id))
      } else if (result.status === 409) {
        const board = await api<ServerTaskBoard>('GET', '/api/tasks')
        if (!board.ok || !board.data) return
        const latest = board.data.tasks.find(t => t.id === task.id)
        setTasks(prev => prev.flatMap(t => {
          if (t.id !== task.id) return [t]
          if (!latest) return []
          return [latest.revision >= (t.revision ?? 0) ? toTaskItem(latest) : t]
        }))
      }
      return
    }
    if (method === 'DELETE') {
      setTasks(prev => prev.filter(t => t.id !== task.id))
    } else if (result.data) {
      const saved = toTaskItem(result.data)
      setTasks(prev => prev.map(t => t.id === task.id && t.revision === task.revision ? saved : t))
    }
    if (success) showToast(success)
  }

  const archiveOverdueTask = useEffectEvent((task: TaskItem, archivedAt: number) => {
    void persistTask({ ...task, archivedAt, archiveReason: 'overdue' })
  })
  const overdueArchiveDay = useRef('')
  useEffect(() => {
    if (!tasksReady || !tasksFromServer) return
    if (overdueArchiveDay.current === todayIso) return
    overdueArchiveDay.current = todayIso
    const overdue = overdueForArchive(tasks, todayIso)
    if (overdue.length === 0) return
    const archivedAt = Date.now()
    // 효과 안에서 바로 상태를 바꾸지 않도록 다음 마이크로태스크에 보관 요청을 시작해요.
    void Promise.resolve().then(() => {
      for (const task of overdue) {
        archiveOverdueTask(task, archivedAt)
      }
    })
  }, [tasksReady, tasksFromServer, tasks, todayIso])

  const createTask = async (task: TaskItem) => {
    const result = await api<ServerTask>('POST', '/api/tasks', toTaskPayload(task))
    if (!result.ok || !result.data) {
      showToast(result.message || tr('응답을 확인하지 못했어요. 잠시 후 다시 시도해 주세요.'))
      return false
    }
    const saved = toTaskItem(result.data)
    setTasks((prev) => [...prev, saved])
    showToast(tr('새 할 일을 추가했어요.'))
    return true
  }

  const handleToggleTask = (taskId: string) => {
    const task = tasks.find((t) => t.id === taskId)
    if (!task) return
    if (!task.completed) {
      void persistTask({ ...task, completed: true, archivedAt: Date.now(), archiveReason: 'completed' })
    } else {
      void persistTask({ ...task, completed: false, archivedAt: undefined, archiveReason: undefined })
    }
  }

  const handleToggleStar = (taskId: string) => {
    const task = tasks.find((t) => t.id === taskId)
    if (task) void persistTask({ ...task, starred: !task.starred })
  }

  const handleToggleSubtask = (taskId: string, subtaskId: string) => {
    const task = tasks.find((t) => t.id === taskId)
    if (!task) return
    void persistTask({
      ...task,
      subtasks: task.subtasks.map((st) => (st.id === subtaskId ? { ...st, completed: !st.completed } : st)),
    })
  }

  const handleQuickAddTask = (listId: string, title: string) => {
    const list = taskLists.find((l) => l.id === listId)
    const layer: EnergyLayer =
      list?.color === 'tertiary' ? 'recovery' : list?.color === 'secondary' ? 'collab' : 'focus'
    const spoons = layer === 'recovery' ? -1 : 1.5
    const newTask: TaskItem = {
      id: `task-${newRequestId()}`,
      listId,
      title,
      notes: '',
      dueDate: selectedDate,
      layer,
      spoons,
      completed: false,
      starred: activeListFilter === 'starred',
      subtasks: [],
      createdAt: Date.now(),
    }
    return createTask(newTask)
  }

  const handleSaveTask = (data: Omit<TaskItem, 'id' | 'createdAt'>, existingId?: string) => {
    if (existingId) {
      if (editingTask?.id !== existingId) return
      void persistTask({ ...editingTask, ...data }, tr('할 일을 수정했어요.'))
    } else {
      const newTask: TaskItem = { ...data, id: `task-${newRequestId()}`, createdAt: Date.now() }
      void createTask(newTask)
    }
  }

  const deleteTask = (task: TaskItem) => {
    void persistTask(task, tr('할 일을 지웠어요.'), 'DELETE')
  }

  const handleDeleteTask = (taskId: string) => {
    const task = tasks.find(t => t.id === taskId)
    if (task) deleteTask(task)
  }

  const handleRestoreTask = (shown: TaskItem) => {
    const task = tasks.find((t) => t.id === shown.id) ?? shown
    const completed = task.archiveReason === 'completed' ? false : task.completed
    void persistTask({ ...task, completed, archivedAt: undefined, archiveReason: undefined }, tr('보관함에서 복원했어요.'))
  }

  const handleCreateList = (title: string, color: TaskList['color']) => {
    const newList: TaskList = { id: `list-${newRequestId()}`, title, color }
    setTaskLists((prev) => [...prev, newList])
    void api('POST', '/api/tasks/lists', newList).then((result) => {
      if (!result.ok) {
        setTaskLists((prev) => prev.filter((l) => l.id !== newList.id))
        showToast(result.message)
      }
    })
    showToast(tr('"{0}" 목록을 만들었어요.', title))
  }

  const handleDeleteList = (listId: string) => {
    if (taskLists.length <= 1) return
    const removedList = taskLists.find((l) => l.id === listId)
    const removedTasks = tasks.filter((t) => t.listId === listId)
    setTaskLists((prev) => prev.filter((l) => l.id !== listId))
    setTasks((prev) => prev.filter((t) => t.listId !== listId))
    if (activeListFilter === listId) setActiveListFilter('all')
    void api('DELETE', `/api/tasks/lists/${encodeURIComponent(listId)}`).then((result) => {
      if (!result.ok && result.status !== 404 && removedList) {
        setTaskLists((prev) => [...prev, removedList])
        setTasks((prev) => [...prev, ...removedTasks])
        showToast(result.message)
      }
    })
    showToast(tr('목록을 지웠어요.'))
  }

  // oxlint-disable-next-line react-hooks/exhaustive-deps
  const shownTasks = useMemo(() => tasks.map(showTask), [tasks, language])
  // oxlint-disable-next-line react-hooks/exhaustive-deps
  const shownTaskLists = useMemo(() => taskLists.map(showTaskList), [taskLists, language])
  const taskCompletedCount = useMemo(() => tasks.filter((t) => t.completed).length, [tasks])

  return {
    saveError, localSavePending,
    taskLists, tasks, seenTaskDeadlines, setSeenTaskDeadlines,
    pendingTaskUpload, tasksReady, missingTaskStore,
    activeListFilter, setActiveListFilter,
    shownTasks, shownTaskLists, taskCompletedCount,
    persistTask, createTask, handleToggleTask, handleToggleStar, handleToggleSubtask,
    handleQuickAddTask, handleSaveTask, deleteTask, handleDeleteTask, handleRestoreTask,
    handleCreateList, handleDeleteList,
  }
}
