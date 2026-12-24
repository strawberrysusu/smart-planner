import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { after, afterEach, beforeEach, test } from 'node:test'
import { Window } from 'happy-dom'
import { createServer } from 'vite'
import { act, createElement } from 'react'

const win = new Window({ url: 'http://localhost/', settings: { disableJavaScriptFileLoading: true } })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: LoginForm } = await vite.ssrLoadModule('/src/LoginForm.tsx')
const { default: SignupForm } = await vite.ssrLoadModule('/src/SignupForm.tsx')
const originalFetch = globalThis.fetch
let root: ReturnType<typeof createRoot>
let reply: () => Response | Promise<Response>
const requests: { path: string; body: unknown }[] = []
const email = 'sample@example.test'
const password = ' mock-only '
const failure = '이메일 또는 비밀번호가 올바르지 않습니다.'

beforeEach(() => {
  requests.length = 0
  reply = () => Response.json({ message: failure }, { status: 401 })
  globalThis.fetch = (async (path, options) => {
    if (path === '/api/auth/google/config') return Response.json({ enabled: false })
    if (path === '/api/auth/social/config' && options?.method === 'GET') return Response.json({ naver: false, kakao: false })
    assert.ok(path === '/api/auth/login' || path === '/api/auth/signup')
    requests.push({ path, body: JSON.parse(String(options?.body)) })
    return reply()
  }) as typeof fetch
  root = createRoot(doc.body.appendChild(doc.createElement('div')) as unknown as Element)
})
afterEach(async () => {
  await act(async () => root.unmount())
  doc.body.replaceChildren()
  globalThis.fetch = originalFetch
})
after(async () => { await vite.close(); await win.happyDOM.close() })

const login = () => act(async () => root.render(createElement(LoginForm, { notice: '', onLoggedIn() {}, onGoSignup() {} })))
const signup = () => act(async () => root.render(createElement(SignupForm, { onSignedUp() {}, onGoLogin() {} })))
const field = (name: string) => {
  const box = doc.querySelector(`input[name="${name}"]`)
  assert.ok(box instanceof win.HTMLInputElement)
  return box
}
const input = (name: string, value: string) => act(async () => {
  const box = field(name)
  Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(box, value)
  box.dispatchEvent(new win.Event('input', { bubbles: true }))
})
const click = (selector: string) => act(async () => {
  const item = doc.querySelector(selector)
  assert.ok(item instanceof win.HTMLElement)
  item.click()
})
const submit = () => click('form button[type="submit"]')
function checkError(name: string, expected: RegExp) {
  const box = field(name)
  assert.ok(box.required)
  assert.equal(box.getAttribute('aria-invalid'), 'true')
  const ids = box.getAttribute('aria-describedby')!.split(' ')
  assert.match(doc.getElementById(ids[0])!.textContent, expected)
  for (const id of ids) assert.ok(doc.getElementById(id))
}

test('빈 로그인과 잘못된 이메일: 첫 오류로 이동하고 수정한 칸만 해제한다', async () => {
  await login()
  await submit()
  checkError('email', /이메일을 입력/)
  checkError('password', /비밀번호를 입력/)
  assert.ok(doc.activeElement === field('email'))
  await input('email', 'bad@local')
  assert.equal(field('email').hasAttribute('aria-invalid'), false)
  checkError('password', /비밀번호를 입력/)
  await submit()
  checkError('email', /형식/)
  await input('email', email)
  await submit()
  assert.ok(doc.activeElement === field('password'))
  assert.equal(requests.length, 0)
})

test('로그인 오류는 이메일과 비밀번호 입력칸보다 아래 줄에 표시한다', async t => {
  const style = doc.createElement('style')
  style.textContent = ['AuthFields', 'SocialLogin'].map(file =>
    readFileSync(new URL('../src/' + file + '.css', import.meta.url), 'utf8')).join('\n')
  doc.head.appendChild(style)
  t.after(() => style.remove())
  await login()
  await submit()
  for (const name of ['email', 'password']) {
    const box = field(name)
    const error = doc.getElementById(box.getAttribute('aria-describedby')!)!
    const row = (element: typeof box | typeof error) => parseInt(win.getComputedStyle(element).getPropertyValue('grid-area'))
    assert.ok(row(error) > row(box))
  }
})

