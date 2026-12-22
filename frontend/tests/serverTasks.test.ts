import assert from 'node:assert/strict'
import { test } from 'node:test'
import { sortTasks } from '../src/ui/utils/taskSort.ts'
import {
  LEGACY_LISTS_KEY,
  LEGACY_TASKS_KEY,
  LEGACY_TASK_OWNER_KEY,
  readLegacyBoard,
  readLegacyOwner,
  toTaskItem,
  toTaskList,
  toTaskPayload,
  uploadLegacyBoard,
  type ServerTask,
} from '../src/ui/data/serverTasks.ts'
import type { TaskItem, TaskList } from '../src/ui/types/calendar.ts'

function fakeStorage(entries: Record<string, string> = {}) {
  const store = new Map<string, string>(Object.entries(entries))
  const fake = {
    getItem: (key: string) => store.get(key) ?? null,
    setItem: (key: string, value: string) => {
      store.set(key, value)
    },
    removeItem: (key: string) => {
      store.delete(key)
    },
  }
  ;(globalThis as unknown as Record<string, unknown>).localStorage = fake
  return store
}

function task(overrides: Partial<TaskItem> = {}): TaskItem {
  return {
    id: 'task-1',
    listId: 'list-focus',
    title: '제안서 정리',
    notes: '',
    layer: 'focus',
    spoons: 1.5,
    completed: false,
    starred: false,
    subtasks: [],
    createdAt: 1700000000,
    ...overrides,
  }
}

test('서버 할 일을 화면 모양으로 옮긴다: 마감일 없음은 undefined, 모르는 층은 focus', () => {
  const server: ServerTask = {
    id: 'task-9',
    revision: 0,
    listId: 'list-focus',
    title: '제안서 정리',
    notes: '최신 지표로',
    dueDate: null,
    layer: '모르는 층',
    spoons: 2,
    completed: true,
    starred: true,
    subtasks: [{ id: 'st-1', title: '초안', completed: false }],
    createdAt: 42,
  }

  assert.equal(toTaskPayload(toTaskItem(server)).revision, 0)
  assert.equal(toTaskPayload(toTaskItem({ ...server, revision: 7 })).revision, 7)
  assert.deepEqual(toTaskItem(server), {
    id: 'task-9',
    revision: 0,
    listId: 'list-focus',
    title: '제안서 정리',
    notes: '최신 지표로',
    dueDate: undefined,
    layer: 'focus',
    spoons: 2,
    completed: true,
    starred: true,
    subtasks: [{ id: 'st-1', title: '초안', completed: false }],
    createdAt: 42,
  })
})

test('하위 할 일이 없거나 깨져 있어도 빈 목록으로 본다', () => {
  const server = {
    ...({} as ServerTask),
    id: 'task-1',
    listId: 'list-focus',
    title: '할 일',
    notes: null as unknown as string,
    dueDate: '2026-12-15',
    layer: 'recovery',
    spoons: 1,
    completed: false,
    starred: false,
    subtasks: null as unknown as ServerTask['subtasks'],
    createdAt: 1,
  }

  const item = toTaskItem(server)
  assert.equal(item.notes, '')
  assert.equal(item.dueDate, '2026-12-15')
  assert.equal(item.layer, 'recovery')
  assert.deepEqual(item.subtasks, [])
})

test('목록 색이 낯설면 primary 로 그리고 공유 중인 목록만 표시한다', () => {
  assert.deepEqual(toTaskList({ id: 'list-1', title: '내 업무', color: '무지개' }), {
    id: 'list-1',
    title: '내 업무',
    color: 'primary',
  })
  assert.deepEqual(toTaskList({ id: 'list-2', title: '공유 목록', color: 'primary', shared: true }), {
    id: 'list-2',
    title: '공유 목록',
    color: 'primary',
    shared: true,
  })
})

test('화면 할 일을 서버로 보낼 때 번호를 지키고, 마감일 없음은 null 로 보낸다', () => {
  const payload = toTaskPayload(
    task({ dueDate: undefined, notes: '', subtasks: [{ id: 'st-1', title: '초안', completed: true }] }),
  )

  assert.deepEqual(payload, {
    id: 'task-1',
    listId: 'list-focus',
    title: '제안서 정리',
    notes: '',
    dueDate: null,
    layer: 'focus',
    spoons: 1.5,
    completed: false,
    starred: false,
    subtasks: [{ id: 'st-1', title: '초안', completed: true }],
    createdAt: 1700000000,
  })
})

