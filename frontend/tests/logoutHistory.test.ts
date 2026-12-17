import assert from 'node:assert/strict'
import { test } from 'node:test'
import { Window, type HTMLButtonElement, type HTMLInputElement, type HTMLElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

test('설정 로그아웃이 실패하면 창을 유지하고 성공 후 같은 회원으로 다시 들어오면 달력만 열린다', async t => {
  const win = new Window({ url: 'http://localhost/calendar?agenda=2026-12' })
  const doc = win.document
  Object.assign(globalThis, {
    window: win, document: doc, localStorage: win.localStorage, sessionStorage: win.sessionStorage,
    React: await import('react'), IS_REACT_ACT_ENVIRONMENT: true,
  })
  const alert = t.mock.fn()
  Object.assign(win, { alert })
  const vite = await createServer({
    configFile: false, optimizeDeps: { noDiscovery: true }, server: { middlewareMode: true, hmr: false, watch: null },
  })
  const { createRoot } = await import('react-dom/client')
  const root = createRoot(doc.body.appendChild(doc.createElement('div')))
  t.after(async () => {
    await act(async () => root.unmount())
    await vite.close()
    await win.happyDOM.close()
  })
  const user = { id: 2, nickname: '테스트', email: 'test@example.org', situation: 'STUDENT', useType: 'SOLO' }
  let allowLogout = false
  let loginCount = 0
  t.mock.method(globalThis, 'fetch', async (input: string) => {
    const url = new URL(input, win.location.href)
    switch (url.pathname) {
      case '/api/auth/me': return Response.json(user)
      case '/api/auth/logout': return allowLogout ? new Response(null, { status: 204 }) : new Response(null, { status: 503 })
      case '/api/auth/login': loginCount++; return Response.json(user)
      case '/api/auth/google/config': return Response.json({ enabled: false })
      case '/api/teams/me': return Response.json({ team: null })
      case '/api/calendar': return Response.json({ month: url.searchParams.get('month'), labels: [], dayLabels: [], schedules: [] })
      default: return new Response(null, { status: 404 })
    }
  })
  const waitFor = async (selector: string) => {
    const deadline = Date.now() + 8000
    while (!doc.querySelector(selector) && Date.now() < deadline) {
      await act(async () => { await new Promise(resolve => setTimeout(resolve, 10)) })
    }
    const node = doc.querySelector<HTMLInputElement>(selector)
    assert.ok(node, selector)
    return node
  }
  win.happyDOM.setInnerWidth(1280)
  const { default: App } = await vite.ssrLoadModule('/src/App.tsx')
  await act(async () => root.render(createElement(App)))
  await waitFor('#planner-sidebar')
  const settings = [...doc.querySelectorAll<HTMLInputElement>('#planner-sidebar button')].find(button => button.textContent.trim().endsWith('설정'))
  assert.ok(settings)
  await act(async () => settings.click())
  const logout = await waitFor('.settings-menu > button:last-child')
  assert.match(logout.textContent, /로그아웃/)
  const activePanel = () => (win.history.state as { planner?: { panel?: string | null } } | null)?.planner?.panel
  const before = win.history.length
  await act(async () => logout.click())
  assert.equal(alert.mock.callCount(), 0)
  const dialog = doc.querySelector<HTMLElement>('[role=alertdialog]')
  assert.ok(dialog)
  assert.ok(doc.querySelector('.settings-menu'))
  assert.equal(activePanel(), 'settings')
  await act(async () => { dialog.querySelector<HTMLButtonElement>('button[data-action=confirm]')!.click() })
  assert.equal(doc.querySelector('[role=alertdialog]'), null)
  allowLogout = true
  await act(async () => logout.click())
  await waitFor('.login-layout form')
  assert.ok(!activePanel())
  assert.equal(win.history.length, before)
  for (const [type, value] of [['email', user.email], ['password', 'mock-login']]) {
    const input = await waitFor('.login-layout input[type=' + type + ']')
    await act(async () => {
      Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(input, value)
      input.dispatchEvent(new win.InputEvent('input', { bubbles: true }))
    })
  }
  const submit = await waitFor('.login-layout button[type=submit]')
  await act(async () => submit.click())
  await waitFor('.planner-root header')
  assert.equal(loginCount, 1)
  assert.equal(win.location.search, '?agenda=2026-12')
  assert.equal(activePanel(), null)
  assert.ok(!doc.querySelector('.feature-shell, .settings-reauth'))
})
