import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { Window } from 'happy-dom'
import { act, createElement, useLayoutEffect } from 'react'
import { createServer } from 'vite'
import { archivedTasks } from '../src/ui/utils/taskArchive.ts'
import type { ServerTask, ServerTaskList } from '../src/ui/data/serverTasks.ts'
import type { LocalPlanner, PlannerStore } from '../src/plannerStorage.ts'
import type { TaskItem } from '../src/ui/types/calendar.ts'

const win = new Window({ url: 'http://localhost/' })
Object.assign(globalThis, { window: win, document: win.document, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, optimizeDeps: { noDiscovery: true }, server: { middlewareMode: true, hmr: false, watch: null } })
const { useLocalTasks } = await vite.ssrLoadModule('/src/useLocalTasks.ts')
const { usePlannerDialogs } = await vite.ssrLoadModule('/src/usePlannerDialogs.ts')
const { setCurrentUserId } = await vite.ssrLoadModule('/src/api.ts') as typeof import('../src/api.ts')
const { loadLanguage } = await vite.ssrLoadModule('/src/languagePacks.ts') as typeof import('../src/languagePacks.ts')
const { updatePreference } = await vite.ssrLoadModule('/src/settingsPreferences.ts') as typeof import('../src/settingsPreferences.ts')
const { initialPlanner } = await vite.ssrLoadModule('/src/plannerStorage.ts') as typeof import('../src/plannerStorage.ts')
const originalFetch = globalThis.fetch

const today = '2026-12-19'
const list: ServerTaskList = { id: 'work', title: '업무', color: 'primary' }
function task(id: string, extra: Partial<ServerTask> = {}): ServerTask {
  return {
    revision: 0, id, listId: 'work', title: id, notes: '', dueDate: null, layer: 'focus', spoons: 1,
    completed: false, starred: false, subtasks: [], createdAt: 1, ...extra,
  }
}

// 응답 순서를 제어하려고 held에 해당하는 요청은 release()까지 보류한다.
let db: { lists: ServerTaskList[]; tasks: ServerTask[] }
let broken: (method: string, path: string) => boolean
let held: (method: string, path: string) => boolean
let waiting: (() => void)[]
let log: string[]
let toasts: string[]
async function server(input: unknown, init?: RequestInit) {
  const url = new URL(String(input), win.location.href)
  const method = init?.method ?? 'GET'
  const path = url.pathname
  log.push(method + ' ' + path)
  if (held(method, path)) await new Promise<void>(done => waiting.push(done))
  if (broken(method, path)) return new Response(null, { status: 503 })
  const body = init?.body ? JSON.parse(String(init.body)) : null
  if (path === '/api/tasks' && method === 'GET') return Response.json(db)
  if (path === '/api/tasks/lists') {
    db.lists.push(body)
    return Response.json(body, { status: 201 })
  }
  if (path.startsWith('/api/tasks/lists/')) {
    const id = path.split('/').at(-1)
    if (!db.lists.some(l => l.id === id)) return new Response(null, { status: 404 })
    db.lists = db.lists.filter(l => l.id !== id)
    db.tasks = db.tasks.filter(t => t.listId !== id)
    return new Response(null, { status: 204 })
  }
  if (path === '/api/tasks') {
    if (!db.lists.some(l => l.id === body.listId)) return new Response(null, { status: 400 })
    const saved = { ...body, revision: 0 }
    db.tasks.push(saved)
    return Response.json(saved, { status: 201 })
  }
  const index = db.tasks.findIndex(t => t.id === path.split('/').at(-1))
  if (index < 0) return new Response(null, { status: 404 })
  const revision = method === 'DELETE' ? Number(url.searchParams.get('revision')) : body.revision
  if (revision !== db.tasks[index].revision) return new Response(null, { status: 409 })
  if (method === 'DELETE') {
    db.tasks.splice(index, 1)
    return new Response(null, { status: 204 })
  }
  db.tasks[index] = { ...body, revision: revision + 1 }
  return Response.json(db.tasks[index])
}

