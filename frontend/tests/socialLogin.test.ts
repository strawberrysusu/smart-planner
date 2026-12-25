import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { Window } from 'happy-dom'
import { act, createElement, StrictMode } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'https://app.example.test/', settings: { disableJavaScriptFileLoading: true } })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: Login } = await vite.ssrLoadModule('/src/LoginForm.tsx')
const { captureSocialCallback, authorizationUrl, hasSocialCallback } = await vite.ssrLoadModule('/src/socialCallback.ts')
const { setCurrentUserId } = await vite.ssrLoadModule('/src/api.ts')
const original = globalThis.fetch
const user = { id: 12, email: 'member@example.test', nickname: '테스트' }
const callback = '/api/auth/social/callback'
const kakaoUrl = 'https://kauth.kakao.com/oauth/authorize?response_type=code&state=s&redirect_uri=https://app.example.test/oauth/kakao'
const calls: { path: string; data: unknown }[] = []
const loggedIn: unknown[] = []
let root: ReturnType<typeof createRoot>
let answer: (path: string) => Response | Promise<Response>
let enabled: { kakao: boolean; naver: boolean; naverReviewOnly?: boolean }
const json = (data: unknown, status = 200) => Response.json(data, { status })
beforeEach(() => {
  setCurrentUserId(null)
  loggedIn.length = calls.length = 0
  enabled = { kakao: true, naver: true, naverReviewOnly: false }
  answer = () => json(user)
  globalThis.fetch = async (url, options) => {
    const path = String(url)
    if (path === '/api/auth/google/config') return json({ enabled: false })
    if (path === '/api/auth/social/config' && options?.method === 'GET') return json(enabled)
    calls.push({ path, data: JSON.parse(String(options?.body)) })
    assert.equal(options?.method, 'POST')
    assert.equal(new Headers(options?.headers).get('X-Requested-With'), 'fetch')
    return answer(path)
  }
  root = createRoot(doc.body.appendChild(doc.createElement('div')) as unknown as Element)
})
afterEach(async () => {
  await act(async () => root.unmount())
  doc.body.replaceChildren()
  globalThis.fetch = original
})
after(async () => { await vite.close(); await win.happyDOM.close() })

async function visit(path: string) {
  win.history.replaceState(null, '', path)
  captureSocialCallback()
  await act(async () => root.render(createElement(StrictMode, null, createElement(Login, {
    notice: '', onLoggedIn: (value: unknown) => loggedIn.push(value), onGoSignup: assert.fail,
  }))))
}

const click = (selector: string) => act(async () => {
  const button = doc.querySelector(selector)
  assert.ok(button instanceof win.HTMLElement, selector)
  button.click()
})
const input = (name: string, value: string) => act(async () => {
  const box = doc.querySelector('input[name="' + name + '"]')
  assert.ok(box instanceof win.HTMLInputElement)
  Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(box, value)
  box.dispatchEvent(new win.Event('input', { bubbles: true }))
})

for (const provider of ['naver', 'kakao']) {
  test(provider + ' 콜백은 주소를 먼저 비우고 StrictMode에서도 한 번만 교환한다', async () => {
    await visit('/oauth/' + provider + '?code=example%2Bcode&state=example-state#remove')
    assert.equal(win.location.href, 'https://app.example.test/calendar')
    assert.deepEqual(calls, [{ path: callback, data: { provider, code: 'example+code', state: 'example-state' } }])
    assert.deepEqual(loggedIn, [user])
    assert.equal(hasSocialCallback(), false)
    assert.doesNotMatch(doc.body.innerHTML, /example-state|example\+code/)
    assert.equal(win.sessionStorage.length, 0)
  })

  test(provider + ' 인증 주소는 제공자별 정확한 경로와 같은 출처의 복귀 주소만 허용한다', () => {
    const endpoint = provider === 'naver' ? 'https://nid.naver.com/oauth2/authorize' : 'https://kauth.kakao.com/oauth/authorize'
    const url = endpoint + '?response_type=code&state=state&redirect_uri=https://app.example.test/oauth/' + provider
    assert.equal(authorizationUrl(provider, url), url)
    for (const bad of [url.replace('https:', 'http:'), url.replace('.com/', '.com.evil.test/'), url.replace('authorize', 'other'),
      url.replace('app.example', 'other.example'), url + '&redirect_uri=other', url.replace('state=state', 'state='), 'not an address']) {
      assert.equal(authorizationUrl(provider, bad), null)
    }
  })
}

