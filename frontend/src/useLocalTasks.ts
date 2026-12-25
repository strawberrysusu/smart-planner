import { useEffect, useEffectEvent, useMemo, useRef, useState } from 'react'
import { api, getCurrentUserId, isStale } from './api'
import { tr } from './i18n'
import { type LocalPlanner, type PlannerStore } from './plannerStorage'
import { useMemoAutosave } from './useMemoAutosave'
import { recoveryMissionsFrom, type RecoveryMissionOption } from './recoveryMissions'
import { newRequestId, pendingRequest, type PendingRequest } from './requestIds'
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
import type { TaskSort } from './ui/utils/taskSort'

function sameContent(a: TaskItem, b: TaskItem) {
  const content = (task: TaskItem) => JSON.stringify({ ...toTaskPayload(task), revision: undefined, createdAt: undefined })
  return content(a) === content(b)
}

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
  reloadKey?: number
  todayIso: string
  language: SettingsLanguage
  editingTask: TaskItem | null
  preferences: TaskPreferences
  recentLabelIds: string[] | undefined
  panelOpen: boolean
  showToast: (message: string) => void
}

export function useLocalTasks({
  meId, initial, store, onlineRetryKey, reloadKey, todayIso, language, editingTask, preferences,
  recentLabelIds, panelOpen, showToast,
}: Options) {
  const [taskLists, setTaskLists] = useState<TaskList[]>([])
  const [tasks, setTasks] = useState<TaskItem[]>([])
  const [recoveryMissions, setRecoveryMissions] = useState<RecoveryMissionOption[]>(() => recoveryMissionsFrom(initial.recoveryMissions))
  const [seenTaskDeadlines, setSeenTaskDeadlines] = useState<string[]>(initial.seenTaskDeadlines ?? [])
  const [pendingTaskUpload, setPendingTaskUpload] = useState(!!initial.pendingTaskUpload)
  const [tasksReady, setTasksReady] = useState(false)
  const [tasksFromServer, setTasksFromServer] = useState(false)
  const [activeListFilter, setActiveListFilter] = useState<'all' | 'starred' | string>('all')
  // 할 일 화면을 나갔다 와도 정렬과 완료 숨기기가 남도록 여기에 둔다.
  const [taskOrders, setTaskOrders] = useState<Record<string, TaskSort>>({})
  const [hideCompleted, setHideCompleted] = useState(false)
  const missingTaskStore = !store && (!tasksFromServer || taskLists.length === 0)

  const {
    walkAdded, dailyCapacity, showHolidays, isDark, hideDDay, hideCalendarList,
  } = preferences
  const localPlanner = useMemo(() => ({
    tasks: tasksReady ? tasks : initial.tasks,
    taskLists: tasksReady ? taskLists : initial.taskLists,
    ...(recoveryMissions.length > 0 && { recoveryMissions }),
    ...(pendingTaskUpload && { pendingTaskUpload }),
    recentLabelIds,
    ...(seenTaskDeadlines.length && { seenTaskDeadlines }),
    walkAdded, dailyCapacity, showHolidays, isDark, hideDDay,
    ...(hideCalendarList && { hideCalendarList }),
  }), [initial, tasksReady, taskLists, tasks, recoveryMissions, pendingTaskUpload, seenTaskDeadlines, recentLabelIds,
    walkAdded, dailyCapacity, showHolidays, isDark, hideDDay, hideCalendarList])

  const { pinnedMemo, memoStatus, onSavePinnedMemo, onRetryMemo, save, saveFailure, localSavePending } =
    useMemoAutosave(store, localPlanner, panelOpen)
  const saveError = saveFailure === 'conflict'
    ? tr('다른 탭에서 자료가 바뀌어 이 탭의 변경을 저장하지 못했어요. 필요한 내용을 복사한 뒤 새로고침해 주세요.')
    : saveFailure ? tr('이 기기에 할 일·고정 메모·보기 설정을 저장하지 못했어요. 창을 닫기 전에 필요한 내용을 복사해 주세요.') : ''

  const latest = useEffectEvent(() => ({
    ready: tasksReady, fromServer: tasksFromServer, pending: pendingTaskUpload,
    tasks: localPlanner.tasks, taskLists: localPlanner.taskLists,
  }))

  const prepareUpload = useEffectEvent(async () => {
    setPendingTaskUpload(true)
    // 목록만 전송하고 탭이 닫혀도 이전을 재개할 수 있도록 첫 POST 전에 저장한다.
    return save({ ...localPlanner, pendingTaskUpload: true })
  })

  // 재연결 조회 중 반영된 변경을 늦게 도착한 응답이 덮지 않게 한다.
  const boardVersion = useRef(0)
  // 삭제가 확정된 목록은 뒤늦게 도착한 생성·이동 응답으로 다시 채우지 않는다.
  const removedLists = useRef(new Set<string>())
  const [conflictKey, setConflictKey] = useState(0)
  useEffect(() => {
    const version = boardVersion.current
    let cancelled = false
    const active = () => !cancelled && getCurrentUserId() === meId
    const post = async (path: string, body: unknown) =>
      active() ? api<unknown>('POST', path, body) : { ok: false }
    const getBoard = () => api<ServerTaskBoard>('GET', '/api/tasks')
    function restoreBackup() {
      // 재연결 실패 시 처음 읽은 저장본으로 돌아가면 이후 변경을 잃는다.
      if (latest().ready) return
      setTaskLists(store ? initial.taskLists : [])
      setTasks(store ? initial.tasks : [])
      setTasksFromServer(false)
      setTasksReady(true)
    }
    async function load() {
      const result = await getBoard()
      if (cancelled || version !== boardVersion.current) return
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
          if (version !== boardVersion.current || !migrated || !includesBoard(migrated, current)) return restoreBackup()
          board = migrated
        }
        setPendingTaskUpload(false)
      }
      for (const list of board.lists) removedLists.current.delete(list.id)
      setTaskLists(board.lists.map(toTaskList))
      setTasks(board.tasks.map(toTaskItem))
      setTasksFromServer(true)
      setTasksReady(true)
    }
    void load()
    return () => { cancelled = true }
  }, [meId, initial, store, onlineRetryKey, reloadKey, conflictKey])

  // 화면에는 새 목록이 먼저 보이므로 서버가 생성을 확인할 때까지 후속 요청을 보류한다.
  const creatingLists = useRef(new Map<string, Promise<boolean>>())

  // 이 탭에서 연속으로 저장한 범위만 최신 revision으로 보정한다. 다른 탭의 변경은 서버가 409로 감지해야 한다.
  const ownSaves = useRef(new Map<string, { from: number; latest: TaskItem }>())
  const newest = (task: TaskItem) => {
    const own = ownSaves.current.get(task.id)
    const revision = task.revision ?? -1
    return own && revision >= own.from && revision < (own.latest.revision ?? -1) ? own.latest : task
  }

  // 응답을 받지 못한 저장은 서버에 반영됐을 수 있다. 다시 저장할 때 내 변경을 다른 기기의 변경으로 오해하지 않게 한다.
  const unanswered = useRef(new Map<string, { sent: TaskItem; base: TaskItem; editing: boolean }>())
  // 편집 창을 연 뒤 다른 곳에서 바뀌거나 지워져 저장하지 않은 할 일
  const outdated = useRef(new Map<string, 'changed' | 'deleted'>())

  const sendTask = async (
    task: TaskItem, base: TaskItem, resend: (latest: TaskItem) => Promise<TaskItem | null>,
    success?: string, method: 'PUT' | 'DELETE' = 'PUT', editing = false,
  ): Promise<TaskItem | null> => {
    outdated.current.delete(task.id)
    if (task.revision === undefined) {
      showToast(tr('내 할 일을 확인할 수 없어요. 새로고침한 뒤 다시 시도해 주세요.'))
      return null
    }
    const path = `/api/tasks/${encodeURIComponent(task.id)}`
    const result = method === 'DELETE'
      ? await api<ServerTask>('DELETE', `${path}?revision=${task.revision}`)
      : await api<ServerTask>('PUT', path, toTaskPayload(task))
    if (!result.ok) {
      if (method === 'PUT' && (result.status === 0 || result.status >= 500)) {
        unanswered.current.set(task.id, { sent: task, base, editing })
      }
      const board = isStale(result, [409]) ? await api<ServerTaskBoard>('GET', '/api/tasks') : null
      const latest = board?.data?.tasks.find(t => t.id === task.id)
      const mine = unanswered.current.get(task.id)
      if (latest && mine && latest.revision === (mine.sent.revision ?? 0) + 1 && sameContent(toTaskItem(latest), mine.sent)) {
        const arrived = toTaskItem(latest)
        // 창에서 보낸 저장을 창에서 다시 할 때는 그 저장을 하기 전 내용에 얹는다. 되돌리거나 버린 변경이 남지 않게 한다.
        const undo = editing && mine.editing && board?.data?.lists.some(l => l.id === mine.base.listId)
        const current = undo ? { ...mine.base, revision: arrived.revision } : arrived
        unanswered.current.delete(task.id)
        ownSaves.current.set(task.id, { from: mine.sent.revision ?? 0, latest: current })
        boardVersion.current++
        setTasks(prev => prev.map(t => t.id === task.id && (t.revision ?? 0) < latest.revision ? current : t))
        return resend(current)
      }
      if (result.status === 404 || (board?.ok && !latest)) outdated.current.set(task.id, 'deleted')
      else if (latest && latest.revision !== task.revision) outdated.current.set(task.id, 'changed')
      // 편집 창은 어떻게 할지를 창 안에서 알린다.
      if (!editing || !outdated.current.has(task.id)) showToast(result.message)
      if (result.status === 404) {
        boardVersion.current++
        setTasks(prev => prev.filter(t => t.id !== task.id))
      } else if (board?.ok && board.data) {
        const { lists } = board.data
        boardVersion.current++
        // 다른 기기에서 만든 목록으로 옮겨진 할 일이 화면에서 사라지지 않게 목록도 함께 맞춘다.
        setTaskLists(prev => [
          ...prev.map(list => {
            const fresh = lists.find(l => l.id === list.id)
            return fresh ? toTaskList(fresh) : list
          }),
          ...lists.filter(l => !removedLists.current.has(l.id) && !prev.some(list => list.id === l.id)).map(toTaskList),
        ])
        setTasks(prev => prev.flatMap(t => {
          if (t.id !== task.id) return [t]
          if (!latest) return []
          return [latest.revision >= (t.revision ?? 0) ? toTaskItem(latest) : t]
        }))
      }
      return null
    }
    boardVersion.current++
    unanswered.current.delete(task.id)
    let saved: TaskItem | null = null
    if (method === 'DELETE') {
      setTasks(prev => prev.filter(t => t.id !== task.id))
    } else if (result.data) {
      const next = toTaskItem(result.data)
      if (removedLists.current.has(next.listId)) {
        setTasks(prev => prev.filter(t => t.id !== next.id || (t.revision ?? 0) > (next.revision ?? 0)))
        return null
      }
      saved = next
      const own = ownSaves.current.get(task.id)
      ownSaves.current.set(task.id, {
        from: own && own.latest.revision === task.revision ? own.from : task.revision, latest: next,
      })
      // 다른 목록으로 이미 옮긴 할 일은 출발 목록 삭제 때 화면에서만 빠졌을 수 있다.
      const movedOut = removedLists.current.has(base.listId)
      setTasks(prev => movedOut && !prev.some(t => t.id === task.id)
        ? [...prev, next]
        : prev.map(t => t.id === task.id && t.revision === task.revision ? next : t))
    }
    if (success) showToast(success)
    return saved
  }

  // 앞선 저장에 실패하면 대기 중인 변경도 중단한다. 편집 창에서 직접 저장한 변경만 예외다.
  const taskQueue = useRef(new Map<string, Promise<TaskItem | null>>())
  const changeTask = (
    task: TaskItem, patch: (base: TaskItem) => TaskItem | null, success?: string,
    method: 'PUT' | 'DELETE' = 'PUT', keepAfterFailure = false,
  ) => {
    const send = (base: TaskItem): Promise<TaskItem | null> => {
      const changed = patch(base)
      if (!changed) return Promise.resolve(base)
      const request = () => sendTask(changed, base, send, success, method, keepAfterFailure)
      const creating = creatingLists.current.get(changed.listId)
      return creating
        ? creating.then(ok => ok && getCurrentUserId() === meId ? request() : null)
        : request()
    }
    const earlier = taskQueue.current.get(task.id)
    const next = earlier
      ? earlier.then(saved => {
        if (getCurrentUserId() !== meId) return null
        return saved || keepAfterFailure ? send(newest(task)) : null
      })
      : send(newest(task))
    taskQueue.current.set(task.id, next)
    void next.then(() => {
      if (taskQueue.current.get(task.id) === next) taskQueue.current.delete(task.id)
    })
    return next
  }

  const archiveOverdue = useEffectEvent(async (overdue: TaskItem[], archivedAt: number) => {
    // 대기 중 완료된 할 일을 ‘마감 지남’으로 덮지 않도록 다시 확인한다.
    const results = await Promise.all(overdue.map(task => changeTask(task, base => overdueForArchive([base], todayIso).length
      ? { ...base, archivedAt, archiveReason: 'overdue' } : null)))
    const moved = results.filter(task => task?.archivedAt === archivedAt).length
    if (moved > 0 && getCurrentUserId() === meId) showToast(tr('마감이 지난 할 일 {0}개를 보관함으로 옮겼어요.', moved))
  })
  const overdueArchiveDay = useRef('')
  useEffect(() => {
    if (!tasksReady || !tasksFromServer) return
    if (overdueArchiveDay.current === todayIso) return
    overdueArchiveDay.current = todayIso
    const overdue = overdueForArchive(tasks, todayIso)
    if (overdue.length === 0) return
    const archivedAt = Date.now()
    // 효과 안에서 동기적으로 상태를 바꾸지 않도록 보관 요청을 한 차례 미룬다.
    void Promise.resolve().then(() => archiveOverdue(overdue, archivedAt))
  }, [tasksReady, tasksFromServer, tasks, todayIso])

  const createTask = async (task: TaskItem) => {
    const creating = creatingLists.current.get(task.listId)
    if (creating && (!await creating || getCurrentUserId() !== meId)) return false
    const result = await api<ServerTask>('POST', '/api/tasks', toTaskPayload(task))
    if (!result.ok || !result.data) {
      showToast(result.message || tr('응답을 확인하지 못했어요. 잠시 후 다시 시도해 주세요.'))
      return false
    }
    boardVersion.current++
    const saved = toTaskItem(result.data)
    if (removedLists.current.has(saved.listId)) return false
    setTasks(prev => prev.some(t => t.id === saved.id) ? prev : [...prev, saved])
    showToast(tr('새 할 일을 추가했어요.'))
    return true
  }

  // 응답만 잃은 저장을 다시 보내도 할 일이 두 개 생기지 않도록 같은 내용에는 같은 ID를 쓴다.
  const createAttempt = useRef<PendingRequest<unknown> | null>(null)
  const createOnce = async (data: Omit<TaskItem, 'id' | 'createdAt'>) => {
    const attempt = pendingRequest(createAttempt.current, data)
    createAttempt.current = attempt
    const created = await createTask({ ...data, id: `task-${attempt.requestId}`, createdAt: Date.now() })
    if (created && createAttempt.current === attempt) createAttempt.current = null
    return created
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
    return createOnce({
      listId,
      title,
      notes: '',
      layer,
      spoons,
      completed: false,
      starred: activeListFilter === 'starred',
      subtasks: [],
    })
  }

  // 실패로 보인 저장도 서버에는 반영됐을 수 있어, 한 번 보낸 칸은 원래 값으로 되돌려도 다시 보낸다.
  const sentFields = useRef<{ task: TaskItem | null; fields: Set<string> }>({ task: null, fields: new Set() })
  // 다른 기기에서 먼저 바꾼 할 일은 덮어쓰지 않는다. 공유 목록으로 옮겨졌다면 새 제목이 팀에 보일 수도 있다.
  const handleSaveTask = async (data: Omit<TaskItem, 'id' | 'createdAt'>, existingId?: string): Promise<boolean | string> => {
    if (existingId) {
      if (editingTask?.id !== existingId) return false
      // 창을 연 뒤 바뀐 별표·완료 상태를 되돌리지 않도록 수정한 필드만 합친다.
      const before: Partial<TaskItem> = editingTask
      if (sentFields.current.task !== editingTask) sentFields.current = { task: editingTask, fields: new Set() }
      const { fields } = sentFields.current
      for (const [field, value] of Object.entries(data)) {
        if (JSON.stringify(value) !== JSON.stringify(before[field as keyof TaskItem])) fields.add(field)
      }
      for (const step of data.subtasks) {
        if (editingTask.subtasks.find(s => s.id === step.id)?.completed !== step.completed) fields.add('step:' + step.id)
      }
      const edited: Partial<TaskItem> = Object.fromEntries(Object.entries(data).filter(([field]) => fields.has(field)))
      // 창에는 번역된 예시 문구가 보인다. 고치지 않은 글까지 번역문으로 저장하지 않게 저장된 원문에서 시작한다.
      const stored = tasks.find(t => t.id === existingId && t.revision === editingTask.revision) ?? editingTask
      const saved = await changeTask(stored, base => {
        const next = { ...base, ...edited }
        // 목록에서 체크한 응답이 늦거나 끊기면 창에는 그 체크가 안 보인다. 창에서 바꾸지 않은 체크는 최신 값을 따른다.
        next.subtasks = next.subtasks.map(step => {
          const latest = base.subtasks.find(s => s.id === step.id)
          return latest ? { ...latest, completed: fields.has('step:' + step.id) ? step.completed : latest.completed } : step
        })
        // 마감일을 새로 정하면 다시 자동 보관 대상이 된다.
        if (next.archiveReason === 'restored' && 'dueDate' in edited) next.archiveReason = undefined
        // 마감이 지나 보관한 할 일은 마감을 미루거나 없애면 보관함에서 꺼낸다.
        if (next.archiveReason === 'overdue' && 'dueDate' in edited) {
          const active = unarchived(next, next.completed, todayIso)
          if (!active.archiveReason) return active
        }
        return next
      }, tr('할 일을 수정했어요.'), 'PUT', true)
      if (saved) return true
      const reason = outdated.current.get(existingId)
      return reason === 'changed'
        ? tr('다른 기기나 탭에서 이 할 일을 먼저 바꿔서 저장하지 않았어요. 쓴 글을 복사해 두고 창을 닫은 뒤, 할 일을 다시 열어 주세요.')
        : reason === 'deleted'
          ? tr('다른 기기나 탭에서 이 할 일을 지워서 저장하지 못했어요. 필요한 글은 복사해 두고 창을 닫아 주세요.')
          : false
    }
    return createOnce(data)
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
    changeTask(task, base => unarchived(base, false, todayIso), tr('보관함에서 복원했어요.'))
  }

  const handleCreateList = (title: string, color: TaskList['color']) => {
    const newList: TaskList = { id: `list-${newRequestId()}`, title, color }
    boardVersion.current++
    setTaskLists((prev) => [...prev, newList])
    creatingLists.current.set(newList.id, api('POST', '/api/tasks/lists', newList).then((result) => {
      boardVersion.current++
      creatingLists.current.delete(newList.id)
      if (result.ok) setTaskLists(prev => prev.some(l => l.id === newList.id) ? prev : [...prev, newList])
      if (!result.ok) {
        setTaskLists((prev) => prev.filter((l) => l.id !== newList.id))
        showToast(result.message)
      }
      return result.ok
    }))
    showToast(tr('"{0}" 목록을 만들었어요.', title))
  }

  // 여러 팀을 잇달아 고르면 보낸 순서대로 저장하고, 화면은 마지막 응답만 따른다.
  const sharing = useRef(new Map<string, { turn: number; saved: Pick<TaskList, 'shared' | 'teamIds'>; last?: Promise<void> }>())
  const handleToggleListShared = (listId: string, shared: boolean, teamIds?: number[], many = false) => {
    const list = taskLists.find((item) => item.id === listId)
    if (!list || (teamIds ? (list.teamIds ?? []).join() === teamIds.join() : Boolean(list.shared) === shared)) return
    const job = sharing.current.get(listId) ?? { turn: 0, saved: { shared: Boolean(list.shared), teamIds: list.teamIds } }
    const turn = ++job.turn
    sharing.current.set(listId, job)
    const show = (share: Pick<TaskList, 'shared' | 'teamIds'>) =>
      setTaskLists((prev) => prev.map((item) => (item.id === listId ? { ...item, ...share } : item)))
    show({ shared, teamIds })
    const settle = () => {
      if (turn !== job.turn) return
      show(job.saved)
      sharing.current.delete(listId)
    }
    const send = async () => {
      const result = await api<{ id: string; shared?: boolean; teamIds?: number[] }>(
        'PUT', `/api/tasks/lists/${encodeURIComponent(listId)}/share`, { shared, ...(teamIds && { teamIds }) },
      )
      if (!result.ok) {
        settle()
        showToast(result.message)
        return
      }
      boardVersion.current++
      job.saved = { shared: result.data?.shared ?? shared, teamIds: result.data?.teamIds ?? teamIds }
      settle()
      showToast(!shared ? tr('목록 공유를 껐어요.')
        : many ? tr('목록을 고른 팀에 보여 줘요.') : tr('목록 공유를 켰어요. 팀에 속해 있으면 팀원에게 보여요.'))
    }
    const creating = creatingLists.current.get(listId)
    const begin = () => creating ? creating.then((ok) => {
      if (!ok || getCurrentUserId() !== meId) {
        settle()
        return undefined
      }
      return send()
    }) : send()
    job.last = job.last ? job.last.then(begin) : begin()
  }

  // shown은 지우기 전에 물어본 창이 보여 준 할 일 수다. 서버의 수와 다르면 지우지 않는다.
  const handleDeleteList = (listId: string, shown = tasks.filter(t => t.listId === listId).length) => {
    if (taskLists.length <= 1) return
    // 목록 삭제 실패 시 대기 중인 할 일 변경까지 되돌리지 않도록 응답을 기다린다.
    const send = async () => {
      const result = await api('DELETE', `/api/tasks/lists/${encodeURIComponent(listId)}?taskCount=${shown}`)
      if (!result.ok && result.status !== 404) {
        showToast(result.message)
        if (isStale(result, [409])) setConflictKey(n => n + 1)
        return
      }
      boardVersion.current++
      removedLists.current.add(listId)
      setTaskLists(prev => prev.filter(l => l.id !== listId))
      setTasks(prev => prev.filter(t => t.listId !== listId))
      setActiveListFilter(prev => prev === listId ? 'all' : prev)
      showToast(tr('목록을 지웠어요.'))
    }
    const creating = creatingLists.current.get(listId)
    void (creating ? creating.then(ok => ok && getCurrentUserId() === meId ? send() : undefined) : send())
  }

  // oxlint-disable-next-line react-hooks/exhaustive-deps
  const shownTasks = useMemo(() => tasks.map(showTask), [tasks, language])
  // oxlint-disable-next-line react-hooks/exhaustive-deps
  const shownTaskLists = useMemo(() => taskLists.map(showTaskList), [taskLists, language])
  const taskCompletedCount = useMemo(() => tasks.filter((t) => t.completed).length, [tasks])

  return {
    saveError, saveFailure, localSavePending,
    pinnedMemo, memoStatus, onSavePinnedMemo, onRetryMemo,
    taskLists, tasks, recoveryMissions, setRecoveryMissions, seenTaskDeadlines, setSeenTaskDeadlines,
    pendingTaskUpload, tasksReady, missingTaskStore,
    activeListFilter, setActiveListFilter,
    taskOrders, setTaskOrders, hideCompleted, setHideCompleted,
    shownTasks, shownTaskLists, taskCompletedCount,
    createTask, handleToggleTask, handleToggleStar, handleToggleSubtask,
    handleQuickAddTask, handleSaveTask, deleteTask, handleDeleteTask, handleRestoreTask,
    handleCreateList, handleDeleteList, handleToggleListShared,
  }
}
