import assert from 'node:assert/strict'
import { after, afterEach, test } from 'node:test'
import { Window } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'
import type { NotificationList } from '../src/types.ts'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, localStorage: win.localStorage, React: await import('react'), IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: NotificationBell } = await vite.ssrLoadModule('/src/NotificationBell.tsx')
const { setCurrentUserId } = await vite.ssrLoadModule('/src/api.ts')
const { LEGACY_TASKS_KEY } = await vite.ssrLoadModule('/src/ui/data/serverTasks.ts')
const { todayKey } = await vite.ssrLoadModule('/src/dates.ts')
const originalFetch = globalThis.fetch
const startInterval = win.setInterval.bind(win)
let root: ReturnType<typeof createRoot>
let tick: () => Promise<void>
const calls: { path: string; background: boolean; body?: unknown }[] = []

function delayedList() {
  let resolve!: (data: NotificationList) => void
  const promise = new Promise<NotificationList>(done => { resolve = done })
  return { promise, resolve }
}

function list(unreadCount: number, ids: number[] = []): NotificationList {
  return {
    unreadCount,
    items: ids.map(id => ({ id, read: false, message: `알림 ${id}`, createdAt: '2026-12-13 12:00' })),
  }
}

const unreadCounts: number[] = []
const onUnread = (count: number) => { unreadCounts.push(count) }

async function render(...responses: (NotificationList | Promise<NotificationList> | null)[]) {
  unreadCounts.length = 0
  globalThis.fetch = async (url, options) => {
    calls.push({
      path: `${options?.method} ${url}`,
      background: new Headers(options?.headers).get('X-Planner-Background') === '1',
      body: options?.body ? JSON.parse(String(options.body)) : undefined,
    })
    const data = await responses.shift()
    return data ? Response.json(data) : new Response(null, { status: 503 })
  }
  win.setInterval = (callback, ms) => {
    assert.equal(ms, 60_000)
    tick = async () => { await callback() }
    return startInterval(callback, ms)
  }
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  await act(async () => root.render(createElement(NotificationBell, { onUnread })))
}

afterEach(async () => {
  await act(async () => root.unmount())
  doc.body.replaceChildren()
  globalThis.fetch = originalFetch
  setCurrentUserId(null)
  win.localStorage.clear()
  calls.length = 0
  Object.defineProperty(doc, 'visibilityState', { configurable: true, value: 'visible' })
})
after(async () => { await vite.close(); await win.happyDOM.close() })

const button = () => doc.querySelector('button')!
const toggle = () => act(async () => { button().click() })
const visibility = (value: 'hidden' | 'visible') => act(async () => {
  Object.defineProperty(doc, 'visibilityState', { configurable: true, value })
  doc.dispatchEvent(new win.Event('visibilitychange'))
})
function expectBadge(n: number) {
  const badge = button().querySelector('.bell-badge')
  assert.equal(badge !== null, n > 0)
  assert.equal(badge?.textContent, n > 0 ? (n > 99 ? '99+' : String(n)) : undefined)
  assert.equal(button().getAttribute('aria-label'), n ? `알림, 안 읽은 알림 ${n}개` : '알림')
  if (n) assert.equal(badge?.getAttribute('aria-hidden'), 'true')
}

test('0은 숨기고 1분마다 목록 길이가 아닌 실제 총수를 표시한다. 숨긴 탭은 복귀 즉시 갱신한다', async () => {
  await render(list(0), list(1), list(100), list(1234567), list(0))
  expectBadge(0)
  for (const count of [1, 100, 1234567]) {
    await act(tick)
    expectBadge(count)
  }
  await visibility('hidden')
  await act(tick)
  assert.equal(calls.length, 4)
  await visibility('visible')
  expectBadge(0)
  assert.equal(calls.length, 5)
  assert.ok(calls.every(call => call.path === 'GET /api/notifications' && call.background))
})

test('읽은 알림은 다시 열 때 접어 두고 새 알림 수에 넣지 않는다', async () => {
  const old = list(0, [1])
  old.items[0].read = true
  await render(old, old)
  await toggle()
  expectBadge(0)
  assert.equal(doc.querySelector('details')!.open, false)
  assert.match(doc.querySelector('summary')!.textContent, /읽은 알림 1개/)
  assert.equal(calls.length, 2)
})

test('연 목록에서 안 읽은 번호만 보내고 서버가 돌려준 남은 수를 유지한다', async () => {
  const shown = list(33, Array.from({ length: 30 }, (_, i) => 33 - i))
  await render(shown, shown, list(3), list(3, [3, 2, 1]))
  await toggle()
  expectBadge(3)
  assert.match(doc.querySelector('.bell-panel')!.textContent, /3개 더/)
  assert.equal(calls[1].background, false)
  assert.deepEqual(calls[2], {
    path: 'POST /api/notifications/read', background: false, body: { ids: shown.items.map(item => item.id) },
  })
  await act(tick)
  assert.equal(calls.length, 4)
  expectBadge(3)
})

test('열어 둔 목록의 새 알림은 자동 조회와 읽음 모두 세션을 연장하지 않는다', async () => {
  const incoming = list(1, [9, 8])
  incoming.items[1].read = true
  await render(list(0), list(0), incoming, list(0))
  await toggle()
  await act(tick)
  assert.match(doc.querySelector('.bell-list')!.textContent, /알림 9/)
  assert.equal(calls[2].background, true)
  assert.deepEqual(calls[3], { path: 'POST /api/notifications/read', background: true, body: { ids: [9] } })
  expectBadge(0)
})