test('비밀번호 보기와 숨기기는 가입 확인 칸과 독립적이고 제출하지 않는다', async () => {
  await signup()
  await input('password', password)
  await click('[aria-label="비밀번호 보기"]')
  assert.equal(field('password').type, 'text')
  assert.equal(field('passwordConfirm').type, 'password')
  assert.equal(doc.querySelector('[aria-label="비밀번호 숨기기"]')?.getAttribute('aria-pressed'), 'true')
  await click('[aria-label="비밀번호 확인 보기"]')
  await click('[aria-label="비밀번호 숨기기"]')
  assert.equal(field('password').type, 'password')
  assert.equal(field('password').value, password)
  assert.equal(field('passwordConfirm').type, 'text')
  assert.equal(requests.length, 0)
})

test('로그인 유지 기본 해제·자세히·명시적 선택과 공통 인증 실패를 확인한다', async () => {
  await login()
  const remember = doc.querySelector('input[type=checkbox]')
  assert.ok(remember instanceof win.HTMLInputElement && !remember.checked)
  assert.match(doc.getElementById('remember-login-help')!.textContent, /개인 기기/)
  assert.ok(doc.getElementById('remember-login-details')!.hasAttribute('hidden'))
  await click('.auth-details')
  assert.equal(doc.getElementById('remember-login-details')!.hasAttribute('hidden'), false)
  assert.match(doc.getElementById('remember-login-details')!.textContent, /공용 PC/)
  await click('.auth-details')
  await input('email', email)
  await input('password', password)
  await click('[aria-label="비밀번호 보기"]')
  assert.equal(field('password').type, 'text')
  await submit()
  assert.equal(doc.querySelector('[role=alert]')?.textContent, failure)
  assert.equal(doc.querySelector('[aria-invalid=true]'), null)
  await click('input[type=checkbox]')
  await submit()
  assert.deepEqual(requests, [false, true].map(rememberMe => ({ path: '/api/auth/login', body: { email, password, rememberMe } })))
})

test('가입 규칙과 확인 불일치·닉네임 오류는 전송 전, 중복 이메일은 응답 후 안내한다', async () => {
  await signup()
  await input('email', email)
  await input('password', 'short')
  await submit()
  checkError('password', /8자/)
  checkError('passwordConfirm', /한 번 더/)
  checkError('nickname', /닉네임/)
  assert.ok(doc.activeElement === field('password'))
  await input('password', password)
  await input('passwordConfirm', 'different')
  await input('nickname', '봄날')
  await submit()
  checkError('passwordConfirm', /일치/)
  assert.ok(doc.activeElement === field('passwordConfirm'))
  assert.equal(requests.length, 0)
  await input('passwordConfirm', password)
  reply = () => Response.json({ message: '이미 가입된 이메일입니다.' }, { status: 409 })
  await submit()
  checkError('email', /이미 가입된/)
  assert.ok(doc.activeElement === field('email'))
  assert.deepEqual(requests, [{ path: '/api/auth/signup', body: { email, password, nickname: '봄날' } }])
})

test('이메일 전송 중에는 Google 대체 버튼이 없고 중복 제출이 차단된다', async () => {
  await login()
  await input('email', email)
  await input('password', password)
  let resolve!: (r: Response) => void
  const pending = new Promise<Response>(done => { resolve = done })
  reply = () => pending
  await submit()
  try {
    assert.ok(field('email').disabled)
    assert.equal(doc.querySelector('.google-auth, .google-login-entry'), null)
    await act(async () => { doc.querySelector('form')!.dispatchEvent(new win.Event('submit', { bubbles: true, cancelable: true })) })
    assert.equal(requests.length, 1)
  } finally {
    await act(async () => resolve(Response.json({ message: failure }, { status: 401 })))
  }
  assert.equal(field('email').disabled, false)
})

test('가입 비밀번호 서버 오류는 규칙 설명을 유지하고 서버 장애는 공통 안내로 표시한다', async () => {
  await signup()
  await input('email', email)
  await input('password', password)
  await input('passwordConfirm', password)
  await input('nickname', '봄날')
  reply = () => Response.json({ message: '비밀번호가 너무 쉽습니다.' }, { status: 400 })
  await submit()
  checkError('password', /너무 쉽습니다/)
  assert.equal(field('password').getAttribute('aria-describedby')!.split(' ').length, 2)
  assert.ok(doc.activeElement === field('password'))
  reply = () => new Response(null, { status: 502 })
  await submit()
  assert.equal(doc.querySelector('[aria-invalid=true]'), null)
  assert.match(doc.querySelector('[role=alert]')!.textContent, /서버/)
})
