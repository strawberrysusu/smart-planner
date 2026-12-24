import type { EnergyLayer, TaskItem, TaskList } from '../types/calendar.ts'

export type ServerTaskList = {
  id: string
  title: string
  color: string
  shared?: boolean
  teamIds?: number[]
}

export type ServerTask = {
  revision: number
  id: string
  listId: string
  title: string
  notes: string
  dueDate: string | null
  dueTime?: string | null
  starredAt?: number | null
  layer: string
  spoons: number
  completed: boolean
  starred: boolean
  subtasks: { id: string; title: string; completed: boolean }[]
  createdAt: number
  archivedAt?: number | null
  archiveReason?: string | null
}

export type ServerTaskBoard = {
  lists: ServerTaskList[]
  tasks: ServerTask[]
}

export const LEGACY_TASKS_KEY = 'pentask_tasks_v7'
export const LEGACY_LISTS_KEY = 'pentask_task_lists_v6'
export const LEGACY_TASK_OWNER_KEY = 'pentask_tasks_owner_v1'

const LAYERS: EnergyLayer[] = ['focus', 'collab', 'recovery']
const COLORS: TaskList['color'][] = ['primary', 'secondary', 'tertiary']

function colorOf(color: string): TaskList['color'] {
  return COLORS.includes(color as TaskList['color']) ? (color as TaskList['color']) : 'primary'
}

function layerOf(layer: string): EnergyLayer {
  return LAYERS.includes(layer as EnergyLayer) ? (layer as EnergyLayer) : 'focus'
}

export function toTaskList(list: ServerTaskList): TaskList {
  return {
    id: list.id,
    title: list.title,
    color: colorOf(list.color),
    ...(list.shared === true ? { shared: true } : {}),
    ...(list.shared === true && list.teamIds?.length ? { teamIds: list.teamIds } : {}),
  }
}

export function toTaskItem(task: ServerTask): TaskItem {
  return {
    id: task.id,
    revision: task.revision,
    listId: task.listId,
    title: task.title,
    notes: task.notes ?? '',
    dueDate: task.dueDate ?? undefined,
    ...(task.dueTime && { dueTime: task.dueTime }),
    ...(task.starredAt && { starredAt: task.starredAt }),
    layer: layerOf(task.layer),
    spoons: task.spoons,
    completed: task.completed,
    starred: task.starred,
    subtasks: Array.isArray(task.subtasks)
      ? task.subtasks.map((subtask) => ({
          id: subtask.id,
          title: subtask.title,
          completed: subtask.completed,
        }))
      : [],
    createdAt: task.createdAt,
    ...(task.archivedAt ? { archivedAt: task.archivedAt } : {}),
    ...(task.archiveReason === 'completed' || task.archiveReason === 'overdue' || task.archiveReason === 'restored'
      ? { archiveReason: task.archiveReason }
      : {}),
  }
}

export function toTaskPayload(task: TaskItem) {
  return {
    id: task.id,
    ...(task.revision !== undefined ? { revision: task.revision } : {}),
    listId: task.listId,
    title: task.title,
    notes: task.notes,
    dueDate: task.dueDate ?? null,
    ...(task.dueDate && { dueTime: task.dueTime ?? '' }),
    layer: task.layer,
    spoons: task.spoons,
    completed: task.completed,
    starred: task.starred,
    subtasks: task.subtasks,
    createdAt: task.createdAt,
    ...(typeof task.archivedAt === 'number' && task.archivedAt > 0
      ? { archivedAt: task.archivedAt, archiveReason: task.archiveReason ?? null }
      : task.archiveReason === 'restored' ? { archiveReason: task.archiveReason } : {}),
  }
}

function readJson(key: string): unknown {
  try {
    const raw = localStorage.getItem(key)
    return raw ? JSON.parse(raw) : null
  } catch {
    return null
  }
}

export function readLegacyOwner(): number | null {
  try {
    const owner = Number(localStorage.getItem(LEGACY_TASK_OWNER_KEY))
    return Number.isFinite(owner) && owner > 0 ? owner : null
  } catch {
    return null
  }
}