let value: any
let dialogs: any
let saved: LocalPlanner
let root: ReturnType<typeof createRoot> | undefined
type Props = { initial: LocalPlanner; store: PlannerStore; retry: number; editing?: TaskItem; today?: string }
function Harness({ initial, store, retry, editing, today: day = today }: Props) {
  const windows = usePlannerDialogs({ openOverlay: () => {} })
  const hook = useLocalTasks({
    meId: 1, initial, store, onlineRetryKey: retry, todayIso: day, language: 'ko',
    editingTask: editing ?? windows.editingTask, recentLabelIds: undefined, panelOpen: false, showToast: (message: string) => toasts.push(message),
    preferences: { walkAdded: false, dailyCapacity: 10, showHolidays: true, isDark: false, hideDDay: false, hideCalendarList: false },
  })
  useLayoutEffect(() => { value = hook; dialogs = windows })
  return null
}
const settle = () => act(async () => { for (let i = 0; i < 20; i++) await new Promise(done => setTimeout(done, 1)) })
let props: Props
async function open(initial: LocalPlanner = { ...initialPlanner(), tasks: [], taskLists: [] }) {
  if (root) await act(async () => root!.unmount())
  saved = initial
  props = { initial, retry: 0, store: { initial, save: async data => { saved = data } } }
  root = createRoot(win.document.createElement('div'))
  await act(async () => root!.render(createElement(Harness, props)))
  await settle()
}
async function reconnect() {
  props = { ...props, retry: props.retry + 1 }
  await act(async () => root!.render(createElement(Harness, props)))
  await settle()
}
async function release() {
  held = () => false
  await act(async () => { waiting.splice(0).forEach(done => done()) })
  await settle()
}
async function run(action: () => unknown) {
  await act(async () => { void action() })
  await settle()
}

beforeEach(() => {
  db = { lists: [], tasks: [] }
  broken = held = () => false
  waiting = []
  log = []
  toasts = []
  globalThis.fetch = server as typeof fetch
  setCurrentUserId(1)
})
afterEach(async () => {
  if (root) await act(async () => root!.unmount())
  root = undefined
  globalThis.fetch = originalFetch
})
after(async () => { await vite.close(); await win.happyDOM.close() })

const legacy = (): LocalPlanner => ({
  ...initialPlanner(), taskLists: [{ id: 'work', title: '업무', color: 'primary' }],
  tasks: ['a', 'b'].map(id => ({ id, listId: 'work', title: id, notes: '', layer: 'focus', spoons: 1, completed: false, starred: false, subtasks: [], createdAt: 1 })),
})
const ids = (items: { id: string }[]) => items.map(item => item.id)

test('A1 옮기다 실패한 뒤 다시 연결돼도 저장본을 지우지 않고 마저 올린다', async () => {
  broken = (method, path) => method === 'POST' && path === '/api/tasks'
  await open(legacy())
  assert.deepEqual(ids(saved.tasks), ['a', 'b'])
  await reconnect()
  assert.deepEqual(ids(saved.tasks), ['a', 'b'])
  broken = () => false
  await reconnect()
  assert.deepEqual(ids(db.tasks), ['a', 'b'])
  assert.deepEqual(ids(value.tasks), ['a', 'b'])
  assert.equal(saved.pendingTaskUpload, undefined)
})

test('A1 다시 연결할 때 조회가 실패하면 지금 화면을 옛 저장본으로 되돌리지 않는다', async () => {
  db = { lists: [list], tasks: [task('a')] }
  await open()
  await run(() => value.handleToggleStar('a'))
  broken = method => method === 'GET'
  await reconnect()
  assert.equal(value.tasks[0]?.starred, true)
  assert.equal(saved.tasks[0]?.starred, true)
})

test('A2 지난 할 일을 복원하거나 완료를 풀면 새로고침해도 다시 보관하지 않는다', async () => {
  db = { lists: [list], tasks: [
    task('late', { dueDate: '2026-12-01' }),
    task('done', { dueDate: '2026-12-01', completed: true, archivedAt: 5, archiveReason: 'completed' }),
  ] }
  await open()
  assert.equal(db.tasks[0].archiveReason, 'overdue')
  await run(() => value.handleRestoreTask(value.tasks[0]))
  await run(() => value.handleToggleTask('done'))
  await open()
  assert.deepEqual(db.tasks.map(t => t.archivedAt ?? null), [null, null])
  await edit({ title: '제목만' })
  assert.equal(db.tasks[0].archiveReason, 'restored')
  await edit({ dueDate: '2026-12-02' })
  await open()
  assert.equal(db.tasks[0].archiveReason, 'overdue')
})

test('마감이 지나 보관된 할 일은 마감을 미루거나 없애면 보관함에서 나오고, 여전히 지난 날이면 남는다', async () => {
  for (const [dueDate, archived] of [['2026-12-02', true], ['2026-12-20', false], [undefined, false]] as const) {
    db = { lists: [list], tasks: [task('late', { dueDate: '2026-12-01' })] }
    await open()
    assert.equal(db.tasks[0].archiveReason, 'overdue')
    await edit({ title: '제목만' })
    assert.equal(db.tasks[0].archiveReason, 'overdue')
    await edit({ dueDate })
    await open()
    assert.equal(db.tasks[0].dueDate ?? undefined, dueDate)
    assert.deepEqual([Boolean(db.tasks[0].archivedAt), db.tasks[0].archiveReason ?? null], [archived, archived ? 'overdue' : null])
  }
})