test('브라우저에 남은 예전 할 일을 읽어 서버로 옮길 모양으로 다듬는다', () => {
  const store = fakeStorage({
    [LEGACY_TASK_OWNER_KEY]: '7',
    [LEGACY_LISTS_KEY]: JSON.stringify([{ id: 'list-focus', title: '내 업무', color: 'secondary' }]),
    [LEGACY_TASKS_KEY]: JSON.stringify([
      { id: 'task-1', listId: 'list-focus', title: '제안서 정리', dueDate: '2026-12-15', layer: 'collab' },
      { id: 'task-2', listId: 'list-orphan', title: '목록 없는 할 일' },
      { id: 'task-3' },
    ]),
  })

  assert.equal(readLegacyOwner(), 7)
  const board = readLegacyBoard(7)
  assert.equal(board.hasData, true)
  assert.deepEqual(board.lists, [
    { id: 'list-focus', title: '내 업무', color: 'secondary' },
    { id: 'list-orphan', title: 'list-orphan', color: 'primary' },
  ])
  assert.deepEqual(
    board.tasks.map((item) => item.id),
    ['task-1', 'task-2'],
  )
  assert.equal(board.tasks[0].layer, 'collab')
  assert.equal(board.tasks[0].notes, '')
  assert.equal(board.tasks[1].spoons, 1)
  assert.equal(board.tasks[1].createdAt > 0, true)
  assert.equal(store.has(LEGACY_TASKS_KEY), true)
})

test('다른 회원의 브라우저 값은 옮기지 않는다', () => {
  fakeStorage({
    [LEGACY_TASK_OWNER_KEY]: '7',
    [LEGACY_TASKS_KEY]: JSON.stringify([{ id: 'task-1', listId: 'list-focus', title: '남의 할 일' }]),
  })

  assert.deepEqual(readLegacyBoard(8), { lists: [], tasks: [], hasData: false })
})

test('예전 할 일을 서버로 옮길 때 목록을 먼저 넣고, 실패하면 멈춘다', async () => {
  const calls: { path: string; body: unknown }[] = []
  const lists: TaskList[] = [{ id: 'list-focus', title: '내 업무', color: 'primary' }]
  const tasks = [task()]

  const board = await uploadLegacyBoard(
    lists,
    tasks,
    async (path, body) => {
      calls.push({ path, body })
      return { ok: true }
    },
    async () => ({ ok: true, data: { lists, tasks: [] } }),
  )

  assert.deepEqual(
    calls.map((call) => call.path),
    ['/api/tasks/lists', '/api/tasks'],
  )
  assert.equal((calls[1].body as { id: string }).id, 'task-1')
  assert.deepEqual(board, { lists, tasks: [] })

  const stopped: string[] = []
  const failed = await uploadLegacyBoard(
    lists,
    tasks,
    async (path) => {
      stopped.push(path)
      return { ok: false }
    },
    async () => ({ ok: true, data: { lists: [], tasks: [] } }),
  )
  assert.equal(failed, null)
  assert.deepEqual(stopped, ['/api/tasks/lists'])
})

test('보관함 값은 있을 때만 주고받고, 복원할 때는 아예 빼서 보낸다', () => {
  const archived: ServerTask = {
    revision: 0,
    id: 'task-1',
    listId: 'list-focus',
    title: '지난 보고서',
    notes: '',
    dueDate: '2026-12-10',
    layer: 'focus',
    spoons: 1,
    completed: false,
    starred: false,
    subtasks: [],
    createdAt: 1700000000,
    archivedAt: 1700000002,
    archiveReason: 'overdue',
  }
  const item = toTaskItem(archived)
  assert.equal(item.archivedAt, 1700000002)
  assert.equal(item.archiveReason, 'overdue')

  assert.equal(toTaskItem({ ...archived, archiveReason: 'somewhere' }).archiveReason, undefined)

  const restored = toTaskPayload({ ...item, archivedAt: undefined, archiveReason: undefined })
  assert.equal('archivedAt' in restored, false)
  assert.equal('archiveReason' in restored, false)
})


test('목록 정렬은 원본을 유지하고 마감 시각과 중요 표시 시각을 구분한다', () => {
  const tasks = [
    task({ id: 'a', createdAt: 1, title: 'Z', dueDate: '2027-01-01', starred: true, starredAt: 15 }),
    task({ id: 'b', createdAt: 3, title: 'A', dueDate: '2027-01-01', dueTime: '10:15', starred: true, starredAt: 10 }),
    task({ id: 'c', createdAt: 2, title: 'B' }),
  ]
  const ids = (by: Parameters<typeof sortTasks>[1]) => sortTasks(tasks, by).map(item => item.id).join('')
  assert.equal(ids('manual'), 'acb')
  assert.equal(ids('date'), 'bca')
  assert.equal(ids('deadline'), 'bac')
  assert.equal(ids('starred'), 'abc')
  assert.equal(ids('title'), 'bca')
  assert.equal(tasks[0].id, 'a')
  assert.equal(toTaskPayload(tasks[1]).dueTime, '10:15')
  assert.equal(toTaskPayload(tasks[0]).dueTime, '')
})