export function readLegacyBoard(ownerId: number): { lists: TaskList[]; tasks: TaskItem[]; hasData: boolean } {
  const owner = readLegacyOwner()
  if (owner !== ownerId) {
    return { lists: [], tasks: [], hasData: false }
  }
  const listsRaw = readJson(LEGACY_LISTS_KEY)
  const tasksRaw = readJson(LEGACY_TASKS_KEY)
  const lists: TaskList[] = Array.isArray(listsRaw)
    ? listsRaw
        .filter(
          (item): item is TaskList =>
            typeof item === 'object' &&
            item !== null &&
            typeof (item as TaskList).id === 'string' &&
            typeof (item as TaskList).title === 'string',
        )
        .map((item) => ({ id: item.id, title: item.title, color: colorOf(item.color) }))
    : []
  const tasks: TaskItem[] = Array.isArray(tasksRaw)
    ? tasksRaw
        .filter(
          (item): item is TaskItem =>
            typeof item === 'object' &&
            item !== null &&
            typeof (item as TaskItem).id === 'string' &&
            typeof (item as TaskItem).title === 'string',
        )
        .map((item) => ({
          ...item,
          notes: item.notes ?? '',
          layer: layerOf(item.layer),
          spoons: Number.isFinite(item.spoons) ? item.spoons : 1,
          completed: Boolean(item.completed),
          starred: Boolean(item.starred),
          subtasks: Array.isArray(item.subtasks) ? item.subtasks : [],
          createdAt: Number.isFinite(item.createdAt) ? item.createdAt : Date.now(),
        }))
    : []

  const known = new Set(lists.map((list) => list.id))
  for (const task of tasks) {
    if (!known.has(task.listId)) {
      known.add(task.listId)
      lists.push({ id: task.listId, title: task.listId, color: 'primary' })
    }
  }
  return { lists, tasks, hasData: lists.length > 0 || tasks.length > 0 }
}

export type OldTaskCopy = { tasks: string | null; lists: string | null }

export function ownedTaskCopy(storage: Storage, ownerId: number): OldTaskCopy | null {
  if (storage.getItem(LEGACY_TASK_OWNER_KEY) !== String(ownerId)) return null
  return { tasks: storage.getItem(LEGACY_TASKS_KEY), lists: storage.getItem(LEGACY_LISTS_KEY) }
}

export function sameTasks(copy: OldTaskCopy, tasks: TaskItem[], lists: TaskList[]) {
  return (copy.tasks === null || copy.tasks === JSON.stringify(tasks))
    && (copy.lists === null || copy.lists === JSON.stringify(lists))
}

export function retireTaskCache(storage: Storage, ownerId: number, copy: OldTaskCopy) {
  // 암호화 도중 다른 탭에서 계정이나 자료가 바뀌었다면 지우지 않는다.
  const current = ownedTaskCopy(storage, ownerId)
  if (!current || current.tasks !== copy.tasks || current.lists !== copy.lists) return
  storage.removeItem(LEGACY_TASKS_KEY)
  storage.removeItem(LEGACY_LISTS_KEY)
  storage.removeItem('pentask_task_deadlines_seen_v1')
  storage.removeItem(LEGACY_TASK_OWNER_KEY)
}

export function includesBoard(board: ServerTaskBoard, expected: { taskLists: TaskList[]; tasks: TaskItem[] }) {
  const lists = new Set(board.lists.map(list => list.id))
  const tasks = new Set(board.tasks.map(task => task.id))
  return expected.taskLists.every(list => lists.has(list.id)) && expected.tasks.every(task => tasks.has(task.id))
}

export function unsupportedDueYear(task: TaskItem) {
  if (!task.dueDate) return false
  const year = Number(task.dueDate.split('-')[0])
  return year < 1900 || year > 2999
}

export async function uploadLegacyBoard(
  lists: TaskList[],
  tasks: TaskItem[],
  post: (path: string, body: unknown) => Promise<{ ok: boolean }>,
  getBoard: () => Promise<{ ok: boolean; data: ServerTaskBoard | null }>,
): Promise<ServerTaskBoard | null> {
  for (const list of lists) {
    const posted = await post('/api/tasks/lists', list)
    if (!posted.ok) return null
  }
  for (const task of tasks) {
    // 한 건 때문에 이전이 중단되지 않도록 범위 밖 마감일은 전송할 때만 비운다.
    const item = unsupportedDueYear(task) ? { ...task, dueDate: undefined } : task
    const posted = await post('/api/tasks', toTaskPayload(item))
    if (!posted.ok) return null
  }
  const board = await getBoard()
  return board.ok ? board.data : null
}
