import assert from 'node:assert/strict'
import { test, type TestContext } from 'node:test'
import { Window, type HTMLButtonElement, type HTMLInputElement, type HTMLElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

async function openSettings(t: TestContext) {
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
  const state = { allowLogout: false, loginCount: 0, logoutCount: 0, allStatus: 503, requests: [] as RequestInit[] }
  t.mock.method(globalThis, 'fetch', async (input: string, init: RequestInit) => {
    const url = new URL(input, win.location.href)
    switch (url.pathname) {
      case '/api/auth/me': return Response.json(user)
      case '/api/auth/logout': state.logoutCount++; return new Response(null, { status: state.allowLogout ? 204 : 503 })
      case '/api/auth/login': state.loginCount++; return Response.json(user)
      case '/api/reauth': return Response.json(init.method === 'POST'
        ? { token: 'mock-proof', ttlMs: 600000 } : { emailAllowed: false, mailAvailable: false })
      case '/api/settings': return Response.json({
        user, emailNotify: false, mailAvailable: false, situations: [], useTypes: [], teamName: null,
        labels: [], otherLabel: { id: -1, name: '기타', color: 'gray', dayCount: 0, spoonReward: 2, spoonMin: 1, spoonMax: 5 },
        labelLimit: 10, labelNameMax: 10,
      })
      case '/api/settings/logout-all':
        state.requests.push(init)
        if (state.allStatus === 403) return Response.json({ code: 'REAUTH_REQUIRED' }, { status: 403 })
        return new Response(null, { status: state.allStatus })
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
  await waitFor('.settings-menu')
  return { state, waitFor, doc, win, user, alert, vite }
}

test('설정 로그아웃이 실패하면 창을 유지하고 성공 후 같은 회원으로 다시 들어오면 달력만 열린다', async t => {
  const { state, waitFor, doc, win, user, alert } = await openSettings(t)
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
  state.allowLogout = true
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
  assert.equal(state.loginCount, 1)
  assert.equal(state.logoutCount, 2)
  assert.equal(state.requests.length, 0)
  assert.equal(win.location.search, '?agenda=2026-12')
  assert.equal(activePanel(), null)
  assert.ok(!doc.querySelector('.feature-shell, .settings-reauth'))
})

test('모든 기기 로그아웃은 본인 확인 후에만 가능하고 취소·오류·증명 만료를 성공으로 처리하지 않는다', async t => {
  const { state, waitFor, doc, win, vite } = await openSettings(t)
  const click = async (selector: string) => {
    const node = await waitFor(selector)
    await act(async () => node.click())
  }
  const verify = async () => {
    const input = await waitFor('.settings-reauth input[type=password]')
    assert.doesNotMatch(doc.body.textContent, /모든 기기에서 로그아웃/)
    await act(async () => {
      Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(input, 'mock-login')
      input.dispatchEvent(new win.InputEvent('input', { bubbles: true }))
    })
    await click('.settings-reauth button[type=submit]')
    await waitFor('.settings-account .settings')
  }
  const request = async (choice: 'cancel' | 'confirm') => {
    const button = [...doc.querySelectorAll<HTMLButtonElement>('.settings-account button')]
      .find(b => b.textContent.trim() === '모든 기기에서 로그아웃')
    assert.ok(button)
    await act(async () => button.click())
    assert.match(doc.querySelector('[role=alertdialog]')!.textContent, /이 기기도 로그아웃/)
    await click('[role=alertdialog] button[data-action=' + choice + ']')
  }
  await click('.settings-menu > .settings-row')
  await verify()
  await request('cancel')
  assert.equal(state.requests.length, 0)
  await request('confirm')
  const sent = state.requests[0]
  assert.equal(sent.method, 'POST')
  const headers = new Headers(sent.headers)
  assert.equal(headers.get('X-Settings-Proof'), 'mock-proof')
  assert.equal(headers.get('X-Planner-User'), '2')
  assert.equal(headers.get('X-Requested-With'), 'fetch')
  await click('[role=alertdialog] button[data-action=confirm]')
  assert.ok(doc.querySelector('.settings-account'))
  state.allStatus = 403
  await request('confirm')
  await verify()
  state.allStatus = 204
  await request('confirm')
  await waitFor('.login-layout form')
  assert.match(doc.body.textContent, /모든 기기에서 로그아웃했습니다/)
  assert.equal(state.requests.length, 3)
  assert.equal(state.logoutCount, 0)
  assert.equal((await vite.ssrLoadModule('/src/settingsProof.ts')).hasSettingsProof(), false)
  assert.equal((await vite.ssrLoadModule('/src/api.ts')).getCurrentUserId(), null)
})
