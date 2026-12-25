import assert from 'node:assert/strict'
import { test, type TestContext } from 'node:test'
import { Window, type HTMLButtonElement, type HTMLInputElement, type HTMLElement, type HTMLTextAreaElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

async function openSettings(t: TestContext, before?: (win: Window) => Promise<void>, team: object | null = null) {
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
  const state = {
    allowLogout: false, loginCount: 0, logoutCount: 0, allStatus: 503, requests: [] as RequestInit[], signedOut: false,
    passwordChanges: 0,
    providers: [] as string[], unlinkStatus: 503, unlinks: [] as RequestInit[],
    deletions: [] as RequestInit[], deleteResponse: () => Promise.resolve(new Response(null, { status: 503 })),
  }
  t.mock.method(globalThis, 'fetch', async (input: string, init: RequestInit) => {
    const url = new URL(input, win.location.href)
    switch (url.pathname) {
      case '/api/auth/me': return state.signedOut ? new Response(null, { status: 401 }) : Response.json(user)
      case '/api/settings/password':
        state.passwordChanges++
        state.signedOut = true
        return new Response(null, { status: 204, headers: { 'X-Planner-Session-Ended': 'true' } })
      case '/api/teams/1/memo': return Response.json({ text: '회의실 3층', revision: 1 })
      case '/api/teams/calendar': return Response.json({ teamId: 1, teamName: '예시팀', month: url.searchParams.get('month'), members: [] })
      case '/api/auth/logout': state.logoutCount++; return new Response(null, { status: state.allowLogout ? 204 : 503 })
      case '/api/auth/login': state.loginCount++; return Response.json(user)
      case '/api/reauth': return Response.json(init.method === 'POST'
        ? { token: 'mock-proof', ttlMs: 600000 } : { emailAllowed: false, mailAvailable: false })
      case '/api/settings': return Response.json({
        socialLogins: { providers: state.providers, passwordRequired: false },
        user, emailNotify: false, mailAvailable: false, situations: [], useTypes: [], teamName: null,
        labels: [], otherLabel: { id: -1, name: '기타', color: 'gray', dayCount: 0, spoonReward: 2, spoonMin: 1, spoonMax: 5 },
        labelLimit: 10, labelNameMax: 10,
      })
      case '/api/settings/social/naver':
        state.unlinks.push(init)
        return new Response(null, { status: state.unlinkStatus })
      case '/api/settings/logout-all':
        state.requests.push(init)
        if (state.allStatus === 403) return Response.json({ code: 'REAUTH_REQUIRED' }, { status: 403 })
        return new Response(null, { status: state.allStatus })
      case '/api/account':
        state.deletions.push(init)
        return state.deleteResponse()
      case '/api/auth/google/config': return Response.json({ enabled: false })
      case '/api/teams/me': return Response.json({ team })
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
  await before?.(win)
  const settings = [...doc.querySelectorAll<HTMLInputElement>('#planner-sidebar button')].find(button => button.textContent.trim().endsWith('설정'))
  assert.ok(settings)
  await act(async () => settings.click())
  await waitFor('.settings-menu')
  const click = async (selector: string) => {
    const node = await waitFor(selector)
    await act(async () => node.click())
  }
  const verify = async () => {
    const input = await waitFor('.settings-reauth input[type=password]')
    assert.doesNotMatch(doc.body.textContent, /모든 기기에서 로그아웃|탈퇴 신청/)
    await act(async () => {
      Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(input, 'mock-login')
      input.dispatchEvent(new win.InputEvent('input', { bubbles: true }))
    })
    await click('.settings-reauth button[type=submit]')
    await waitFor('.settings-account .settings')
  }
  return { state, waitFor, doc, win, user, alert, vite, click, verify }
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
  const { state, waitFor, doc, vite, click, verify } = await openSettings(t)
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

test('미저장 팀 메모는 비밀번호 변경 전에 확인하며, 변경 후에는 다시 묻지 않고 면접 답을 남긴다', async t => {
  const type = (win: Window, node: HTMLElement, value: string) => act(async () => {
    Object.getOwnPropertyDescriptor(Object.getPrototypeOf(node), 'value')!.set!.call(node, value)
    node.dispatchEvent(new win.InputEvent('input', { bubbles: true }))
  })
  const team = { id: 1, name: '예시팀', members: [{ id: 2, nickname: '테스트' }] }
  const { doc, win, vite, waitFor, click, verify, state } = await openSettings(t, async win => {
    const button = [...win.document.querySelectorAll<HTMLButtonElement>('button[aria-pressed]')].find(b => b.textContent.includes('팀 달력'))
    await act(async () => button!.click())
    await act(async () => win.document.querySelector<HTMLButtonElement>('button[aria-label="일정 패널 펼치기"]')!.click())
    const memo = () => [...win.document.querySelectorAll<HTMLTextAreaElement>('textarea[aria-label="팀 고정 메모"]')].find(box => !box.disabled)
    for (let i = 0; i < 200 && !memo(); i++) await act(async () => { await new Promise(resolve => setTimeout(resolve, 10)) })
    assert.equal(memo()?.value, '회의실 3층')
    await type(win, memo()!, '저장하지 않은 팀 메모')
    assert.equal(memo()?.value, '저장하지 않은 팀 메모')
  }, team)
  const asked = t.mock.fn((_message: string) => false)
  Object.assign(win, { confirm: asked })
  win.sessionStorage.setItem('planner-draft:interview:2:1', 'dummy draft')
  await click('.settings-menu > .settings-row')
  await verify()
  const inputs = [...doc.querySelectorAll<HTMLInputElement>('.settings-account input[type=password]')]
  assert.equal(inputs.length, 3)
  for (const [i, value] of ['mock-login', 'mock-new-password', 'mock-new-password'].entries()) await type(win, inputs[i], value)
  const submit = () => act(async () => inputs[2].closest('form')!.querySelector<HTMLButtonElement>('button[type=submit], button')!.click())
  await submit()
  assert.equal(asked.mock.callCount(), 1)
  assert.match(asked.mock.calls[0].arguments[0], /저장하지 않은 메모/)
  assert.equal(state.passwordChanges, 0)
  assert.equal(state.signedOut, false)
  assert.equal((await vite.ssrLoadModule('/src/api.ts')).getCurrentUserId(), 2)
  assert.ok(doc.querySelector('.settings-account'))
  asked.mock.mockImplementation(() => true)
  await submit()
  await waitFor('.login-layout form')
  assert.match(doc.querySelector('.notice')!.textContent, /비밀번호를 변경했습니다. 새 비밀번호로 로그인해 주세요/)
  assert.equal(asked.mock.callCount(), 2)
  assert.equal(state.passwordChanges, 1)
  assert.equal(win.sessionStorage.getItem('planner-draft:interview:2:1'), 'dummy draft')
  assert.equal((await vite.ssrLoadModule('/src/api.ts')).getCurrentUserId(), null)
})

test('간편 로그인 해제는 확인한 계정으로 요청하고 204를 받아야 세션을 정리한다', async t => {
  const { state, waitFor, doc, vite, click, verify } = await openSettings(t)
  state.providers = ['naver']
  await click('.settings-menu > .settings-row')
  await verify()
  const unlink = async () => {
    await click('[aria-labelledby=social-logins-title] button')
    await click('[role=alertdialog] button[data-action=confirm]')
  }
  await unlink()
  const sent = state.unlinks[0]
  assert.equal(sent.method, 'DELETE')
  const headers = new Headers(sent.headers)
  assert.equal(headers.get('X-Settings-Proof'), 'mock-proof')
  assert.equal(headers.get('X-Planner-User'), '2')
  assert.equal(headers.get('X-Requested-With'), 'fetch')
  await click('[role=alertdialog] button[data-action=confirm]')
  assert.ok(doc.querySelector('.settings-account'))
  state.unlinkStatus = 204
  await unlink()
  await waitFor('.login-layout form')
  assert.match(doc.body.textContent, /간편 로그인 연결을 해제하고 모든 기기에서 로그아웃했어요/)
  assert.equal(state.unlinks.length, 2)
  assert.equal(state.logoutCount, 0)
  assert.equal((await vite.ssrLoadModule('/src/settingsProof.ts')).hasSettingsProof(), false)
  assert.equal((await vite.ssrLoadModule('/src/api.ts')).getCurrentUserId(), null)
})

const pendingDeletion = () => Response.json({
  status: 'PENDING_DELETION', graceDays: 15, requestedAt: '2026-12-24T20:00:37', scheduledFor: '2027-01-08T20:00:37.012345',
})

async function startDeletion(t: TestContext) {
  const settings = await openSettings(t)
  const { doc, user, click, verify, waitFor } = settings
  await click('.settings-menu > .settings-row')
  await verify()
  const ask = async () => {
    const button = await waitFor('.account-deletion button')
    assert.ok(button.disabled)
    assert.match(button.closest('section')!.textContent, /마지막 팀원이면 팀도 삭제/)
    await click('.account-deletion input[type=checkbox]')
    assert.equal(button.disabled, false)
    await click('.account-deletion button')
    assert.ok(doc.querySelector('[role=alertdialog]')!.textContent.includes(user.email))
    assert.match(doc.querySelector('[role=alertdialog]')!.textContent, /15일/)
    assert.equal(doc.activeElement, doc.querySelector('[role=alertdialog] button[data-action=cancel]'))
  }
  const confirm = () => click('[role=alertdialog] button[data-action=confirm]')
  return { ...settings, ask, confirm }
}

test('탈퇴를 취소하거나 확인 중 증명이 만료되면 서버로 보내지 않고, 실패나 잘못된 응답은 성공으로 처리하지 않는다', async t => {
  const { state, doc, vite, click, verify, ask, confirm } = await startDeletion(t)
  await ask()
  await click('[role=alertdialog] button[data-action=cancel]')
  await ask()
  const proof = await vite.ssrLoadModule('/src/settingsProof.ts')
  await act(async () => proof.expireSettingsProof())
  assert.equal(doc.querySelector('[role=alertdialog]'), null)
  assert.equal(state.deletions.length, 0)
  await verify()
  for (const reply of [
    () => Promise.reject(new TypeError('offline')),
    async () => Response.json({ status: 'PENDING_DELETION' }),
    async () => new Response(null, { status: 503 }),
  ]) {
    state.deleteResponse = reply
    await ask()
    await confirm()
    await confirm() // 실패 안내 닫기
    assert.ok(doc.querySelector('.account-deletion'))
    assert.ok(proof.hasSettingsProof())
  }
  state.deleteResponse = async () => Response.json({ code: 'REAUTH_REQUIRED' }, { status: 403 })
  await ask()
  await confirm()
  assert.equal(state.deletions.length, 4)
  assert.ok(doc.querySelector('.settings-reauth'))
  assert.equal(state.logoutCount, 0)
})

test('탈퇴 신청은 한 번만 전송하고, 세션과 초안을 지우고 다른 탭에 알린 뒤 서버가 정한 복구 기한을 보여 준다', async t => {
  const { state, doc, win, vite, waitFor, ask, confirm } = await startDeletion(t)
  const broadcast = t.mock.method(BroadcastChannel.prototype, 'postMessage')
  win.sessionStorage.setItem('planner-draft:interview:2:1', 'dummy draft')
  state.deleteResponse = async () => pendingDeletion()
  await ask()
  await confirm()
  await waitFor('.login-layout form')
  assert.match(doc.querySelector('.notice')!.textContent, /탈퇴를 신청했어요.*2027-01-08 20:00:37.*한국 시간/)
  assert.equal(state.deletions.length, 1)
  assert.equal(state.deletions[0].method, 'DELETE')
  const headers = new Headers(state.deletions[0].headers)
  assert.equal(headers.get('X-Settings-Proof'), 'mock-proof')
  assert.equal(headers.get('X-Planner-User'), '2')
  assert.equal(headers.get('X-Requested-With'), 'fetch')
  assert.equal(state.logoutCount, 0)
  assert.equal(state.requests.length, 0)
  assert.equal(win.sessionStorage.getItem('planner-draft:interview:2:1'), null)
  assert.deepEqual(broadcast.mock.calls.map(call => call.arguments), [['changed']])
  assert.equal((await vite.ssrLoadModule('/src/settingsProof.ts')).hasSettingsProof(), false)
  assert.equal((await vite.ssrLoadModule('/src/api.ts')).getCurrentUserId(), null)
})

test('탈퇴 응답을 기다리는 동안 계정이 바뀌면 새 계정은 로그인 상태를 유지한다', async t => {
  const { state, doc, vite, ask, confirm } = await startDeletion(t)
  const api = await vite.ssrLoadModule('/src/api.ts')
  let resolve!: (response: Response) => void
  const pending = new Promise<Response>(done => { resolve = done })
  state.deleteResponse = () => pending
  await ask()
  await confirm()
  assert.equal(state.deletions.length, 1)
  api.setCurrentUserId(3)
  await act(async () => resolve(pendingDeletion()))
  assert.equal(api.getCurrentUserId(), 3)
  assert.equal(doc.querySelector('.login-layout'), null)
  assert.equal(state.logoutCount, 0)
})