test('완료 시각이 없는 예전 할 일도 복원하면 완료가 풀리고 다시 열어도 보관함에 남지 않는다', async () => {
  db = { lists: [list], tasks: [
    task('legacy', { completed: true }),
    task('done', { completed: true, archivedAt: 5, archiveReason: 'completed' }),
  ] }
  await open()
  const archived = archivedTasks(value.tasks)
  assert.equal(archived.length, 2)
  for (const item of archived) await run(() => value.handleRestoreTask(item))
  assert.deepEqual(db.tasks.map(t => t.completed), [false, false])
  await open()
  assert.deepEqual(ids(value.tasks), ['legacy', 'done'])
  assert.deepEqual(archivedTasks(value.tasks), [])
})

test('B2 응답 전에 다른 단추를 눌러도 두 변경이 모두 남는다', async () => {
  db = { lists: [list], tasks: [task('a', { subtasks: [{ id: 's1', title: '1', completed: false }, { id: 's2', title: '2', completed: false }] })] }
  await open()
  held = method => method === 'PUT'
  await run(() => value.handleToggleStar('a'))
  await run(() => value.handleToggleSubtask('a', 's1'))
  await run(() => value.handleToggleSubtask('a', 's2'))
  await release()
  assert.equal(db.tasks[0].starred, true)
  assert.deepEqual(db.tasks[0].subtasks.map(s => s.completed), [true, true])
  assert.equal(value.tasks[0].revision, 3)
})

test('B2 앞 요청이 실패하면 뒤에 밀린 변경은 보내지 않고, 계정이 바뀌어도 보내지 않는다', async () => {
  db = { lists: [list], tasks: [task('a')] }
  await open()
  held = method => method === 'PUT'
  broken = method => method === 'PUT'
  await run(() => value.handleToggleStar('a'))
  await run(() => value.handleToggleTask('a'))
  await release()
  assert.equal(log.filter(line => line.startsWith('PUT')).length, 1)
  broken = () => false
  held = method => method === 'PUT'
  await run(() => value.handleToggleStar('a'))
  await run(() => value.handleToggleTask('a'))
  setCurrentUserId(2)
  await release()
  assert.equal(log.filter(line => line.startsWith('PUT')).length, 2)
})

test('B2 새 목록의 생성 응답 전에 할 일을 넣거나 목록을 지워도 순서대로 보낸다', async () => {
  db = { lists: [list], tasks: [] }
  await open()
  held = (method, path) => method === 'POST' && path === '/api/tasks/lists'
  await run(() => value.handleCreateList('새 목록', 'primary'))
  const first = value.taskLists[1].id
  await run(() => value.handleQuickAddTask(first, '바로 넣기'))
  await release()
  assert.deepEqual(db.tasks.map(t => t.title), ['바로 넣기'])
  assert.equal(db.tasks[0].dueDate, null)

  held = (method, path) => method === 'POST' && path === '/api/tasks/lists'
  await run(() => value.handleCreateList('지울 목록', 'primary'))
  await run(() => value.handleDeleteList(value.taskLists[2].id))
  await release()
  assert.deepEqual(db.lists.map(l => l.title), ['업무', '새 목록'])
})

async function edit(change: Partial<TaskItem>, editing: TaskItem = value.tasks[0]) {
  props = { ...props, editing }
  await act(async () => root!.render(createElement(Harness, props)))
  await run(() => value.handleSaveTask({ ...editing, ...change }, editing.id))
}

test('B2 편집 창 저장도 앞선 변경을 되돌리지 않고, 다른 곳의 변경은 막는다', async () => {
  db = { lists: [list], tasks: [task('a')] }
  await open()
  const opened = value.tasks[0]
  held = method => method === 'PUT'
  await run(() => value.handleToggleStar('a'))
  await edit({ title: '고친 제목' }, opened)
  await release()
  assert.deepEqual([db.tasks[0].title, db.tasks[0].starred], ['고친 제목', true])

  // 완료 애니메이션이 끝난 뒤 이전 렌더의 콜백이 실행되는 상황을 재현한다.
  const later = value.handleToggleTask
  await run(() => value.handleToggleStar('a'))
  await run(() => later('a'))
  assert.equal(db.tasks[0].completed, true)

  db.tasks[0] = { ...db.tasks[0], title: '다른 기기', revision: 99 }
  await edit({ title: '덮어쓰기' }, value.tasks[0])
  assert.equal(db.tasks[0].title, '다른 기기')
})

test('B2 완료 응답 전에 날짜가 바뀌어도 자동 보관이 완료 기록을 덮지 않는다', async () => {
  db = { lists: [list], tasks: [task('a', { dueDate: today })] }
  await open()
  held = method => method === 'PUT'
  await run(() => value.handleToggleTask('a'))
  props = { ...props, today: '2026-12-20' }
  await act(async () => root!.render(createElement(Harness, props)))
  await settle()
  await release()
  assert.equal(db.tasks[0].archiveReason, 'completed')
  assert.equal(db.tasks[0].revision, 1)
})

