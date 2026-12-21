import assert from 'node:assert/strict'
import test from 'node:test'
import { Window } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

test('수동 업데이트는 확인 시 새로고침하지 않고 통신 실패와 새 버전을 구분한다', async t => {
  const win = new Window({ url: 'http://localhost/' })
  Object.assign(globalThis, { window: win, document: win.document, IS_REACT_ACT_ENVIRONMENT: true })
  const { createRoot } = await import('react-dom/client')
  const vite = await createServer({ configFile: false, define: { __PLANNER_BUILD__: JSON.stringify('local · 4') },
    server: { middlewareMode: true, hmr: false, ws: false, watch: null } })
  const { ManualUpdate } = await vite.ssrLoadModule('/src/ManualUpdate.tsx')
  const root = createRoot(win.document.body.appendChild(win.document.createElement('main')))
  t.after(async () => { await act(async () => root.unmount()); await vite.close(); await win.happyDOM.close() })
  Object.defineProperty(globalThis, 'navigator', { configurable: true, value: { onLine: true } })
  let run = 0
  t.mock.method(globalThis, 'fetch', async (path: string, options: RequestInit) => {
    assert.equal(path, '/version.json')
    assert.equal(options.cache, 'no-store')
    if (!run) return new Response(null, { status: 503 })
    return Response.json({ short: 'local', run })
  })
  await act(async () => root.render(createElement(ManualUpdate)))
  for (const [value, expected] of [[0, /확인하지 못/], [4, /최신 버전/], [5, /지금 업데이트/]] as const) {
    run = value
    await act(async () => { win.document.querySelector('button')!.click() })
    assert.match(win.document.body.textContent, expected)
  }
})