test('종을 열고 응답 전에 탭을 숨기면 읽지 않는다. 복귀 후 새로 받은 목록만 읽는다', async () => {
  const pending = delayedList()
  await render(list(1), pending.promise, list(1, [8]), list(0))
  await toggle()
  await visibility('hidden')
  await act(async () => pending.resolve(list(1, [7])))
  assert.equal(calls.length, 2)
  expectBadge(1)
  await visibility('visible')
  assert.deepEqual(calls[3], { path: 'POST /api/notifications/read', background: true, body: { ids: [8] } })
  expectBadge(0)
})

test('자동 조회 중 탭을 숨기거나 목록을 닫아도 보지 않은 알림은 읽지 않는다', async () => {
  const pending = delayedList()
  await render(list(0), list(0), pending.promise, list(1, [9]))
  await toggle()
  await act(async () => { void tick() })
  await visibility('hidden')
  await act(async () => pending.resolve(list(1, [9])))
  assert.equal(calls.length, 3)
  await toggle()
  await visibility('visible')
  assert.equal(calls.length, 4)
  expectBadge(1)
})

test('읽음 실패 시 수를 임의로 줄이지 않고, 성공 뒤 늦은 이전 조회가 덮어쓰지 않는다', async () => {
  const pending = delayedList()
  const one = list(1, [9])
  await render(one, one, null, pending.promise, one, list(0))
  await toggle()
  expectBadge(1)
  await toggle()
  await act(async () => { void tick() })
  await toggle()
  expectBadge(0)
  await act(async () => pending.resolve(one))
  expectBadge(0)
})

for (const keepOpen of [true, false]) {
  test('숨긴 탭의 로컬 마감은 복귀 시 ' + (keepOpen ? '열린 패널에서만 읽는다' : '패널이 닫혔으면 미확인으로 남는다'), async () => {
    setCurrentUserId(7)
    await render(null, null, null)
    await toggle()
    await visibility('hidden')
    const seenKey = 'pentask_task_deadlines_seen_v1'
    const task = { id: 'new', listId: 'a', title: '새 마감', dueDate: todayKey() }
    win.localStorage.setItem(LEGACY_TASKS_KEY, JSON.stringify([{ ...task, title: '다른 계정 마감' }]))
    await act(async () => { win.dispatchEvent(new win.Event('storage')) })
    expectBadge(0)
    const marked: string[][] = []
    const fallback = { userId: 7, tasks: [task], seen: [], markSeen: (keys: string[]) => marked.push(keys) }
    await act(async () => root.render(createElement(NotificationBell, { fallback })))
    assert.equal(marked.length, 0)
    assert.equal(win.localStorage.getItem(seenKey), null)
    expectBadge(1)
    if (!keepOpen) await toggle()
    await visibility('visible')
    assert.equal(calls.length, 3)
    assert.ok(calls.every(call => call.path === 'GET /api/notifications'))
    if (keepOpen) {
      assert.match(doc.querySelector('.bell-panel')!.textContent, /새 마감/)
      assert.doesNotMatch(doc.querySelector('.bell-panel')!.textContent, /다른 계정 마감/)
      assert.equal(marked.length, 1)
      assert.match(marked[0][0], /^new:/)
      await act(async () => root.render(createElement(NotificationBell, { fallback: { ...fallback, seen: marked[0] } })))
      assert.equal(win.localStorage.getItem(seenKey), null)
      expectBadge(0)
    } else {
      assert.equal(doc.querySelector('.bell-panel'), null)
      assert.equal(marked.length, 0)
      assert.equal(win.localStorage.getItem(seenKey), null)
      expectBadge(1)
    }
  })
}

test('안 읽은 수를 메뉴 버튼에 알리고, 뒤로 가기로 메뉴가 닫히면 목록도 닫는다', async () => {
  await render(list(2), list(2, [1, 2]), list(0, []))
  assert.equal(unreadCounts.at(-1), 2)
  await toggle()
  assert.ok(doc.querySelector('.bell-panel'))
  assert.equal(unreadCounts.at(-1), 0)
  await act(async () => { win.dispatchEvent(new win.Event('popstate')) })
  assert.equal(doc.querySelector('.bell-panel'), null)
})

test('Esc는 알림 목록만 닫고 바깥 메뉴의 키 처리까지 가지 않는다', async () => {
  let outside = 0
  const listen = () => { outside++ }
  win.addEventListener('keydown', listen)
  await render(list(0), list(0, []))
  await toggle()
  assert.ok(doc.querySelector('.bell-panel'))
  await act(async () => { doc.body.dispatchEvent(new win.KeyboardEvent('keydown', { key: 'Escape', bubbles: true })) })
  win.removeEventListener('keydown', listen)
  assert.equal(doc.querySelector('.bell-panel'), null)
  assert.equal(outside, 0)
})

test('요약은 알림 한 건으로 표시하고 중요한 일정만 강조한다', async () => {
  const daily = list(1, [9])
  daily.items[0].summaryDate = '2032-12-24'
  daily.items[0].entries = [{ time: null, title: '휴가', important: false }, { time: '10:00', title: '면접', important: true }]
  await render(daily, daily, list(0))
  expectBadge(1)
  await toggle()
  const message = doc.querySelector('.bell-message')!.textContent
  assert.match(message, /12\/24 일정 2개/)
  assert.match(message, /종일휴가/)
  assert.match(message, /10:00★ 면접/)
  expectBadge(0)
})