test('B6 옛 저장본의 범위 밖 마감일 하나가 나머지 이전을 막지 않는다', async () => {
  const old = legacy()
  old.tasks[0].dueDate = '0226-12-09'
  await open(old)
  assert.deepEqual(db.tasks.map(t => t.dueDate), [null, null])
})

test('A3 새 계정 예시 할 일의 마감일은 오늘 기준이다', async () => {
  const { todayKey, addDays } = await vite.ssrLoadModule('/src/dates.ts') as typeof import('../src/dates.ts')
  const dates = [...new Set(initialPlanner().tasks.map(t => t.dueDate))].sort()
  assert.deepEqual(dates, [0, 1, 2].map(n => addDays(todayKey(), n)))
})

test('B1 다른 기기에서 수정 후 새 요청이 대기 중이어도 옛 편집 창은 덮어쓰지 못한다', async () => {
  db = { lists: [list], tasks: [task('a')] }
  await open()
  const opened = value.tasks[0]
  db.tasks[0] = task('a', { title: '다른 기기', revision: 1 })
  await reconnect()
  held = method => method === 'PUT'
  await run(() => value.handleToggleStar('a'))
  await edit({ title: '오래된 창' }, opened)
  await release()
  assert.equal(db.tasks[0].title, '다른 기기')
  assert.equal(db.tasks[0].starred, true)
})

test('다른 기기에서 할 일을 넣은 목록은 지우지 않고 그 할 일을 보여 준다', async () => {
  db = { lists: [list, { ...list, id: 'rest' }], tasks: [] }
  await open()
  db.tasks.push(task('phone'))
  const shown: (string | null)[] = []
  globalThis.fetch = async (input, init) => {
    if (init?.method !== 'DELETE') return server(input, init)
    shown.push(new URL(String(input), win.location.href).searchParams.get('taskCount'))
    return shown.at(-1) === String(db.tasks.length) ? server(input, init)
      : Response.json({ message: '지우지 않았어요' }, { status: 409 })
  }
  await run(() => value.handleDeleteList('work', 0))
  assert.deepEqual([ids(value.taskLists), ids(value.tasks), toasts], [['work', 'rest'], ['phone'], ['지우지 않았어요']])
  await run(() => value.handleDeleteList('work', 1))
  assert.deepEqual([ids(value.taskLists), ids(value.tasks), shown], [['rest'], [], ['0', '1']])
})

test('B2 목록 삭제 실패 시 대기 중이던 수정 결과를 되돌리지 않는다', async () => {
  db = { lists: [list, { ...list, id: 'other' }], tasks: [task('a')] }
  await open()
  held = method => method === 'DELETE' || method === 'PUT'
  broken = method => method === 'DELETE'
  await run(() => value.handleToggleStar('a'))
  await run(() => value.handleDeleteList('work'))
  await run(() => waiting.shift()!())
  await release()
  assert.equal(value.tasks[0].starred, true)
})

test('B2 재연결 조회가 늦게 도착해도 성공한 변경을 되돌리지 않는다', async () => {
  db = { lists: [list], tasks: [task('a')] }
  await open()
  globalThis.fetch = async (input, init) => {
    const response = await server(input, init)
    if (init?.method === 'GET') await new Promise<void>(done => waiting.push(done))
    return response
  }
  await reconnect()
  await run(() => value.handleToggleStar('a'))
  await release()
  assert.equal(value.tasks[0].starred, true)
})

test('계정 전환으로 무효가 된 수정은 새 계정의 할 일을 조회하지 않는다', async () => {
  db = { lists: [list], tasks: [task('a')] }
  await open()
  held = method => method === 'PUT'
  await run(() => value.handleToggleStar('a'))
  setCurrentUserId(2)
  await release()
  assert.deepEqual(log, ['GET /api/tasks', 'PUT /api/tasks/a'])
})

test('목록을 지운 뒤 도착한 생성 응답이 할 일을 되살리지 않는다', async () => {
  db = { lists: [list, { ...list, id: 'other' }], tasks: [] }
  await open()
  globalThis.fetch = async (input, init) => {
    const response = await server(input, init)
    if (init?.method === 'POST') await new Promise<void>(done => waiting.push(done))
    return response
  }
  await run(() => value.handleQuickAddTask('work', '지울 일'))
  await run(() => value.handleDeleteList('work'))
  await release()
  assert.equal(db.tasks.length, 0)
  assert.equal(value.tasks.length, 0)
  assert.equal(saved.tasks.length, 0)
})

