// 서버에 저장된 할 일(/api/tasks)을 heart-calendar 모양으로 옮기는 도구.
// 예전에는 할 일이 브라우저(localStorage)에만 있었으므로, 그 값을 서버로 한 번 옮기는 읽기도 여기에 둔다.
import type { EnergyLayer, TaskItem, TaskList } from '../types/calendar.ts'

// 서버가 돌려주는 할 일 목록 하나
export type ServerTaskList = {
  id: string
  title: string
  color: string
}

// 서버가 돌려주는 할 일 하나. dueDate 는 없으면 null 이다.
// archivedAt/archiveReason 은 보관함으로 옮겼을 때만 값이 있다
export type ServerTask = {
  id: string
  listId: string
  title: string
  notes: string
  dueDate: string | null
  layer: string
  spoons: number
  completed: boolean
  starred: boolean
  subtasks: { id: string; title: string; completed: boolean }[]
  createdAt: number
  archivedAt?: number | null
  archiveReason?: string | null
}

// 할 일 화면을 열 때 한 번에 받는 값
export type ServerTaskBoard = {
  lists: ServerTaskList[]
  tasks: ServerTask[]
}

// 예전에 브라우저에 저장하던 키. 지금은 서버에서 읽고, 서버에 닿지 못할 때만 이 값을 대신 쓴다
export const LEGACY_TASKS_KEY = 'pentask_tasks_v7'
export const LEGACY_LISTS_KEY = 'pentask_task_lists_v6'
// 이 브라우저의 할 일이 누구의 것인지 적어 두는 키. 다른 회원이 로그인했을 때 앞사람의 할 일을 옮기지 않게 한다
export const LEGACY_TASK_OWNER_KEY = 'pentask_tasks_owner_v1'

const LAYERS: EnergyLayer[] = ['focus', 'collab', 'recovery']
const COLORS: TaskList['color'][] = ['primary', 'secondary', 'tertiary']

function colorOf(color: string): TaskList['color'] {
  return COLORS.includes(color as TaskList['color']) ? (color as TaskList['color']) : 'primary'
}

function layerOf(layer: string): EnergyLayer {
  return LAYERS.includes(layer as EnergyLayer) ? (layer as EnergyLayer) : 'focus'
}

// 서버 목록 하나를 화면 모양으로
export function toTaskList(list: ServerTaskList): TaskList {
  return { id: list.id, title: list.title, color: colorOf(list.color) }
}

// 서버 할 일 하나를 화면 모양으로. dueDate 가 null 이면 화면에서는 "마감일 없음"이다
export function toTaskItem(task: ServerTask): TaskItem {
  return {
    id: task.id,
    listId: task.listId,
    title: task.title,
    notes: task.notes ?? '',
    dueDate: task.dueDate ?? undefined,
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
    ...(task.archiveReason === 'completed' || task.archiveReason === 'overdue'
      ? { archiveReason: task.archiveReason }
      : {}),
  }
}

// 화면 할 일 하나를 서버에 보낼 모양으로. id 를 그대로 보내서 예전 번호를 지킨다
export function toTaskPayload(task: TaskItem) {
  return {
    id: task.id,
    listId: task.listId,
    title: task.title,
    notes: task.notes,
    dueDate: task.dueDate ?? null,
    layer: task.layer,
    spoons: task.spoons,
    completed: task.completed,
    starred: task.starred,
    subtasks: task.subtasks,
    createdAt: task.createdAt,
    // 보관하지 않은 할 일은 두 칸을 보내지 않아요. 서버는 빠진 값을 null(보관 안 함)로 봐요.
    ...(typeof task.archivedAt === 'number' && task.archivedAt > 0
      ? { archivedAt: task.archivedAt, archiveReason: task.archiveReason ?? null }
      : {}),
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

// 이 브라우저의 할 일이 누구의 것인지. 아직 적어 두지 않았으면 null
export function readLegacyOwner(): number | null {
  try {
    const owner = Number(localStorage.getItem(LEGACY_TASK_OWNER_KEY))
    return Number.isFinite(owner) && owner > 0 ? owner : null
  } catch {
    return null
  }
}

// 이 브라우저에 남아 있던 할 일과 목록. 다른 회원의 것이면 빈 값을 돌려준다
export function readLegacyBoard(ownerId: number): { lists: TaskList[]; tasks: TaskItem[]; hasData: boolean } {
  const owner = readLegacyOwner()
  if (owner !== null && owner !== ownerId) {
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

  // 목록이 없는 할 일은 서버에 넣을 수 없으므로, 그 할 일이 가리키는 목록을 하나 만들어 준다
  const known = new Set(lists.map((list) => list.id))
  for (const task of tasks) {
    if (!known.has(task.listId)) {
      known.add(task.listId)
      lists.push({ id: task.listId, title: task.listId, color: 'primary' })
    }
  }
  return { lists, tasks, hasData: lists.length > 0 || tasks.length > 0 }
}

// 이 브라우저의 할 일이 누구의 것인지 기억한다
export function rememberLegacyOwner(ownerId: number): void {
  try {
    localStorage.setItem(LEGACY_TASK_OWNER_KEY, String(ownerId))
  } catch {
    // 저장 공간이 막혀 있으면 다음에 다시 시도한다
  }
}

// 이 브라우저에 남아 있던 할 일을 서버로 옮긴다. 같은 번호는 서버가 새로 만들지 않으므로
// 중간에 실패하고 다시 해도 두 개가 생기지 않는다. 옮긴 뒤의 서버 값을 돌려주고, 실패하면 null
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
    const posted = await post('/api/tasks', toTaskPayload(task))
    if (!posted.ok) return null
  }
  const board = await getBoard()
  return board.ok ? board.data : null
}