for (const query of ['error=denied&error_description=private', 'code=private', 'state=x&code=private&code=y']) {
  test('취소되거나 잘못된 인증 응답은 전송하지 않고 로그인 화면으로 복귀 ' + query.split('=')[0], async () => {
    await visit('/oauth/naver?' + query)
    assert.equal(win.location.search, '')
    assert.equal(calls.length, 0)
    assert.equal(loggedIn.length, 0)
    assert.ok(doc.querySelector('input[type=password]'))
    assert.doesNotMatch(doc.body.textContent, /private|denied/)
    assert.ok(doc.querySelector('[role=alert]'))
  })
}

test('네이버 표시를 켜면 기본 로그인과 계정 도움말 다음에 카카오와 네이버가 보이고 클릭 전에는 인증을 시작하지 않는다', async () => {
  await visit('/calendar')
  const actions = doc.querySelectorAll('.login-methods button, .social-login')
  assert.deepEqual(Array.from(actions, button => button.textContent?.trim()), [
    '회원가입', '비밀번호 찾기', '이메일 인증번호로 로그인', '카카오 로그인', '네이버 로그인',
  ])
  assert.doesNotMatch(doc.body.textContent, /등록된 테스터/)
  assert.deepEqual(calls, [])
  answer = () => json({}, 503)
  await click('.naver-login')
  assert.deepEqual(calls, [{ path: '/api/auth/social/start', data: { provider: 'naver', rememberMe: false } }])
  assert.ok(doc.querySelector('.naver-login:not(:disabled)'))
  assert.ok(doc.querySelector('input[type=password]:not(:disabled)'))
})

test('네이버 검수 대기 중 일반 화면에서는 카카오만 보인다', async () => {
  enabled.naverReviewOnly = true
  await visit('/')
  assert.ok(doc.querySelector('.kakao-login'))
  assert.equal(doc.querySelector('.naver-login'), null)
  assert.deepEqual(calls, [])
})

test('Esc로 취소한 요청이 늦게 끝나도 다음 로그인 시도를 가로채지 않는다', async t => {
  const go = t.mock.method(win.location, 'assign', () => {})
  let resolveFirst!: (value: Response) => void
  const first = new Promise<Response>(resolve => { resolveFirst = resolve })
  answer = () => first
  await visit('/calendar')
  await click('.kakao-login')
  await click('.kakao-login')
  assert.equal(calls.length, 1)
  await act(async () => { win.dispatchEvent(new win.KeyboardEvent('keydown', { key: 'Escape' })) })
  assert.ok(doc.querySelector('input[type=password]:not(:disabled)'))
  answer = () => json({ url: kakaoUrl })
  await click('.kakao-login')
  await act(async () => resolveFirst(json({ url: kakaoUrl + '&old=1' })))
  assert.deepEqual(go.mock.calls.map(item => item.arguments), [[kakaoUrl]])
  assert.ok(doc.querySelector('.kakao-login:disabled'))
  await act(async () => { win.dispatchEvent(Object.assign(new win.Event('pageshow'), { persisted: true })) })
  assert.ok(doc.querySelector('.kakao-login:not(:disabled)'))
  await click('.kakao-login')
  assert.equal(go.mock.callCount(), 2)
})