for (const removed of ['work', 'other']) {
  test(`할 일 이동 응답보다 ${removed === 'work' ? '출발' : '도착'} 목록 삭제가 먼저 도착해도 서버와 일치한다`, async () => {
    db = { lists: [list, { ...list, id: 'other' }], tasks: [task('a')] }
    await open()
    globalThis.fetch = async (input, init) => {
      const response = await server(input, init)
      if (init?.method === 'PUT') await new Promise<void>(done => waiting.push(done))
      return response
    }
    await edit({ listId: 'other' })
    await run(() => value.handleDeleteList(removed))
    await release()
    const expected = removed === 'work' ? ['other'] : []
    assert.deepEqual(db.tasks.map(t => t.listId), expected)
    assert.deepEqual(value.tasks.map((t: TaskItem) => t.listId), expected)
    assert.deepEqual(saved.tasks.map(t => t.listId), expected)
  })
}

for (const [name, create] of [
  ['편집 창', () => value.handleSaveTask({ ...legacy().tasks[0], listId: 'work', title: '면접 준비' })],
  ['빠른 추가', () => value.handleQuickAddTask('work', '면접 준비')],
] as const) {
  test(`${name} 저장의 응답만 잃고 다시 보내면 같은 ID를 쓰고, 다음 새 할 일은 다른 ID를 쓴다`, async () => {
    db = { lists: [list], tasks: [] }
    await open()
    const sent: string[] = []
    let lost = true
    globalThis.fetch = async (input, init) => {
      if (init?.method === 'POST') sent.push(JSON.parse(String(init.body)).id)
      const response = await server(input, init)
      return lost && init?.method === 'POST' ? new Response(null, { status: 503 }) : response
    }
    const results: boolean[] = []
    await run(async () => results.push(await create()))
    assert.ok(!toasts.includes('새 할 일을 추가했어요.'))
    lost = false
    await run(async () => results.push(await create()))
    await run(async () => results.push(await create()))
    assert.deepEqual(results, [false, true, true])
    assert.equal(sent[0], sent[1])
    assert.notEqual(sent[1], sent[2])
  })
}

test('수정 저장이 실패하면 실패를 알려 편집 창이 닫히지 않게 한다', async () => {
  db = { lists: [list], tasks: [task('a')] }
  await open()
  const editing = value.tasks[0]
  props = { ...props, editing }
  await act(async () => root!.render(createElement(Harness, props)))
  const results: boolean[] = []
  broken = method => method === 'PUT'
  await run(async () => results.push(await value.handleSaveTask({ ...editing, title: '고침' }, 'a')))
  broken = () => false
  await run(async () => results.push(await value.handleSaveTask({ ...editing, title: '고침' }, 'a')))
  assert.deepEqual(results, [false, true])
  assert.equal(db.tasks[0].title, '고침')
})

test('다른 기기와 충돌한 수정은 여러 번 저장해도 최신 내용을 덮어쓰지 않는다', async () => {
  db = { lists: [list, { ...list, id: 'team', shared: true }], tasks: [task('a')] }
  await open()
  const editing = value.tasks[0]
  props = { ...props, editing }
  await act(async () => root!.render(createElement(Harness, props)))
  const theirs = { ...db.tasks[0], listId: 'team', notes: '다른 기기 메모', subtasks: [{ id: 's1', title: '다른 기기 단계', completed: false }], revision: 9 }
  db.tasks[0] = theirs
  const results: unknown[] = []
  const mine = { ...editing, title: '나만 볼 제목', notes: '내 메모', subtasks: [{ id: 's2', title: '내 단계', completed: false }] }
  for (let i = 0; i < 3; i++) await run(async () => results.push(await value.handleSaveTask(mine, 'a')))
  assert.deepEqual(db.tasks[0], theirs)
  for (const result of results) assert.match(String(result), /먼저 바꿔서 저장하지 않았어요/)
  assert.deepEqual(toasts, [], '안내는 편집 창 안에서 한 번만 보여 준다')
  assert.equal(value.tasks[0].notes, '다른 기기 메모', '창을 다시 열면 최신 내용이 보인다')
})

test('저장 요청이 겹쳐 거절됐을 뿐 내용이 그대로면 다시 저장할 수 있다', async () => {
  db = { lists: [list], tasks: [task('a')] }
  await open()
  const editing = value.tasks[0]
  props = { ...props, editing }
  await act(async () => root!.render(createElement(Harness, props)))
  let busy = true
  globalThis.fetch = async (input, init) => busy && init?.method === 'PUT' ? new Response(null, { status: 409 }) : server(input, init)
  const results: unknown[] = []
  const save = () => run(async () => results.push(await value.handleSaveTask({ ...editing, title: '고침' }, 'a')))
  await save()
  busy = false
  await save()
  assert.deepEqual(results, [false, true])
  assert.equal(db.tasks[0].title, '고침')
})

