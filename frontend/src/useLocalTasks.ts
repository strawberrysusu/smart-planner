import { useEffect, useEffectEvent, useMemo, useRef, useState } from 'react'
import { api, getCurrentUserId } from './api'
import { tr } from './i18n'
import { type LocalPlanner, type PlannerStore } from './plannerStorage'
import { useMemoAutosave } from './useMemoAutosave'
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
import { overdueForArchive, unarchived } from './ui/utils/taskArchive'

type TaskPreferences = {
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
  recentLabelIds: string[] | undefined
  panelOpen: boolean
  showToast: (message: string) => void
}

export function useLocalTasks({
  meId, initial, store, onlineRetryKey, todayIso, selectedDate, language, editingTask, preferences,
  recentLabelIds, panelOpen, showToast,
}: Options) {
  const [taskLists, setTaskLists] = useState<TaskList[]>([])
  const [tasks, setTasks] = useState<TaskItem[]>([])
  const [seenTaskDeadlines, setSeenTaskDeadlines] = useState<string[]>(initial.seenTaskDeadlines ?? [])
  const [pendingTaskUpload, setPendingTaskUpload] = useState(!!initial.pendingTaskUpload)
  const [tasksReady, setTasksReady] = useState(false)
  const [tasksFromServer, setTasksFromServer] = useState(false)
  const [activeListFilter, setActiveListFilter] = useState<'all' | 'starred' | string>('all')
  const missingTaskStore = !store && (!tasksFromServer || taskLists.length === 0)

  const {
    walkAdded, dailyCapacity, showHolidays, isDark, hideDDay, hideCalendarList,
  } = preferences
  const localPlanner = useMemo(() => ({
    tasks: tasksReady ? tasks : initial.tasks,
    taskLists: tasksReady ? taskLists : initial.taskLists,
    ...(pendingTaskUpload && { pendingTaskUpload }),
    recentLabelIds,
    ...(seenTaskDeadlines.length && { seenTaskDeadlines }),
    walkAdded, dailyCapacity, showHolidays, isDark, hideDDay,
    ...(hideCalendarList && { hideCalendarList }),
  }), [initial, tasksReady, taskLists, tasks, pendingTaskUpload, seenTaskDeadlines, recentLabelIds,
    walkAdded, dailyCapacity, showHolidays, isDark, hideDDay, hideCalendarList])

  const { pinnedMemo, memoStatus, onSavePinnedMemo, onRetryMemo, save, saveFailure, localSavePending } =
    useMemoAutosave(store, localPlanner, panelOpen)
  const saveError = saveFailure === 'conflict'
    ? tr('다른 탭에서 자료가 바뀌어 이 탭의 변경을 저장하지 못했어요. 필요한 내용을 복사한 뒤 새로고침해 주세요.')
    : saveFailure ? tr('이 기기에 할 일·고정 메모·보기 설정을 저장하지 못했어요. 창을 닫기 전에 필요한 내용을 복사해 주세요.') : ''

  // 다시 연결해 불러올 때는 처음 연 저장본(initial)이 아니라 지금 상태를 기준으로 삼는다.
  const latest = useEffectEvent(() => ({
    ready: tasksReady, fromServer: tasksFromServer, pending: pendingTaskUpload,
    tasks: localPlanner.tasks, taskLists: localPlanner.taskLists,
  }))

  const prepareUpload = useEffectEvent(async () => {
    setPendingTaskUpload(true)
    // 첫 POST 전에 복구 상태부터 저장해야 목록만 올라간 채 탭이 닫혀도 이어서 보낼 수 있다.
    return save({ ...localPlanner, pendingTaskUpload: true })
  })

  useEffect(() => {
    let cancelled = false
    const active = () => !cancelled && getCurrentUserId() === meId
    const post = async (path: string, body: unknown) =>
      active() ? api<unknown>('POST', path, body) : { ok: false }
    const getBoard = () => api<ServerTaskBoard>('GET', '/api/tasks')
    function restoreBackup() {
      // 이미 화면에 자료가 있으면 그대로 둔다. 처음 저장본으로 되돌리면 그 뒤의 변경을 덮는다.
      if (latest().ready) return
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
      const current = latest()
      const serverEmpty = board.lists.length === 0 && board.tasks.length === 0
      if (store && !current.fromServer && (serverEmpty || current.pending)) {
        const listIds = new Set(board.lists.map(list => list.id))
        const taskIds = new Set(board.tasks.map(task => task.id))
        const lists = current.taskLists.filter(list => !listIds.has(list.id))
        const items = current.tasks.filter(task => !taskIds.has(task.id))
        if (lists.length || items.length) {
          if (!await prepareUpload()) {
            if (!cancelled) restoreBackup()
            return
          }
          if (!active()) return
          const migrated = await uploadLegacyBoard(lists, items, post, getBoard)
          if (!active()) return
          if (!migrated || !includesBoard(migrated, current)) return restoreBackup()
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

  // 성공하면 서버가 돌려준 새 상태를, 실패했거나 지웠으면 null을 돌려준다.
  const sendTask = async (task: TaskItem, success?: string, method: 'PUT' | 'DELETE' = 'PUT') => {
    if (task.revision === undefined) {
      showToast(tr('내 할 일을 확인할 수 없어요. 새로고침한 뒤 다시 시도해 주세요.'))
      return null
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
        if (!board.ok || !board.data) return null
        const latest = board.data.tasks.find(t => t.id === task.id)
        setTasks(prev => prev.flatMap(t => {
          if (t.id !== task.id) return [t]
          if (!latest) return []
          return [latest.revision >= (t.revision ?? 0) ? toTaskItem(latest) : t]
        }))
      }
      return null
    }
    let saved: TaskItem | null = null
    if (method === 'DELETE') {
      setTasks(prev => prev.filter(t => t.id !== task.id))
    } else if (result.data) {
      const next = toTaskItem(result.data)
      saved = next
      setTasks(prev => prev.map(t => t.id === task.id && t.revision === task.revision ? next : t))
    }
    if (success) showToast(success)
    return saved
  }

  // 같은 할 일의 요청은 차례로 보낸다. 앞 응답의 버전 위에 이번 변경만 얹어 서로 덮거나 409가 나지 않게 한다.
  // 앞 요청이 실패하면 뒤의 것은 버린다. 화면이 바뀐 상태에서 이어 보내지 않는다.
  const taskQueue = useRef(new Map<string, Promise<TaskItem | null>>())
  const changeTask = (
    task: TaskItem, patch: (base: TaskItem) => TaskItem, success?: string, method: 'PUT' | 'DELETE' = 'PUT',
  ) => {
    const send = (base: TaskItem) => sendTask(patch(base), success, method)
    const earlier = taskQueue.current.get(task.id)
    const next = earlier
      ? earlier.then(saved => saved && getCurrentUserId() === meId ? send(saved) : null)
      : send(task)
    taskQueue.current.set(task.id, next)
    void next.then(() => {
      if (taskQueue.current.get(task.id) === next) taskQueue.current.delete(task.id)
    })
  }

  const archiveOverdueTask = useEffectEvent((task: TaskItem, archivedAt: number) => {
    changeTask(task, base => ({ ...base, archivedAt, archiveReason: 'overdue' }))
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

  // 아직 생성 응답을 받지 못한 목록. 그 목록에 할 일을 넣거나 지우는 요청은 응답 뒤에 보낸다.
  const creatingLists = useRef(new Map<string, Promise<boolean>>())

  const createTask = async (task: TaskItem) => {
    const creating = creatingLists.current.get(task.listId)
    if (creating && (!await creating || getCurrentUserId() !== meId)) return false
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
      const archivedAt = Date.now()
      changeTask(task, base => ({ ...base, completed: true, archivedAt, archiveReason: 'completed' }))
    } else {
      changeTask(task, base => unarchived(base, false, todayIso))
    }
  }

  const handleToggleStar = (taskId: string) => {
    const task = tasks.find((t) => t.id === taskId)
    if (!task) return
    const starred = !task.starred
    changeTask(task, base => ({ ...base, starred }))
  }

  const handleToggleSubtask = (taskId: string, subtaskId: string) => {
    const task = tasks.find((t) => t.id === taskId)
    const target = task?.subtasks.find((st) => st.id === subtaskId)
    if (!task || !target) return
    const completed = !target.completed
    changeTask(task, base => ({
      ...base,
      subtasks: base.subtasks.map((st) => (st.id === subtaskId ? { ...st, completed } : st)),
    }))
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
      // 편집 창의 저장은 창을 연 시점의 버전으로 보낸다. 그 사이 바뀌었으면 서버가 409로 막는다.
      const next = { ...editingTask, ...data }
      // 마감일을 새로 정하면 다시 자동 보관 대상이 된다.
      if (next.archiveReason === 'restored' && next.dueDate !== editingTask.dueDate) next.archiveReason = undefined
      void sendTask(next, tr('할 일을 수정했어요.'))
    } else {
      const newTask: TaskItem = { ...data, id: `task-${newRequestId()}`, createdAt: Date.now() }
      void createTask(newTask)
    }
  }

  const deleteTask = (task: TaskItem) => {
    changeTask(task, base => base, tr('할 일을 지웠어요.'), 'DELETE')
  }

  const handleDeleteTask = (taskId: string) => {
    const task = tasks.find(t => t.id === taskId)
    if (task) deleteTask(task)
  }

  const handleRestoreTask = (shown: TaskItem) => {
    const task = tasks.find((t) => t.id === shown.id) ?? shown
    changeTask(task, base => unarchived(base, base.archiveReason === 'completed' ? false : base.completed, todayIso),
      tr('보관함에서 복원했어요.'))
  }

  const handleCreateList = (title: string, color: TaskList['color']) => {
    const newList: TaskList = { id: `list-${newRequestId()}`, title, color }
    setTaskLists((prev) => [...prev, newList])
    creatingLists.current.set(newList.id, api('POST', '/api/tasks/lists', newList).then((result) => {
      creatingLists.current.delete(newList.id)
      if (!result.ok) {
        setTaskLists((prev) => prev.filter((l) => l.id !== newList.id))
        showToast(result.message)
      }
      return result.ok
    }))
    showToast(tr('"{0}" 목록을 만들었어요.', title))
  }

  const handleDeleteList = (listId: string) => {
    if (taskLists.length <= 1) return
    const removedList = taskLists.find((l) => l.id === listId)
    const removedTasks = tasks.filter((t) => t.listId === listId)
    setTaskLists((prev) => prev.filter((l) => l.id !== listId))
    setTasks((prev) => prev.filter((t) => t.listId !== listId))
    if (activeListFilter === listId) setActiveListFilter('all')
    const send = () => api('DELETE', `/api/tasks/lists/${encodeURIComponent(listId)}`).then((result) => {
      if (!result.ok && result.status !== 404 && removedList) {
        setTaskLists((prev) => [...prev, removedList])
        setTasks((prev) => [...prev, ...removedTasks])
        showToast(result.message)
      }
    })
    const creating = creatingLists.current.get(listId)
    void (creating ? creating.then(ok => ok && getCurrentUserId() === meId ? send() : undefined) : send())
    showToast(tr('목록을 지웠어요.'))
  }

  // oxlint-disable-next-line react-hooks/exhaustive-deps
  const shownTasks = useMemo(() => tasks.map(showTask), [tasks, language])
  // oxlint-disable-next-line react-hooks/exhaustive-deps
  const shownTaskLists = useMemo(() => taskLists.map(showTaskList), [taskLists, language])
  const taskCompletedCount = useMemo(() => tasks.filter((t) => t.completed).length, [tasks])

  return {
    saveError, saveFailure, localSavePending,
    pinnedMemo, memoStatus, onSavePinnedMemo, onRetryMemo,
    taskLists, tasks, seenTaskDeadlines, setSeenTaskDeadlines,
    pendingTaskUpload, tasksReady, missingTaskStore,
    activeListFilter, setActiveListFilter,
    shownTasks, shownTaskLists, taskCompletedCount,
    createTask, handleToggleTask, handleToggleStar, handleToggleSubtask,
    handleQuickAddTask, handleSaveTask, deleteTask, handleDeleteTask, handleRestoreTask,
    handleCreateList, handleDeleteList,
  }
}