test('인증 페이지로 이동 도중 Esc나 브라우저 중지 버튼을 눌러도 로그인 화면이 풀린다', async t => {
  const go = t.mock.method(win.location, 'assign', () => {})
  answer = () => json({ url: kakaoUrl })
  await visit('/calendar')
  await click('.kakao-login')
  assert.equal(go.mock.callCount(), 1)
  await act(async () => { win.dispatchEvent(new win.KeyboardEvent('keydown', { key: 'Escape' })) })
  assert.ok(doc.querySelector('.naver-login:not(:disabled)'))
  const timers = t.mock.method(win, 'setTimeout')
  await click('.kakao-login')
  assert.equal(go.mock.callCount(), 2)
  assert.ok(doc.querySelector('.kakao-login:disabled'))
  const timer = timers.mock.calls.find(call => call.arguments[1] === 10_000)
  assert.ok(timer)
  await act(async () => { timer.arguments[0]() })
  assert.ok(doc.querySelector('input[type=password]:not(:disabled)'))
  await click('.kakao-login')
  assert.equal(go.mock.callCount(), 3)
})

test('브라우저가 인증 페이지 이동을 거부하면 안내 후 다른 방법으로 로그인할 수 있다', async t => {
  t.mock.method(win.location, 'assign', () => { throw new Error('blocked') })
  answer = () => json({ url: kakaoUrl })
  await visit('/calendar')
  await click('.kakao-login')
  assert.ok(doc.querySelector('[role=alert]'))
  assert.ok(doc.querySelector('.naver-login:not(:disabled)'))
  await click('.naver-login')
  assert.equal(calls.length, 2)
})

test('검수 주소에서는 등록된 테스터 안내와 함께 노출하고 유지 선택만 전송한다', async () => {
  enabled.naverReviewOnly = true
  answer = () => json({ url: 'https://other.example.test/' })
  await visit('/?naver-review=1')
  assert.match(doc.body.textContent, /등록된 테스터/)
  await click('input[type=checkbox]')
  await click('.naver-login')
  assert.deepEqual(calls, [{ path: '/api/auth/social/start', data: { provider: 'naver', rememberMe: true } }])
  assert.equal(win.location.origin, 'https://app.example.test')
  assert.ok(doc.querySelector('[role=alert]'))
  assert.ok(doc.querySelector('.naver-login:not(:disabled)'))
})

test('처음 연결은 이메일 발송 뒤 주소와 동의 안내를 보고 직접 제출해야 한다', async () => {
  answer = path => path === callback ? json({ code: 'SOCIAL_ENROLL', provider: 'kakao', ticket: 'example-ticket' }, 409)
    : path.endsWith('/send') ? json({ message: 'sent' }) : json(user)
  await visit('/oauth/kakao?state=s&code=c')
  assert.ok(doc.querySelector('input[name=email]'))
  assert.match(doc.body.textContent, /기존 일정과 할 일/)
  assert.equal(doc.querySelector('input[type=password]'), null)
  await input('email', 'bad')
  await click('button[type=submit]')
  assert.equal(calls.length, 1)
  await input('email', user.email)
  await click('button[type=submit]')
  assert.ok(doc.body.textContent.includes(user.email))
  assert.doesNotMatch(doc.body.innerHTML, /example-ticket/)
  assert.ok(doc.querySelector('form a[href="/privacy.html"]'))
  assert.match(doc.body.textContent, /동의하고 연결하기/)
  assert.match(doc.body.textContent, /새 계정.*옮겨지지 않아요/)
  assert.equal(doc.querySelector('label bdi')?.textContent, user.email)
  assert.match(doc.querySelector('label.social-confirm-email')!.textContent, /카카오 로그인/)
  await input('code', '123456')
  assert.ok(doc.querySelector('button[type=submit]:disabled'))
  await act(async () => { doc.querySelector('form')!.dispatchEvent(new win.Event('submit', { bubbles: true, cancelable: true })) })
  assert.equal(calls.length, 2)
  await click('input[type=checkbox]')
  await input('code', '234')
  await click('button[type=submit]')
  assert.equal(calls.length, 2)
  await input('code', '123456')
  assert.deepEqual(loggedIn, [])
  await click('button[type=submit]')
  assert.deepEqual(calls.slice(1), [
    { path: '/api/auth/social/send', data: { ticket: 'example-ticket', email: user.email } },
    { path: '/api/auth/social/confirm', data: { ticket: 'example-ticket', email: user.email, code: '123456' } },
  ])
  assert.deepEqual(loggedIn, [user])
})