test('저장됐는데 응답만 잃은 수정은 이어서 저장하고, 그사이 다른 기기가 바꿨으면 막는다', async () => {
  for (const changed of [false, true]) {
    db = { lists: [list], tasks: [task('a')] }
    await open()
    const editing = value.tasks[0]
    props = { ...props, editing }
    await act(async () => root!.render(createElement(Harness, props)))
    let lost = true
    globalThis.fetch = async (input, init) => {
      const response = await server(input, init)
      return lost && init?.method === 'PUT' ? new Response(null, { status: 503 }) : response
    }
    const results: unknown[] = []
    const save = (title: string) => run(async () => results.push(await value.handleSaveTask({ ...editing, title }, 'a')))
    await save('첫 저장')
    lost = false
    if (changed) db.tasks[0] = { ...db.tasks[0], notes: '다른 기기 메모', revision: 2 }
    await save('이어서 고침')
    assert.equal(results[0], false)
    if (changed) {
      assert.match(String(results[1]), /먼저 바꿔서/)
      assert.deepEqual([db.tasks[0].title, db.tasks[0].notes], ['첫 저장', '다른 기기 메모'])
    } else {
      assert.equal(results[1], true)
      assert.deepEqual([db.tasks[0].title, value.tasks[0].title, value.tasks[0].revision], ['이어서 고침', '이어서 고침', 2])
    }
  }
})

test('다른 기기에서 지운 할 일을 저장하면 다시 시도하라고 하지 않는다', async () => {
  db = { lists: [list], tasks: [task('a')] }
  await open()
  const editing = value.tasks[0]
  props = { ...props, editing }
  await act(async () => root!.render(createElement(Harness, props)))
  db.tasks = []
  let result: unknown
  await run(async () => { result = await value.handleSaveTask({ ...editing, title: '고침' }, 'a') })
  assert.match(String(result), /지워서 저장하지 못했어요/)
  assert.deepEqual([db.tasks.length, value.tasks.length, toasts.length], [0, 0, 0])
})

test('마감이 지나 보관함으로 옮긴 할 일은 성공한 개수만 한 번 알린다', async () => {
  const late = { dueDate: '2026-12-01' }
  db = { lists: [list], tasks: [task('a', late), task('b', late), task('c', late), task('d', { dueDate: today })] }
  broken = (method, path) => method === 'PUT' && path.endsWith('/c')
  await open()
  assert.deepEqual(toasts.filter(text => text.includes('보관함')), ['마감이 지난 할 일 2개를 보관함으로 옮겼어요.'])
  toasts = []
  db = { lists: [list], tasks: [task('d', { dueDate: today })] }
  await open()
  assert.deepEqual(toasts, [])
})

test('충돌을 알린 뒤 같은 창에서 지워도 다른 기기에서 바꾼 할 일은 남는다', async () => {
  db = { lists: [list], tasks: [task('a')] }
  await open()
  const editing = value.tasks[0]
  props = { ...props, editing }
  await act(async () => root!.render(createElement(Harness, props)))
  db.tasks[0] = { ...db.tasks[0], title: '다른 기기 제목', revision: 9 }
  await run(async () => { await value.handleSaveTask({ ...editing, title: '고침' }, 'a') })
  await run(async () => { value.deleteTask(editing) })
  assert.deepEqual(db.tasks.map(t => t.title), ['다른 기기 제목'])
  await run(async () => { value.handleDeleteTask('a') })
  assert.equal(db.tasks.length, 0, '최신 내용이 보이는 목록에서는 지울 수 있다')
})

// 서버에는 저장되고 첫 응답만 잃는다.
function loseFirstAnswer(times = 1) {
  globalThis.fetch = async (input, init) => {
    const response = await server(input, init)
    if (times === 0 || init?.method !== 'PUT' || !response.ok) return response
    times--
    return new Response(null, { status: 503 })
  }
}
const twoSteps = () => task('a', { subtasks: [{ id: 's1', title: '1', completed: false }, { id: 's2', title: '2', completed: false }] })

test('응답만 잃은 변경 뒤에 다른 것을 바꿔도 앞의 변경이 풀리지 않는다', async () => {
  const cases: [string, () => unknown, () => unknown, (t: ServerTask) => unknown, unknown][] = [
    ['세부 단계 둘', () => value.handleToggleSubtask('a', 's1'), () => value.handleToggleSubtask('a', 's2'), t => t.subtasks.map(s => s.completed), [true, true]],
    ['별표와 완료', () => value.handleToggleStar('a'), () => value.handleToggleTask('a'), t => [t.starred, t.completed], [true, true]],
    ['세부 단계와 별표', () => value.handleToggleSubtask('a', 's1'), () => value.handleToggleStar('a'), t => [t.subtasks[0].completed, t.starred], [true, true]],
  ]
  for (const [name, first, second, read, expected] of cases) {
    db = { lists: [list], tasks: [twoSteps()] }
    await open()
    loseFirstAnswer()
    await run(first)
    await run(second)
    assert.deepEqual(read(db.tasks[0]), expected, name)
    assert.deepEqual(read(value.tasks[0]), expected, name + ' 화면')
    globalThis.fetch = server as typeof fetch
  }
})

