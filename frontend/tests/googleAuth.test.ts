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
function pendingReply() {
  let resolve!: (response: Response) => void
  const promise = new Promise<Response>(done => { resolve = done })
  return { promise, resolve }
}
const googleName = 'Google로 로그인'
const configPath = '/api/auth/google/config'
const offMessage = '지금은 Google 로그인을 사용할 수 없어요. 이메일로 로그인해 주세요.'
const buttons = () => [...doc.querySelectorAll('button')]
const buttonName = (b: ReturnType<typeof buttons>[number]) => (b.getAttribute('aria-label') ?? b.textContent).trim()
const button = (name: string | RegExp) => {
  const matches = buttons().filter(b => typeof name === 'string' ? buttonName(b) === name : name.test(buttonName(b)))
  assert.equal(matches.length, 1, String(name))
  return matches[0]
}
const click = (name: string | RegExp) => act(async () => { button(name).click() })
// DOM 읽기 순서가 이메일 제출 → Google 진입점 → 회원가입인지 확인한다.
const entry = () => {
  const google = button(googleName)
  const ordered = buttons()
  const submit = ordered.find(b => b.type === 'submit')
  assert.ok(submit)
  assert.equal(google.type, 'button')
  assert.ok(ordered.indexOf(submit) < ordered.indexOf(google))
  assert.ok(ordered.indexOf(google) < ordered.indexOf(button(/회원가입/)))
  return google
}
const changeInput = (type: 'email' | 'password', value: string) => act(async () => {
  const input = doc.querySelector('input[type=' + type + ']')
  assert.ok(input instanceof win.HTMLInputElement)
  Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(input, value)
  input.dispatchEvent(new win.Event('input', { bubbles: true }))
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
  // Happy DOM은 런타임 DOM을 제공하지만 React의 lib.dom 타입과는 별도다.
  root = createRoot(doc.body.appendChild(doc.createElement('div')) as unknown as Element)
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

test('설정을 기다릴 때와 꺼졌을 때 Google 진입점을 같은 순서에 비활성으로 표시한다', async () => {
  const pending = pendingReply()
  reply = () => pending.promise
  await loginForm()
  assert.equal(entry().disabled, true)
  assert.match(doc.body.textContent, /확인|불러오|준비/)
  await click(googleName)
  assert.deepEqual(requests.map(r => r.path), [configPath])
  assert.equal(doc.querySelector('script, iframe'), null)
  await act(async () => { pending.resolve(json({ enabled: false, clientId: null })) })
  assert.equal(entry().disabled, true)
  assert.ok(doc.body.textContent.includes(offMessage))
  await click(googleName)
  assert.equal(button('로그인').disabled, false)
  assert.equal(button(/회원가입/).disabled, false)
  assert.ok(doc.querySelector('input[type=password]'))
  assert.deepEqual(requests.map(r => r.path), [configPath])
  assert.equal(doc.querySelector('script, iframe'), null)
})

test('설정 실패 시 이름과 위치를 유지하며, 다시 확인 성공만으로는 SDK나 nonce를 요청하지 않는다', async () => {
  const normal = reply
  reply = () => json({ message: '로그인 옵션 확인 실패' }, 503)
  await loginForm()
  entry()
  assert.ok(doc.querySelector('[role=alert]'))
  assert.ok(!doc.body.textContent.includes(offMessage))
  reply = normal
  await click(/다시 확인/)
  assert.equal(entry().disabled, false)
  assert.equal(doc.querySelector('[role=alert]'), null)
  assert.deepEqual(requests.map(r => r.path), [configPath, configPath])
  assert.equal(doc.querySelector('script, iframe'), null)
})

test('Google 인증 시작 전 이메일 로그인이 동작하고 제출 중에는 Google 진입점이 남지만 비활성이다', async () => {
  const normal = reply
  const pending = pendingReply()
  reply = path => path === '/api/auth/login' ? pending.promise : normal(path)
  await loginForm()
  assert.equal(entry().disabled, false)
  await changeInput('email', user.email); await changeInput('password', 'test-only')
  await click('로그인')
  assert.deepEqual(requests.map(r => r.path), [configPath, '/api/auth/login'])
  assert.deepEqual(requests[1].body, { email: user.email, password: 'test-only', rememberMe: true })
  assert.equal(entry().disabled, true)
  await click(googleName)
  assert.equal(doc.querySelector('script, iframe'), null)
  assert.deepEqual(requests.map(r => r.path), [configPath, '/api/auth/login'])
  await act(async () => { pending.resolve(json(user)) })
  assert.deepEqual(loggedIn, [user])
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
  try { await click(googleName) } finally { head.appendChild = append }
  assert.equal(src, 'https://accounts.google.com/gsi/client')
  assert.deepEqual(requests.map(r => r.path), [configPath], 'SDK가 준비되기 전에 nonce를 요청하면 안 된다')
  assert.match(doc.querySelector('[role=alert]')?.textContent ?? '', /불러오지 못했어요/)
  Object.assign(win, { google: sdk })
  await click('다시 시도')
  assert.equal(configs.length, 1)
  assert.ok(doc.querySelector('iframe'))
})

test('popup/nonce와 최신 로그인 유지 선택을 쓰며 중복 콜백은 한 번만 제출한다', async () => {
  Object.assign(win, { google: sdk })
  await loginForm()
  assert.equal(entry().disabled, false)
  assert.equal(configs.length, 0)
  assert.deepEqual(requests.map(r => r.path), [configPath])
  await click(googleName)
  assert.ok(doc.querySelector('iframe'), 'SDK가 공식 버튼을 렌더링해야 한다')
  assert.deepEqual({ ...configs[0], callback: null }, { client_id: 'test-client', nonce: 'mock-nonce-1', ux_mode: 'popup', auto_select: false, button_auto_select: false, callback: null })
  const remember = doc.querySelector('input[type=checkbox]')
  assert.ok(remember instanceof win.HTMLInputElement)
  assert.equal(remember.checked, true)
  await act(async () => { remember.click() })
  await credential(0); await credential(0)
  assert.deepEqual(requests.map(r => r.path), [configPath, '/api/auth/google/nonce', '/api/auth/google/login'])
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