test('네이버 연결 이메일을 고치면 이전 동의와 인증번호를 지우고 새 주소만 확인한다', async () => {
  answer = path => path === callback ? json({ code: 'SOCIAL_ENROLL', provider: 'naver', ticket: 'example-ticket' }, 409)
    : path.endsWith('/send') ? json({ message: 'sent' }) : json(user)
  await visit('/oauth/naver?state=s&code=c')
  await input('email', 'other@example.test')
  await click('button[type=submit]')
  await input('code', '654321')
  await click('input[type=checkbox]')
  await click('.email-login-address button')
  await input('email', user.email)
  await click('button[type=submit]')
  assert.doesNotMatch(doc.body.textContent, /other@example/)
  assert.equal(doc.querySelector('label bdi')?.textContent, user.email)
  const code = doc.querySelector('input[name=code]')
  assert.ok(code instanceof win.HTMLInputElement)
  assert.equal(code.value, '')
  assert.ok(doc.querySelector('input[type=checkbox]:not(:checked)'))
  await input('code', '123456')
  await click('button[type=submit]')
  assert.deepEqual(loggedIn, [])
  await click('input[type=checkbox]')
  await click('button[type=submit]')
  assert.deepEqual(calls.filter(call => call.path.endsWith('/confirm')), [
    { path: '/api/auth/social/confirm', data: { ticket: 'example-ticket', email: user.email, code: '123456' } },
  ])
  assert.deepEqual(loggedIn, [user])
})

test('로그인 시 탈퇴 예약은 복구 여부를 확인하며 유지 선택 시 로그인을 취소한다', async () => {
  answer = () => json({ code: 'ACCOUNT_RECOVERY_REQUIRED', recoveryTicket: 'example-recovery', scheduledFor: '2027-01-02T10:20:00' }, 409)
  await visit('/oauth/naver?state=s&code=c')
  assert.ok(doc.querySelector('.account-recovery'))
  await click('.account-recovery .auth-email-back')
  assert.equal(calls.length, 1)
  assert.ok(doc.querySelector('input[type=password]'))
  assert.deepEqual(loggedIn, [])
})

for (const [status, code, message, shown] of [
  [409, 'ACCOUNT_RECOVERY_CLOSED', '탈퇴 취소 기한이 지났어요.', '탈퇴 취소 기한이 지났어요.'],
  [429, 'TOO_MANY_REQUESTS', '요청이 너무 많아요. 잠시 후 다시 시도해 주세요.', '요청이 너무 많아요. 잠시 후 다시 시도해 주세요.'],
  [401, 'UNAUTHORIZED', '내부 사유', '로그인을 마치지 못했어요. 다시 시도해 주세요.'],
] as const) {
  test('로그인 실패 안내는 다시 시도해도 소용없는 이유만 그대로 보여 준다 ' + status, async () => {
    answer = () => json({ code, message }, status)
    await visit('/oauth/kakao?state=s&code=c')
    assert.equal(doc.querySelector('[role=alert]')?.textContent, shown)
    assert.ok(doc.querySelector('input[type=password]'))
    assert.deepEqual(loggedIn, [])
  })
}

test('콜백 교환 도중 다른 계정으로 바뀌면 늦은 성공 응답을 쓰지 않는다', async () => {
  let resolve!: (response: Response) => void
  const pending = new Promise<Response>(done => { resolve = done })
  answer = () => pending
  await visit('/oauth/kakao?state=s&code=c')
  assert.equal(calls.length, 1)
  setCurrentUserId(45)
  await act(async () => resolve(json(user)))
  assert.deepEqual(loggedIn, [])
})