test('목록에서 바꾼 것의 응답을 잃은 뒤 편집 창에서 저장해도 둘 다 남고, 되돌린 칸은 되돌린 대로 저장한다', async () => {
  db = { lists: [list], tasks: [task('a')] }
  await open()
  loseFirstAnswer()
  await run(() => value.handleToggleStar('a'))
  await edit({ title: '고친 제목' })
  assert.deepEqual([db.tasks[0].starred, db.tasks[0].title], [true, '고친 제목'])

  db = { lists: [list], tasks: [task('a')] }
  await open()
  const opened = value.tasks[0]
  loseFirstAnswer()
  await edit({ title: '잘못 쓴 제목' }, opened)
  await edit({ notes: '메모' }, opened)
  assert.deepEqual([db.tasks[0].title, db.tasks[0].notes], ['a', '메모'])
})

// 화면처럼 보이는 할 일로 편집 창을 열고, 그 창에서 바꾼 것만 고쳐 저장한다.
const openTask = () => run(() => dialogs.beginEditTask(value.shownTasks[0]))
const saveTask = (change: (opened: TaskItem) => Partial<TaskItem>) =>
  run(() => value.handleSaveTask({ ...dialogs.editingTask, ...change(dialogs.editingTask) }, 'a'))
const flip = (steps: TaskItem['subtasks'], id: string) => steps.map(s => s.id === id ? { ...s, completed: !s.completed } : s)
const steps = (t: ServerTask) => t.subtasks.map(s => s.id + (s.completed ? '✓' : ''))

test('목록에서 체크한 응답이 끊기거나 늦어도 편집 창에서 다른 단계를 체크할 때 풀리지 않는다', async () => {
  db = { lists: [list], tasks: [twoSteps()] }
  await open()
  loseFirstAnswer()
  await run(() => value.handleToggleSubtask('a', 's1'))
  await openTask()
  await saveTask(opened => ({ subtasks: flip(opened.subtasks, 's2') }))
  assert.deepEqual([steps(db.tasks[0]), steps(value.tasks[0])], [['s1✓', 's2✓'], ['s1✓', 's2✓']])

  globalThis.fetch = server as typeof fetch
  db = { lists: [list], tasks: [twoSteps()] }
  await open()
  held = method => method === 'PUT'
  await run(() => value.handleToggleSubtask('a', 's1'))
  await openTask()
  await release()
  await saveTask(opened => ({ subtasks: flip(opened.subtasks, 's2') }))
  assert.deepEqual([steps(db.tasks[0]), steps(value.tasks[0])], [['s1✓', 's2✓'], ['s1✓', 's2✓']])

  // 앞 창에서 같은 단계를 건드렸다가 버렸어도, 그 뒤에 목록에서 누른 체크는 남는다.
  db = { lists: [list], tasks: [twoSteps()] }
  await open()
  await openTask()
  broken = method => method === 'PUT'
  await saveTask(opened => ({ subtasks: flip(opened.subtasks, 's1') }))
  broken = () => false
  loseFirstAnswer()
  await run(() => value.handleToggleSubtask('a', 's1'))
  await openTask()
  await saveTask(opened => ({ subtasks: flip(opened.subtasks, 's2') }))
  assert.deepEqual([steps(db.tasks[0]), steps(value.tasks[0])], [['s1✓', 's2✓'], ['s1✓', 's2✓']])
})

test('응답을 잃은 편집 창에서 다시 바꾸면 마지막에 고른 대로 저장한다', async () => {
  db = { lists: [list], tasks: [twoSteps()] }
  await open()
  loseFirstAnswer()
  await openTask()
  const added = { id: 's3', title: '3', completed: false }
  await saveTask(opened => ({ subtasks: [...flip(opened.subtasks, 's2'), added] }))
  assert.deepEqual(steps(db.tasks[0]), ['s1', 's2✓', 's3'])
  await saveTask(opened => ({ subtasks: [opened.subtasks[1], { ...added, completed: true }] }))
  assert.deepEqual([steps(db.tasks[0]), steps(value.tasks[0])], [['s2', 's3✓'], ['s2', 's3✓']])

  // 목록에서 누른 별표도 창에서 켰다가 끄면 끈 대로 저장한다.
  globalThis.fetch = server as typeof fetch
  db = { lists: [list], tasks: [task('a')] }
  await open()
  loseFirstAnswer()
  await run(() => value.handleToggleStar('a'))
  await openTask()
  broken = method => method === 'GET'
  await saveTask(() => ({ starred: true }))
  broken = () => false
  await saveTask(() => ({ starred: false, notes: '메모' }))
  assert.deepEqual([db.tasks[0].starred, db.tasks[0].notes], [false, '메모'])
})

