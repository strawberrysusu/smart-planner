import assert from 'node:assert/strict'
import { after, afterEach, test } from 'node:test'
import { Window, type HTMLInputElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/calendar' })
const doc = win.document
Object.assign(globalThis, {
  window: win, document: doc, localStorage: win.localStorage, sessionStorage: win.sessionStorage,
  React: await import('react'), IS_REACT_ACT_ENVIRONMENT: true,
})
const { createRoot } = await import('react-dom/client')
const vite = await createServer({
  configFile: false, optimizeDeps: { noDiscovery: true }, server: { middlewareMode: true, hmr: false, watch: null },
})
const { default: App } = await vite.ssrLoadModule('/src/App.tsx')
const api = await vite.ssrLoadModule('/src/api.ts')
const originalFetch = globalThis.fetch
const route = '/calendar?week=2026-12-21'
const input = () => doc.querySelector<HTMLInputElement>('input[aria-label="검색어"]')
const searches: [string | null, string | null][] = []
let root: ReturnType<typeof createRoot>
let account: number | null

async function waitFor(check: () => boolean) {
  const deadline = Date.now() + 8000
  while (!check() && Date.now() < deadline) {
    await act(async () => { await new Promise(resolve => setTimeout(resolve, 10)) })
  }
  assert.ok(check())
}

async function open(owner?: number) {
  account = 2
  win.history.replaceState(owner ? { planner: { owner, index: 0 } } : null, '', route + '&search=sample')
  globalThis.fetch = async (path, init) => {
    const url = new URL(String(path), win.location.href)
    switch (url.pathname) {
      case '/api/auth/me': return account === null ? new Response(null, { status: 401 })
        : Response.json({ id: account, nickname: '테스트', email: 'test@example.org', situation: 'STUDENT', useType: 'SOLO' })
      case '/api/teams/me': return Response.json({ team: null })
      case '/api/calendar': return Response.json({ month: url.searchParams.get('month'), labels: [], dayLabels: [], schedules: [] })
      case '/api/calendar/search':
        searches.push([new Headers(init?.headers).get('X-Planner-User'), url.searchParams.get('q')])
        return Response.json({ items: [], hasNext: false })
      default: return new Response(null, { status: 404 })
    }
  }
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  await act(async () => root.render(createElement(App)))
  await waitFor(() => !!doc.querySelector('.planner-root header'))
}

async function recheck(id: number | null) {
  account = id
  await act(async () => { win.dispatchEvent(new win.Event('online')) })
  await waitFor(() => api.getCurrentUserId() === id)
}

async function assertNoSearch() {
  assert.equal(win.location.pathname + win.location.search, route)
  assert.equal(input(), null)
  await act(async () => { await new Promise(resolve => setTimeout(resolve, 260)) })
  assert.deepEqual(searches, [])
}

afterEach(async () => {
  await act(async () => root.unmount())
  globalThis.fetch = originalFetch
  api.setCurrentUserId(null)
  searches.length = 0
  doc.body.replaceChildren()
})
after(async () => { await vite.close(); await win.happyDOM.close() })

test('직접 연 검색 주소는 동작하고 다른 탭에서 계정이 바뀌면 이전 검색어를 다시 보내지 않는다', async () => {
  await open()
  await waitFor(() => searches.length > 0)
  assert.deepEqual(searches.splice(0), [['2', 'sample']])
  await recheck(3)
  await assertNoSearch()
})

test('같은 계정으로 새로고침하면 검색을 복원하고 로그아웃 후 재로그인하면 비운다', async () => {
  await open(2)
  await waitFor(() => input()?.value === 'sample')
  await recheck(null)
  await waitFor(() => !!doc.querySelector('.login-layout form'))
  assert.equal(win.location.pathname + win.location.search, route)
  searches.length = 0
  await recheck(3)
  await waitFor(() => !!doc.querySelector('.planner-root header'))
  await assertNoSearch()
})

test('이전 회원의 검색 기록은 새로고침과 뒤로 가기 모두 주소와 검색창에서 지운다', async () => {
  win.history.replaceState({ planner: { owner: 1, index: 0 } }, '', route + '&search=older')
  win.history.pushState(null, '', route)
  await open(1)
  await assertNoSearch()
  await act(async () => win.history.back())
  await assertNoSearch()
})
