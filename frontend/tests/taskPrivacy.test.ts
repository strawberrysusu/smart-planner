import assert from 'node:assert/strict'
import { after, afterEach, test } from 'node:test'
import { Window, type HTMLElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'
import { openPlannerStore } from '../src/plannerStorage.ts'
import { todayKey } from '../src/dates.ts'
import { LEGACY_LISTS_KEY, LEGACY_TASKS_KEY, LEGACY_TASK_OWNER_KEY, toTaskItem, toTaskList } from '../src/ui/data/serverTasks.ts'

const win = new Window({ url: 'http://localhost/calendar' })
win.happyDOM.setInnerWidth(1280)
const doc = win.document
const storage = win.localStorage
const originalFetch = globalThis.fetch
Object.assign(globalThis, {
  window: win, document: doc, localStorage: storage, sessionStorage: win.sessionStorage,
  React: await import('react'), IS_REACT_ACT_ENVIRONMENT: true,
})
const { createRoot } = await import('react-dom/client')
const vite = await createServer({
  configFile: false, optimizeDeps: { noDiscovery: true }, server: { middlewareMode: true, hmr: false, watch: null },
})
const { default: App } = await vite.ssrLoadModule('/src/App.tsx')
let root: ReturnType<typeof createRoot> | undefined
const key = { userId: 71, key: btoa('x'.repeat(32)) }
const list = { id: 'work', title: '개인 목록 7Z', color: 'primary' }
const task = {
  revision: 0,
  id: 'work-77', listId: list.id, title: '면담 준비 7Z', notes: '개인 메모 7Z', dueDate: todayKey(),
  layer: 'focus', spoons: 1, completed: false, starred: false, createdAt: Date.now(),
  subtasks: [{ id: 'sub-2', title: '개인 질문 7Z', completed: false }],
}
const board = { lists: [list], tasks: [task] }
const empty = { lists: [], tasks: [] }
const privateData = () => openPlannerStore(key.userId, key, storage)

async function unmount() {
  if (root) await act(async () => root!.unmount())
  root = undefined
  doc.body.replaceChildren()
}
afterEach(async () => {
  await unmount()
  storage.clear()
  win.sessionStorage.clear()
  globalThis.fetch = originalFetch
  win.history.replaceState(null, '', '/calendar')
})
after(async () => { await vite.close(); await win.happyDOM.close() })

async function waitUntil(check: () => boolean | Promise<boolean>, reason: string) {
  const end = Date.now() + 8000
  while (Date.now() < end) {
    await act(async () => { await new Promise(done => setTimeout(done, 10)) })
    if (await check()) return
  }
  assert.fail(reason)
}

async function start(options: { noKey?: boolean; tasks?: (method: string, path: string) => Response } = {}) {
  globalThis.fetch = async (input, init) => {
    const url = new URL(String(input), win.location.href)
    if (url.pathname.startsWith('/api/tasks')) {
      return options.tasks?.(init?.method ?? 'GET', url.pathname) ?? Response.json(board)
    }
    switch (url.pathname) {
      case '/api/auth/me':
        return Response.json({ id: key.userId, nickname: '회원', email: 'test@example.org', situation: 'STUDENT', useType: 'SOLO' })
      case '/api/auth/logout': return new Response(null, { status: 204 })
      case '/api/auth/google/config': return Response.json({ enabled: false })
      case '/api/auth/local-key': return options.noKey ? new Response(null, { status: 503 }) : Response.json(key)
      case '/api/notifications': return new Response(null, { status: 503 })
      case '/api/teams/me': return Response.json({ team: null })
      case '/api/recommend': return Response.json({ ready: true, categories: [], itemLimit: 30, titleMax: 30 })
      case '/api/calendar': return Response.json({ month: url.searchParams.get('month'), labels: [], dayLabels: [], schedules: [] })
      default: return new Response(null, { status: 404 })
    }
  }
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  await act(async () => root!.render(createElement(App)))
  await waitUntil(() => !!doc.querySelector('#planner-sidebar .material-symbols-outlined'), '달력 열기')
}

function assertPrivate() {
  for (const area of [storage, win.sessionStorage]) {
    for (let i = 0; i < area.length; i++) {
      const item = area.key(i)!
      const raw = item + area.getItem(item)
      for (const secret of [list.title, task.title, task.notes, task.subtasks[0].title, task.id]) {
        assert.ok(!raw.includes(secret), item + '에 할 일 원문이 남음')
      }
    }
  }
  for (const item of [LEGACY_TASKS_KEY, LEGACY_LISTS_KEY, LEGACY_TASK_OWNER_KEY, 'pentask_task_deadlines_seen_v1']) {
    assert.equal(storage.getItem(item), null, item)
  }
}

function seedOldCopy(owner: string) {
  storage.setItem(LEGACY_TASK_OWNER_KEY, owner)
  storage.setItem(LEGACY_LISTS_KEY, JSON.stringify([toTaskList(list)]))
  storage.setItem(LEGACY_TASKS_KEY, JSON.stringify([toTaskItem(task)]))
  storage.setItem('pentask_task_deadlines_seen_v1', JSON.stringify([task.id + ':' + task.dueDate]))
}

async function checkDeadline() {
  await waitUntil(() => !!doc.querySelector('.bell button'), '알림 버튼')
  await act(async () => doc.querySelector<HTMLElement>('.bell button')!.click())
  await waitUntil(() => !!doc.querySelector('.bell-panel')?.textContent.includes(task.title), '알림 장애 중 마감 표시')
}

test('서버에서 읽은 할 일과 마감은 암호화해서만 저장하고 로그아웃할 때도 평문으로 남기지 않는다', async () => {
  seedOldCopy(String(key.userId))
  storage.setItem('unrelated', '건드리지 말 것')
  await start()
  await waitUntil(async () => (await privateData()).initial.tasks[0]?.title === task.title, '개인 저장소에 백업')
  assertPrivate()
  await checkDeadline()
  await waitUntil(async () => (await privateData()).initial.seenTaskDeadlines?.length === 1, '읽음 표시 암호화')
  assertPrivate()
  const settings = [...doc.querySelectorAll<HTMLElement>('#planner-sidebar button')].find(b => b.textContent.trim().endsWith('설정'))!
  await act(async () => settings.click())
  await waitUntil(() => !!doc.querySelector('.settings-menu'), '설정 열기')
  await act(async () => doc.querySelector<HTMLElement>('.settings-menu > button:last-child')!.click())
  await waitUntil(() => !!doc.querySelector('.login-layout form'), '로그아웃')
  assertPrivate()
  assert.equal(storage.getItem('unrelated'), '건드리지 말 것')
})

test('저장 키를 못 받아도 메모리의 마감은 보이며 평문 사본을 새로 만들지 않는다', async () => {
  await start({ noKey: true })
  await checkDeadline()
  assertPrivate()
})

test('알림과 할 일 서버가 모두 끊겨도 내 암호화본만 사용하고, 다른 계정의 이전 자료를 가져오거나 지우지 않는다', async () => {
  const store = await privateData()
  await store.save({ ...store.initial, tasks: [toTaskItem(task)], taskLists: [toTaskList(list)] })
  seedOldCopy('72')
  const foreign = JSON.stringify([{ ...task, title: '다른 회원 할 일' }])
  storage.setItem(LEGACY_TASKS_KEY, foreign)
  await start({ tasks: () => new Response(null, { status: 503 }) })
  await checkDeadline()
  assert.ok(!doc.body.textContent.includes('다른 회원 할 일'))
  assert.equal(storage.getItem(LEGACY_TASKS_KEY), foreign)
  assert.equal(storage.getItem(LEGACY_TASK_OWNER_KEY), '72')
})

test('최초 업로드가 일부 실패해도 암호화본을 덮지 않고 다음 로그인에 남은 할 일을 보낸다', async () => {
  const store = await privateData()
  await store.save({ ...store.initial, tasks: [toTaskItem(task)], taskLists: [toTaskList(list)] })
  const calls: string[] = []
  let staged: ReturnType<typeof privateData> | undefined
  await start({ tasks: (method, path) => {
    calls.push(method + ' ' + path)
    if (method === 'GET') return Response.json(empty)
    staged ??= privateData()
    return path.endsWith('/lists') ? Response.json(list) : new Response(null, { status: 503 })
  } })
  await waitUntil(() => calls.includes('POST /api/tasks'), '첫 전송 시도')
  assert.ok(staged)
  assert.equal((await staged).initial.pendingTaskUpload, true)
  assert.ok(doc.body.textContent.includes('새로고침하면 이어서 옮겨요'))
  await checkDeadline()
  assert.equal((await privateData()).initial.tasks[0].title, task.title)
  await unmount()
  let uploaded = false
  const retried: string[] = []
  await start({ tasks: (method, path) => {
    if (method === 'GET') return Response.json(uploaded ? board : { lists: [list], tasks: [] })
    retried.push(path)
    if (path === '/api/tasks') uploaded = true
    return Response.json(uploaded ? task : list)
  } })
  await waitUntil(() => uploaded, '빠진 할 일만 다시 전송')
  assert.deepEqual(retried, ['/api/tasks'])
  await waitUntil(async () => !(await privateData()).initial.pendingTaskUpload, '완료된 이전 표시 해제')
  await checkDeadline()
  assertPrivate()
})

test('저장 키가 없을 때 빈 서버에 예시를 올리지 않고 다음 로그인에 계정별 자료를 옮긴다', async () => {
  const store = await privateData()
  await store.save({ ...store.initial, tasks: [toTaskItem(task)], taskLists: [toTaskList(list)] })
  let uploaded = false
  const sent: string[] = []
  const tasks = (method: string, path: string) => {
    if (method === 'GET') return Response.json(uploaded ? board : empty)
    sent.push(path)
    if (path === '/api/tasks') uploaded = true
    return Response.json(uploaded ? task : list)
  }
  await start({ noKey: true, tasks })
  await act(async () => doc.querySelector<HTMLElement>('header button[aria-label="할 일"]')!.click())
  await waitUntil(() => doc.body.textContent.includes('기존 할 일을 확인할 때까지'), '빈 서버에서 목록 생성 보류')
  const add = () => [...doc.querySelectorAll('main button')].find(b => b.textContent.trim().endsWith('새 목록'))
  await waitUntil(() => !!add(), '할 일 목록 로딩 완료')
  assert.ok(add()!.hasAttribute('disabled'))
  assert.deepEqual(sent, [])
  await unmount()
  await start({ tasks })
  await waitUntil(() => uploaded, '키 복구 뒤 서버로 전송')
  assert.deepEqual(sent, ['/api/tasks/lists', '/api/tasks'])
  await checkDeadline()
  assertPrivate()
})

test('서버가 쓰기에 성공했다고 해도 재조회에서 빠진 할 일은 원본과 재시도 표시를 유지한다', async () => {
  const store = await privateData()
  await store.save({ ...store.initial, tasks: [toTaskItem(task)], taskLists: [toTaskList(list)] })
  await start({ tasks: (method, path) => method === 'GET' ? Response.json(empty)
    : Response.json(path.endsWith('/lists') ? list : task) })
  await checkDeadline()
  const saved = (await privateData()).initial
  assert.equal(saved.pendingTaskUpload, true)
  assert.equal(saved.tasks[0].notes, task.notes)
  assertPrivate()
})

test('같은 제목이라도 하위 할 일이 다르면 옛 사본은 암호화해서 분리하고 현재 목록과 섞지 않는다', async () => {
  const older = JSON.stringify([{ ...toTaskItem(task), subtasks: [{ ...task.subtasks[0], title: '예전 내용 9Z' }] }])
  seedOldCopy(String(key.userId))
  storage.setItem(LEGACY_TASKS_KEY, older)
  await start()
  await waitUntil(async () => (await privateData()).initial.tasks[0]?.title === task.title, '서버 자료 보관')
  await checkDeadline()
  assertPrivate()
  assert.ok(!doc.body.textContent.includes('예전 내용 9Z'))
  assert.ok(!JSON.stringify(storage).includes('예전 내용 9Z'))
  const saved = (await privateData()).initial
  assert.equal(saved.recoveredTaskCopies?.[0].tasks, older)
  assert.equal(saved.tasks[0].subtasks[0].title, task.subtasks[0].title)
})

test('지난 날을 보다가 연 회복 미션은 오늘 할 일로 넣는다', async () => {
  win.history.replaceState(null, '', '/calendar?month=2026-01&selected=2026-01-05')
  await start()
  await waitUntil(async () => (await privateData()).initial.tasks[0]?.title === task.title, '할 일 읽기')
  await act(async () => doc.querySelector<HTMLElement>('button[aria-label="회복 미션"]')!.click())
  await waitUntil(() => !!doc.querySelector('.rw-recovery-date'), '회복 미션 열기')
  const [, month, day] = todayKey().split('-').map(Number)
  assert.ok(doc.querySelector('.rw-recovery-date')!.textContent.startsWith(`${month}월 ${day}일 (`))
})
