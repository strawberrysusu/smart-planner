// 실제 Google/계정/팝업에 접근하지 않는다. DOM, SDK, 서버 응답만 대체하고 실제 React 폼과 api()를 사용한다.
import assert from 'node:assert/strict'
import { after, afterEach, before, beforeEach, test } from 'node:test'
import { Window, type HTMLElement as TestElement } from 'happy-dom'
import { createServer } from 'vite'
import { act, createElement } from 'react'

const win = new Window({ url: 'http://localhost/', settings: { disableJavaScriptFileLoading: true } })
Object.assign(globalThis, { window: win, document: win.document, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const server = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: LoginForm } = await server.ssrLoadModule('/src/LoginForm.tsx')
const { default: GoogleAuth } = await server.ssrLoadModule('/src/GoogleAuth.tsx')
const { setCurrentUserId } = await server.ssrLoadModule('/src/api.ts')
const doc = win.document
const user = { id: 7, email: 'user@example.test', nickname: '회원', situation: null, useType: null }
const requests: { path: string; method: string; body: unknown; headers: Record<string, string> }[] = []
const configs: { nonce: string; callback: (response: {credential: string}) => void }[] = []
const realFetch = globalThis.fetch
let root: ReturnType<typeof createRoot>
let reply: (path: string) => Response | Promise<Response>
const json = (data: unknown, status = 200) => Response.json(data, { status })
const click = (text: string) => act(async () => {
  const button = [...doc.querySelectorAll('button')].find(node => node.textContent === text)
  assert.ok(button, `button: ${text}`)
  button.click()
})
const credential = (index: number) => act(async () => { configs[index].callback({ credential: 'mock-only' }) })
let loggedIn: unknown[]
const loginForm = () => act(async () => { root.render(createElement(LoginForm, { notice: '', onLoggedIn: (u: unknown) => loggedIn.push(u), onGoSignup() {} })) })
const linkPanel = () => act(async () => { root.render(createElement(GoogleAuth, { purpose: 'link', userId: 7 })) })
const sdk = { accounts: { id: {
  initialize(config: typeof configs[number]) { configs.push(config) },
  renderButton(host: TestElement) { host.appendChild(doc.createElement('iframe')) },
  // One Tap 진입은 테스트에서 실패해야 한다.
  prompt() { assert.fail('One Tap') },
} } }

before(() => {
  globalThis.fetch = (async (path, options) => {
    assert.ok(typeof path === 'string' && path.startsWith('/api/'), 'only first-party API')
    requests.push({ path, method: options?.method ?? 'GET', body: typeof options?.body === 'string' ? JSON.parse(options.body) : null,
      headers: (options?.headers ?? {}) as Record<string, string> })
    return reply(path)
  }) as typeof fetch
})
beforeEach(() => {
  setCurrentUserId(null)
  requests.length = configs.length = 0
  loggedIn = []
  Reflect.deleteProperty(win, 'google')
  doc.body.replaceChildren()
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  let n = 0
  reply = path => {
    if (path.endsWith('/config')) return json({ enabled: true, clientId: 'test-client' })
    if (path.endsWith('/status')) return json({ linked: false })
    if (path.endsWith('/nonce')) return json({ nonce: `mock-nonce-${++n}` })
    if (path.endsWith('/link')) return new Response(null, { status: 204 })
    if (path.endsWith('/login') || path.endsWith('/me')) return json(user)
    assert.fail(path)
  }
})
afterEach(async () => { await act(async () => { root.unmount() }); doc.head.replaceChildren() })
after(async () => { globalThis.fetch = realFetch; await server.close(); await win.happyDOM.close() })

test('설정이 꺼졌으면 SDK, nonce, Google 버튼 없이 비밀번호 로그인과 회원가입을 유지한다', async () => {
  reply = () => json({ enabled: false, clientId: '' })
  await loginForm()
  assert.deepEqual(requests.map(r => r.path), ['/api/auth/google/config'])
  assert.equal(doc.querySelector('script, iframe'), null)
  assert.doesNotMatch(doc.body.textContent, /Google/)
  assert.ok(doc.querySelector('input[type=password]'))
  assert.match(doc.body.textContent, /처음이면 회원가입/)
})

test('사용자가 버튼 표시를 누른 뒤에만 SDK 로드, 실패 후 재시도 가능', async () => {
  await loginForm()
  assert.equal(doc.querySelector('script'), null)
  let src = ''
  const head = doc.head
  const append = head.appendChild
  // 실제 script는 DOM에 넣지 않고 네트워크 실패만 전달한다.
  head.appendChild = node => {
    assert.ok(node instanceof win.HTMLScriptElement)
    src = node.src
    queueMicrotask(() => node.dispatchEvent(new win.Event('error')))
    return node
  }
  try { await click('Google로 계속하기') } finally { head.appendChild = append }
  assert.equal(src, 'https://accounts.google.com/gsi/client')
  assert.match(doc.querySelector('[role=alert]')?.textContent ?? '', /불러오지 못했어요/)
  Object.assign(win, { google: sdk })
  await click('다시 시도')
  assert.equal(configs.length, 1)
  assert.ok(doc.querySelector('iframe'))
})

test('popup/nonce와 최신 로그인 유지 선택을 쓰며 중복 콜백은 한 번만 제출한다', async () => {
  Object.assign(win, { google: sdk })
  await loginForm()
  assert.equal(configs.length, 0)
  await click('Google로 계속하기')
  assert.deepEqual({ ...configs[0], callback: null }, { client_id: 'test-client', nonce: 'mock-nonce-1', ux_mode: 'popup', auto_select: false, button_auto_select: false, callback: null })
  const remember = doc.querySelector('input[type=checkbox]')
  assert.ok(remember instanceof win.HTMLInputElement)
  assert.equal(remember.checked, true)
  await act(async () => { remember.click() })
  await credential(0); await credential(0)
  assert.deepEqual(requests.map(r => r.body), [null, {purpose: 'login'}, {credential: 'mock-only', rememberMe: false}])
  assert.deepEqual(requests.map(r => r.method), ['GET', 'POST', 'POST'])
  assert.ok(requests.every(r => r.headers['X-Requested-With'] === 'fetch' && !r.headers['X-Planner-User']))
  assert.deepEqual(loggedIn, [user])
})

test('인증 후 설정에서만 link 요청을 보내며 실패 재시도는 다른 nonce를 사용한다', async () => {
  setCurrentUserId(7); Object.assign(win, { google: sdk })
  const normal = reply
  let attempts = 0
  reply = path => path.endsWith('/link') && attempts++ === 0 ? json({ message: '이메일이 일치하지 않아요.', code: 'GOOGLE_LINK_CONFLICT' }, 409) : normal(path)
  await linkPanel(); await click('Google 계정 연결하기'); await credential(0)
  assert.match(doc.querySelector('[role=alert]')?.textContent ?? '', /이메일이 일치하지 않아요/)
  await click('다시 시도'); await credential(1)
  assert.deepEqual(requests.map(r => r.body), [null, null, {purpose: 'link'}, {credential: 'mock-only'}, {purpose: 'link'}, {credential: 'mock-only'}])
  assert.ok(requests.every(r => r.headers['X-Planner-User'] === '7' && r.headers['X-Requested-With'] === 'fetch'))
  assert.notEqual(configs[0].nonce, configs[1].nonce)
  assert.match(doc.body.textContent, /Google 계정이 연결되어 있어요/)
})

test('낡은 버튼, 바뀐 계정, 떠난 화면의 팝업은 요청을 보내지 않는다', async () => {
  setCurrentUserId(7); Object.assign(win, { google: sdk })
  await linkPanel(); await click('Google 계정 연결하기'); await click('버튼 새로 불러오기')
  await credential(0)
  setCurrentUserId(8); await credential(1)
  setCurrentUserId(7); await click('버튼 새로 불러오기')
  await act(async () => { root.render(null) }); await credential(2)
  assert.equal(requests.filter(r => r.path.endsWith('/link')).length, 0)
})

test('link 인증 오류는 기존 세션을 확인하되 일회용 credential을 재전송하지 않는다', async () => {
  setCurrentUserId(7); Object.assign(win, { google: sdk })
  const normal = reply
  reply = path => path.endsWith('/link') ? json({ message: '다시 인증해 주세요.' }, 401) : normal(path)
  await linkPanel(); await click('Google 계정 연결하기'); await credential(0)
  assert.deepEqual(requests.map(r => r.path.split('/').pop()), ['config', 'status', 'nonce', 'link', 'me'])
  assert.match(doc.querySelector('[role=alert]')?.textContent ?? '', /다시 인증/)
})

test('설정 재방문 시 연결 여부를 회원 헤더·background로 확인하고 이미 연결됐으면 버튼을 만들지 않는다', async () => {
  setCurrentUserId(7)
  const normal = reply
  reply = path => path.endsWith('/status') ? json({ linked: true }) : normal(path)
  await linkPanel()
  assert.deepEqual(requests.map(r => r.path.split('/').pop()), ['config', 'status'])
  assert.equal(requests[1].headers['X-Planner-Background'], '1')
  assert.equal(requests[1].headers['X-Planner-User'], '7')
  assert.match(doc.body.textContent, /Google 계정이 연결되어 있어요/)
  assert.equal(doc.querySelector('button, script, iframe'), null)
})

test('인증된 설정에서도 기능 미설정이면 상태 확인이나 SDK 요청 없이 숨긴다', async () => {
  setCurrentUserId(7)
  reply = () => json({ enabled: false, clientId: '' })
  await linkPanel()
  assert.deepEqual(requests.map(r => r.path.split('/').pop()), ['config'])
  assert.equal(doc.body.textContent, '')
})