test('응답을 잃은 편집 창을 닫고 다시 열어 저장하면 버린 변경은 빠지고 보이는 대로 저장한다', async () => {
  for (const times of [1, 2]) {
    db = { lists: [list], tasks: [twoSteps(), task('b')] }
    await open()
    loseFirstAnswer(times)
    await openTask()
    for (let i = 0; i < times; i++) {
      await saveTask(opened => ({ title: '버린 제목', subtasks: [opened.subtasks[0], { id: 's3', title: '우유', completed: false }] }))
    }
    assert.deepEqual([db.tasks[0].title, steps(db.tasks[0])], ['버린 제목', ['s1', 's3']])
    await run(() => value.handleToggleStar('b'))
    await openTask()
    await saveTask(opened => ({ subtasks: [...flip(opened.subtasks, 's1'), { id: 's4', title: '우유', completed: false }] }))
    assert.deepEqual([db.tasks[0].title, steps(db.tasks[0])], ['a', ['s1✓', 's2', 's4']])
    assert.deepEqual([value.tasks[0].title, steps(value.tasks[0])], ['a', ['s1✓', 's2', 's4']])
  }
})

test('다른 언어 화면에서 예시 할 일을 고쳐도 고치지 않은 글은 원래 한국어로 저장한다', async t => {
  t.after(() => updatePreference('language', 'ko'))
  const sample = initialPlanner().tasks.find(item => item.notes && item.subtasks.length > 1)!
  const texts = (item: TaskItem | ServerTask) => [item.title, item.notes, ...item.subtasks.map(s => s.title)]
  for (const language of ['ja', 'en'] as const) {
    await loadLanguage(language)
    updatePreference('language', language)
    db = { lists: [list], tasks: [task('a', { title: sample.title, notes: sample.notes, subtasks: structuredClone(sample.subtasks) })] }
    await open()
    await openTask()
    assert.ok(texts(dialogs.editingTask).every((text, i) => text !== texts(sample)[i]), language + ' 창에는 번역문이 보인다')
    const [first] = sample.subtasks
    await saveTask(opened => ({ subtasks: flip(opened.subtasks, first.id) }))
    assert.deepEqual(texts(db.tasks[0]), texts(sample))
    assert.equal(db.tasks[0].subtasks[0].completed, !first.completed)

    // 응답을 잃어 다시 저장할 때도 같고, 직접 고친 글은 고친 대로 저장한다.
    loseFirstAnswer()
    await openTask()
    await saveTask(() => ({ title: 'New title' }))
    await saveTask(() => ({ title: 'New title', starred: true }))
    assert.deepEqual([texts(db.tasks[0]), db.tasks[0].starred], [['New title', ...texts(sample).slice(1)], true])
    globalThis.fetch = server as typeof fetch
  }
})

test('옮긴 저장의 응답을 잃고 닫은 사이 다른 기기에서 예전 목록을 지웠으면 옮겨진 목록에 이어 저장한다', async () => {
  const home: ServerTaskList = { id: 'home', title: '집', color: 'primary' }
  db = { lists: [list, home], tasks: [task('a')] }
  await open()
  loseFirstAnswer()
  await openTask()
  await saveTask(() => ({ listId: 'home' }))
  db.lists = [home]
  await openTask()
  await saveTask(() => ({ notes: '메모' }))
  assert.deepEqual([db.tasks[0].listId, db.tasks[0].notes, value.tasks[0].listId], ['home', '메모', 'home'])
})

test('다른 기기에서 새로 만든 목록으로 옮겨진 할 일은 충돌한 뒤 그 목록과 함께 보인다', async () => {
  db = { lists: [list], tasks: [task('a')] }
  await open()
  const opened = value.tasks[0]
  held = (method, path) => method === 'POST' && path === '/api/tasks/lists'
  await run(() => value.handleCreateList('만드는 중', 'primary'))
  const making = value.taskLists[1].id
  db.lists = [{ ...list, shared: true }, { id: 'new', title: '새 목록', color: 'secondary' }]
  db.tasks[0] = { ...db.tasks[0], listId: 'new', revision: 1 }
  await edit({ title: '고침' }, opened)
  assert.deepEqual(ids(value.taskLists), ['work', making, 'new'])
  assert.equal(value.taskLists[0].shared, true, '공유 표시도 최신이 된다')
  assert.equal(value.tasks[0].listId, 'new')
  assert.equal(db.tasks[0].title, 'a')
  await release()
  assert.deepEqual(ids(value.taskLists), ['work', making, 'new'])
})
