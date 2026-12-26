import assert from 'node:assert/strict'
import { after, afterEach, before, beforeEach, test } from 'node:test'
import { Window, type HTMLElement as TestElement } from 'happy-dom'
import { createServer } from 'vite'
import { act, createElement, StrictMode } from 'react'

const win = new Window({ url: 'http://localhost/', settings: { disableJavaScriptFileLoading: true } })
Object.assign(globalThis, { window: win, document: win.document, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const server = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const proof = await server.ssrLoadModule('/src/settingsProof.ts')
const { default: LoginForm } = await server.ssrLoadModule('/src/LoginForm.tsx')
const { default: GoogleAuth } = await server.ssrLoadModule('/src/GoogleAuth.tsx')
const { api, googleChoose, setCurrentUserId } = await server.ssrLoadModule('/src/api.ts')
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
const noncePath = '/api/auth/google/nonce'
const configPath = '/api/auth/google/config'
const buttons = () => [...doc.querySelectorAll('button')]
const buttonName = (b: ReturnType<typeof buttons>[number]) => (b.getAttribute('aria-label') ?? b.textContent).trim()
const button = (name: string | RegExp) => {
  const matches = buttons().filter(b => typeof name === 'string' ? buttonName(b) === name : name.test(buttonName(b)))
  assert.equal(matches.length, 1, String(name))
  return matches[0]
}
const click = (name: string | RegExp) => act(async () => { button(name).click() })
const changeInput = (type: 'email' | 'password', value: string) => act(async () => {
  const input = doc.querySelector('input[type=' + type + ']')
  assert.ok(input instanceof win.HTMLInputElement)
  Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(input, value)
  input.dispatchEvent(new win.Event('input', { bubbles: true }))
})
const credential = (index: number) => act(async () => { configs[index].callback({ credential: 'mock-only' }) })
let loggedIn: unknown[]
const loginForm = () => act(async () => { root.render(createElement(LoginForm, { notice: '', onLoggedIn: (u: unknown) => loggedIn.push(u), onGoSignup() {} })) })
const settingsEmail = 'pentask.mock@gmail.com'
const linkPanel = (userEmail = settingsEmail) => act(async () => { root.render(createElement(GoogleAuth, { purpose: 'link', userId: 7, userEmail })) })
const sdk = { accounts: { id: {
  initialize(config: typeof configs[number]) { configs.push(config) },
  renderButton(host: TestElement) { host.appendChild(doc.createElement('iframe')) },
  prompt() { assert.fail('One Tap') },
} } }

before(() => {
  globalThis.fetch = (async (path, options) => {
    assert.ok(typeof path === 'string' && path.startsWith('/api/'), 'only first-party API')
    if (path === '/api/auth/social/config' && options?.method === 'GET') return json({ naver: false, kakao: false })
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
after(async () => { proof.clearSettingsProof(); globalThis.fetch = realFetch; await server.close(); await win.happyDOM.close() })

const { default: SettingsReauth } = await server.ssrLoadModule('/src/SettingsReauth.tsx')
async function openReauth(onCheck: () => Response | Promise<Response>) {
  setCurrentUserId(user.id)
  Object.assign(win, { google: sdk })
  const normal = reply
  reply = path => path !== '/api/reauth' ? normal(path)
    : requests.at(-1)?.method === 'GET'
      ? json({ emailAllowed: true, mailAvailable: false, googleClientId: 'test-client' })
      : onCheck()
  await act(async () => root.render(createElement(SettingsReauth, {
    onSuccess: () => loggedIn.push('verified'), onCancel() {},
  })))
}

test('메일이 꺼져 있어도 연결된 Google 계정으로 설정만 인증하고 기존 로그인은 유지한다', async () => {
  await openReauth(() => json({ token: 'settings-only', ttlMs: 600_000 }))
  assert.ok(doc.querySelector('.settings-reauth iframe'))
  assert.doesNotMatch(doc.body.textContent, /이메일을 보낼 수 없어요/)
  assert.ok(doc.querySelector('input[type=password]'))
  assert.deepEqual(requests.map(r => r.path), ['/api/reauth', noncePath])
  assert.deepEqual(requests[1].body, { purpose: 'reauth' })
  assert.equal(configs.length, 1)
  assert.equal(configs[0].nonce, 'mock-nonce-1')
  await credential(0)
  assert.deepEqual(requests.map(r => r.path), ['/api/reauth', noncePath, '/api/reauth'])
  assert.deepEqual(requests[2].body, { credential: 'mock-only', preparedNonce: 'mock-nonce-1' })
  assert.ok(requests.every(r => r.headers['X-Planner-User'] === '7' && !r.headers['X-Settings-Proof']))
  assert.deepEqual(loggedIn, ['verified'])
  assert.equal(proof.settingsHeader('/api/settings', 'GET'), 'settings-only')
  assert.equal(proof.settingsHeader('/api/auth/google/login', 'POST'), undefined)
  assert.doesNotMatch(doc.body.textContent, /mock-only|settings-only/)
})

test('Google 설정 인증의 401 응답은 현재 회원만 확인하고 일회용 토큰을 재전송하지 않는다', async () => {
  await openReauth(() => json({ code: 'SESSION_ENDED' }, 401))
  await credential(0)
  assert.equal(requests.filter(r => r.path === '/api/reauth' && r.method === 'POST').length, 1)
  assert.equal(requests.filter(r => r.path === '/api/auth/me').length, 1)
  assert.equal(proof.hasSettingsProof(), false)
  assert.equal(configs.length, 2)
})

test('Google 본인 확인 오류는 로그아웃 없이 새 nonce로 다시 시도한다', async () => {
  let attempt = 0
  await openReauth(() => ++attempt === 1 ? json({ code: 'REAUTH_GOOGLE' }, 403)
    : json({ token: 'settings-only', ttlMs: 600_000 }))
  await credential(0)
  assert.match(doc.querySelector('[role=alert]')?.textContent ?? '', /Google/)
  assert.equal(proof.hasSettingsProof(), false)
  assert.equal(configs.length, 2)
  assert.notEqual(configs[0].nonce, configs[1].nonce)
  await credential(0)
  assert.equal(attempt, 1)
  await credential(1)
  assert.deepEqual(loggedIn, ['verified'])
})

for (const action of ['cancel', 'account', 'unmount'] as const) {
  test('설정 인증 도중 ' + action + ' 이후 도착한 Google 응답은 무시한다', async () => {
    await openReauth(() => json({ token: 'late', ttlMs: 600_000 }))
    if (action === 'cancel') await click('취소')
    if (action === 'account') setCurrentUserId(8)
    if (action === 'unmount') await act(async () => root.render(null))
    await credential(0)
    assert.deepEqual(requests.map(r => r.path), ['/api/reauth', noncePath])
    assert.deepEqual(loggedIn, [])
    assert.equal(proof.hasSettingsProof(), false)
  })
}

test('Google 버튼 준비 실패 시 비밀번호를 계속 사용할 수 있고 버튼도 다시 불러올 수 있다', async () => {
  const normal = reply
  reply = path => path === noncePath ? json({}, 503) : normal(path)
  await openReauth(() => json({ token: 'settings-only', ttlMs: 600_000 }))
  assert.ok(doc.querySelector('input[type=password]'))
  assert.match(doc.querySelector('[role=alert]')?.textContent ?? '', /Google/)
  const reauth = reply
  reply = path => path === noncePath ? normal(path) : reauth(path)
  await click(/Google 버튼 다시/)
  assert.ok(doc.querySelector('.settings-reauth iframe'))
  await changeInput('password', 'test-only')
  await click('확인')
  assert.deepEqual(requests.at(-1)?.body, { password: 'test-only' })
  assert.deepEqual(loggedIn, ['verified'])
})

test('브라우저 페이지 복원 시 이전 Google 확인 결과는 무시하고 새 요청만 받는다', async () => {
  const pending = pendingReply()
  let attempt = 0
  await openReauth(() => ++attempt === 1 ? pending.promise : json({ token: 'fresh', ttlMs: 600_000 }))
  await credential(0)
  await act(async () => { win.dispatchEvent(new win.Event('pagehide')) })
  assert.equal(configs.length, 1)
  await act(async () => { win.dispatchEvent(Object.assign(new win.Event('pageshow'), { persisted: true })) })
  await act(async () => pending.resolve(json({ token: 'settings-only', ttlMs: 600_000 })))
  assert.deepEqual(loggedIn, [])
  assert.equal(proof.hasSettingsProof(), false)
  assert.equal(configs.length, 2)
  await credential(1)
  assert.deepEqual(loggedIn, ['verified'])
  assert.equal(proof.settingsHeader('/api/settings', 'GET'), 'fresh')
})

test('설정 확인 요청을 보낸 뒤 닫은 창의 Google 응답은 인증을 남기지 않는다', async () => {
  const pending = pendingReply()
  await openReauth(() => pending.promise)
  await credential(0)
  await click('취소')
  await act(async () => pending.resolve(json({ token: 'late', ttlMs: 600_000 })))
  assert.deepEqual(loggedIn, [])
  assert.equal(proof.hasSettingsProof(), false)
})

test('설정을 기다리거나 기능이 꺼져 있으면 가짜 Google 버튼 없이 이메일 로그인을 지원한다', async () => {
  const pending = pendingReply()
  reply = () => pending.promise
  await loginForm()
  assert.match(googleArea().textContent, /확인/)
  assert.equal(googleArea().querySelector('button'), null)
  assert.equal(doc.querySelector('script, iframe'), null)
  await act(async () => { pending.resolve(json({ enabled: false, clientId: null })) })
  assert.equal(doc.querySelector('.google-auth'), null)
  assert.equal(button('로그인').disabled, false)
  assert.equal(button(/회원가입/).disabled, false)
  assert.ok(doc.querySelector('input[type=password]'))
  assert.deepEqual(requests.map(r => r.path), [configPath])
  assert.equal(doc.querySelector('script, iframe'), null)
})

test('설정 실패 후 다시 확인이 성공하면 공식 버튼만 준비한다', async () => {
  Object.assign(win, { google: sdk })
  const normal = reply
  reply = () => json({ message: '로그인 옵션 확인 실패' }, 503)
  await loginForm()
  assert.match(googleArea().querySelector('[role=alert]')?.textContent ?? '', /Google 로그인에 연결하지 못했어요/)
  assert.equal(configs.length, 0)
  reply = normal
  await click(/다시 확인/)
  assert.equal(doc.querySelector('[role=alert]'), null)
  assert.deepEqual(requests.map(r => r.path), [configPath, configPath, noncePath])
  assert.ok(googleArea().querySelector('iframe'))
})

test('이메일 로그인 중 Google 버튼을 제거하고 늦은 팝업 응답을 무시한다', async () => {
  Object.assign(win, { google: sdk })
  const normal = reply
  const pending = pendingReply()
  reply = path => path === '/api/auth/login' ? pending.promise : normal(path)
  await loginForm()
  assert.ok(googleArea().querySelector('iframe'))
  await changeInput('email', user.email); await changeInput('password', 'test-only')
  await click('로그인')
  assert.equal(doc.querySelector('iframe'), null)
  await credential(0)
  assert.deepEqual(requests.map(r => r.path), [configPath, noncePath, '/api/auth/login'])
  assert.deepEqual(requests[2].body, { email: user.email, password: 'test-only', rememberMe: false })
  await act(async () => { pending.resolve(json(user)) })
  assert.deepEqual(loggedIn, [user])
})

test('로그인에서만 비개인화된 흰 Google 버튼을 50px로 맞추고 너비가 바뀌어도 인증 요청을 유지한다', async () => {
  const { renderGooglePopup } = await server.ssrLoadModule('/src/googleIdentity.ts')
  const dark = doc.createElement('div')
  dark.className = 'dark'
  const providers = doc.createElement('div')
  providers.className = 'login-providers'
  const host = doc.createElement('div')
  dark.appendChild(providers)
  providers.appendChild(host)
  let width = 359
  Object.defineProperty(providers, 'clientWidth', { get: () => width })
  const draws: { theme: string; size: string; text: string; width?: string; logo_alignment?: string }[] = []
  const google = { ...sdk.accounts.id, renderButton(target: TestElement, options: typeof draws[number]) {
    draws.push(options)
    target.appendChild(doc.createElement('iframe'))
  } }
  const received: string[] = []
  const fit = renderGooglePopup(google, host, 'test-client', 'test-request', (value: string) => received.push(value))
  assert.equal(draws[0].theme, 'outline')
  assert.equal(draws[0].size, 'medium')
  assert.equal(draws[0].text, 'signin')
  assert.equal(draws[0].logo_alignment, 'center')
  const scale = Number(host.style.getPropertyValue('--google-login-scale'))
  assert.equal(32 * scale, 50)
  fit()
  width = 288
  fit()
  width = 450
  fit()
  width = 800
  fit()
  assert.equal(draws.length, 4)
  for (const [i, expected] of [359, 288, 450].entries()) {
    assert.ok(Math.abs(Number(draws[i].width) * scale - expected) < 1)
  }
  assert.equal(draws[3].width, '400')
  assert.equal(host.childElementCount, 1)
  assert.equal(configs.length, 1)
  configs[0].callback({ credential: 'mock-only' })
  configs[0].callback({ credential: 'duplicate' })
  assert.deepEqual(received, ['mock-only'])
  const settingsHost = doc.createElement('div')
  dark.appendChild(settingsHost)
  renderGooglePopup(google, settingsHost, 'test-client', 'test-settings', () => {})
  assert.equal(draws.at(-1)?.width, undefined)
  assert.equal(draws.at(-1)?.size, 'large')
  assert.equal(settingsHost.style.getPropertyValue('--google-login-scale'), '')
  assert.equal(draws.at(-1)?.theme, 'outline')
  assert.equal(draws.at(-1)?.text, 'continue_with')
  assert.equal(draws.at(-1)?.logo_alignment, undefined)
})

test('로그인 언어 변경은 Google 버튼만 번역하고 인증 요청을 다시 보내지 않는다', async t => {
  const { resetSettingsPreferencesForTest } = await server.ssrLoadModule('/src/settingsPreferences.ts')
  t.after(async () => { await act(async () => resetSettingsPreferencesForTest()) })
  const { loadLanguage } = await server.ssrLoadModule('/src/languagePacks.ts')
  await loadLanguage('ja')
  const locales: string[] = []
  Object.assign(win, { google: { accounts: { id: { ...sdk.accounts.id,
    renderButton(host: TestElement, options: {locale: string}) {
      locales.push(options.locale)
      host.appendChild(doc.createElement('iframe'))
    },
  } } } })
  await loginForm()
  const select = doc.querySelector('.login-language select')
  assert.ok(select instanceof win.HTMLSelectElement)
  await act(async () => {
    select.value = 'ja'
    select.dispatchEvent(new win.Event('change', { bubbles: true }))
  })
  assert.equal(locales.at(-1), 'ja')
  assert.equal(doc.querySelectorAll('iframe').length, 1)
  assert.equal(configs.length, 1)
  assert.deepEqual(requests.map(r => r.path), [configPath, noncePath])
})

for (const [language, locale, choices] of [
  ['ko-KR', 'ko', []], ['en-US', 'en', []], ['ja-JP', 'ja', []], ['fr-FR', 'ko', []],
  ['en-US', 'ko', ['ko']], ['en-US', 'ko', ['ja', 'ko']], ['en-US', 'ja', ['ja']], ['ko-KR', 'en', ['en']],
] as const) {
  test(`${language} 설정 ${choices.join('→') || '기본'} 로그인은 문서 스타일 nonce와 공식 medium 규격을 사용한다`, async () => {
    const { updatePreference, resetSettingsPreferencesForTest } = await server.ssrLoadModule('/src/settingsPreferences.ts')
    updatePreference('weekNumbers', true)
    const saved = () => JSON.parse(win.localStorage.getItem('smart-planner:settings:v1')!)
    assert.equal(saved().language, undefined)
    for (const choice of choices) await updatePreference('language', choice)
    assert.equal(saved().language, choices.at(-1))
    const restored = await server.ssrLoadModule('/src/settingsPreferences.ts?reload=' + language + choices.join('-'))
    assert.equal(restored.selectedLanguage(), choices.at(-1))
    const entry = Object.assign(doc.createElement('script'), { nonce: 'test-document-style' })
    entry.type = 'module'
    entry.setAttribute('nonce', entry.nonce)
    doc.head.appendChild(entry)
    const descriptor = Object.getOwnPropertyDescriptor(win.navigator, 'language')
    Object.defineProperty(win.navigator, 'language', { configurable: true, value: language })
    const append = doc.head.appendChild
    let loaded = false
    let options: unknown
    doc.head.appendChild = node => {
      assert.ok(node instanceof win.HTMLScriptElement)
      assert.equal(Reflect.get(node, 'nonce'), entry.nonce)
      assert.equal(node.src, 'https://accounts.google.com/gsi/client?hl=' + locale)
      loaded = true
      Object.assign(win, { google: { accounts: { id: { ...sdk.accounts.id,
        renderButton(host: TestElement, value: unknown) {
          options = value
          host.appendChild(doc.createElement('div'))
        },
      } } } })
      queueMicrotask(() => node.dispatchEvent(new win.Event('load')))
      return node
    }
    try {
      await loginForm()
      assert.equal(loaded, true)
      assert.deepEqual({ ...(options as object) }, {
        type: 'standard', theme: 'outline', size: 'medium', text: 'signin', logo_alignment: 'center', locale,
      })
      assert.notEqual(configs[0].nonce, entry.nonce)
    } finally {
      doc.head.appendChild = append
      entry.remove()
      resetSettingsPreferencesForTest()
      if (descriptor) Object.defineProperty(win.navigator, 'language', descriptor)
      else Reflect.deleteProperty(win.navigator, 'language')
    }
  })
}

test('SDK 로드 실패 안내는 언어를 바꾸면 즉시 번역하며 수동으로만 재시도한다', async t => {
  const { resetSettingsPreferencesForTest } = await server.ssrLoadModule('/src/settingsPreferences.ts')
  t.after(async () => { await act(async () => resetSettingsPreferencesForTest()) })
  Object.assign(win, { google: { accounts: { id: {} } } })
  let src = ''
  const head = doc.head
  const append = head.appendChild
  head.appendChild = node => {
    assert.ok(node instanceof win.HTMLScriptElement)
    src = node.src
    queueMicrotask(() => node.dispatchEvent(new win.Event('error')))
    return node
  }
  try { await loginForm() } finally { head.appendChild = append }
  assert.equal(src, 'https://accounts.google.com/gsi/client?hl=' + (/^en/i.test(win.navigator.language) ? 'en' : 'ko'))
  assert.deepEqual(requests.map(r => r.path), [configPath], 'SDK가 준비되기 전에 nonce를 요청하면 안 된다')
  assert.match(doc.querySelector('[role=alert]')?.textContent ?? '', /불러오지 못했어요/)
  const select = doc.querySelector('.login-language select')
  assert.ok(select instanceof win.HTMLSelectElement)
  const { loadLanguage } = await server.ssrLoadModule('/src/languagePacks.ts')
  for (const [code, expected] of [['ja', /Googleボタンを読み込めませんでした/], ['en', /Couldn't load the Google button/], ['ko', /불러오지 못했어요/]] as const) {
    if (code !== 'ko') await loadLanguage(code)
    await act(async () => {
      select.value = code
      select.dispatchEvent(new win.Event('change', { bubbles: true }))
    })
    assert.match(doc.querySelector('[role=alert]')?.textContent ?? '', expected)
  }
  assert.deepEqual(requests.map(r => r.path), [configPath])
  Object.assign(win, { google: sdk })
  await click('다시 시도')
  assert.equal(configs.length, 1)
  assert.ok(doc.querySelector('iframe'))
})

test('공식 버튼을 미리 준비하며 최신 로그인 유지 선택으로 중복 콜백을 한 번만 제출한다', async () => {
  Object.assign(win, { google: sdk })
  await loginForm()
  assert.equal(hasButton('Google로 로그인'), false)
  const help = googleArea().querySelector('details')
  assert.ok(help && !help.hasAttribute('open'))
  assert.match(help.textContent, /팝업 차단/)
  const order = [...doc.querySelectorAll('button, iframe')]
  const frame = doc.querySelector('iframe')
  assert.ok(frame)
  const sequence = [button('로그인'), button(/회원가입/), button('비밀번호 찾기'), button('이메일 인증번호로 로그인'), frame]
  const positions = sequence.map(item => order.indexOf(item))
  assert.ok(positions.every((pos, i) => pos >= 0 && (i === 0 || positions[i - 1] < pos)))
  assert.ok(googleArea().textContent.includes(pairGuide))
  assert.equal(hasButton(pairName), false)
  assert.match(googleArea().textContent, /이메일과 달라도.*기존 아이디에 연결/)
  assert.equal(configs.length, 1)
  assert.deepEqual(requests.map(r => r.path), [configPath, noncePath])
  assert.ok(doc.querySelector('iframe'), 'SDK가 공식 버튼을 렌더링해야 한다')
  assert.deepEqual({ ...configs[0], callback: null }, { client_id: 'test-client', nonce: 'mock-nonce-1', ux_mode: 'popup', auto_select: false, button_auto_select: false, callback: null })
  const remember = doc.querySelector('input[type=checkbox]')
  assert.ok(remember instanceof win.HTMLInputElement)
  assert.equal(remember.checked, false)
  await act(async () => { remember.click() })
  await credential(0); await credential(0)
  assert.deepEqual(requests.map(r => r.path), [configPath, '/api/auth/google/nonce', '/api/auth/google/login'])
  assert.deepEqual(requests.map(r => r.body), [null, { purpose: 'login', prepare: true }, { credential: 'mock-only', rememberMe: true, preparedNonce: 'mock-nonce-1' }])
  assert.deepEqual(requests.map(r => r.method), ['GET', 'POST', 'POST'])
  assert.ok(requests.every(r => r.headers['X-Requested-With'] === 'fetch' && !r.headers['X-Planner-User']))
  assert.deepEqual(loggedIn, [user])
})

const googleLoginPath = '/api/auth/google/login'
const confirmPath = '/api/auth/google/confirm'
const loginPaths = [configPath, '/api/auth/google/nonce', googleLoginPath]
const linkRequired = { code: 'GOOGLE_LINK_REQUIRED', message: '기존 계정의 비밀번호를 확인해 주세요.', linkTicket: 'mock-ticket', email: user.email }
const confirmName = '연결하고 로그인'
const signupPath = '/api/auth/google/signup'
const signupRequired = { code: 'GOOGLE_SIGNUP_REQUIRED', message: '새 계정을 만들까요?', signupTicket: 'mock-signup-ticket', email: 'new@example.test' }
const newUser = { ...user, id: 8, email: signupRequired.email, nickname: '신규 회원' }
const emailName = '기존 이메일로 로그인'
const switchName = '다른 Google 계정 선택'
const signupName = '새 계정 만들기'
const connectName = '기존 아이디에 Google 연결'
const connectPath = '/api/auth/google/connect'
const signupActions = [connectName, emailName, switchName, signupName]
const naverUser = { ...user, email: 'pentask.mock@naver.com' }
const linkPath = '/api/auth/google/link'
const linkConfirmPath = '/api/auth/google/link/confirm'
const linkPaths = [configPath, '/api/auth/google/status', '/api/auth/google/nonce', linkPath]
const linkName = 'Google 계정 연결하기'
const linkConfirmName = 'Google 연결 완료'
const differentEmail = { code: 'GOOGLE_DIFFERENT_EMAIL', message: '기존 계정의 비밀번호를 확인해 주세요.',
  linkTicket: 'mock-settings-link-ticket', email: signupRequired.email }
const choosePath = '/api/auth/google/choose'
const choiceRequired = { code: 'GOOGLE_ACCOUNT_CHOICE', message: '로그인할 계정을 선택하세요.', choiceTicket: 'mock-choice-ticket',
  email: newUser.email, alternateEmail: user.email }
const alternateName = '기존 아이디로 로그인'
const primaryName = 'Google 가입 계정으로 로그인'
const pairGuide = '프로필 → 기존 일정이 안 보이나요? → 다른 아이디와 연동하기'
const pairName = '다른 아이디와 연동하기'
const pairPath = '/api/auth/google/pair'
const linkConflict = { message: '다른 회원에게 이미 연결된 계정이에요.', code: 'GOOGLE_LINK_CONFLICT' }
const hasButton = (name: string) => buttons().some(b => buttonName(b) === name)
const googleArea = () => {
  const area = doc.querySelector('[aria-label="Google 로그인"]')
  assert.ok(area instanceof win.HTMLElement)
  return area
}

for (const outcome of ['success', 'account', 'unmount', 'offline'] as const) {
  test('Google 본인 확인 후 탈퇴 취소는 한 번만 전송하고 현재 화면에서만 로그인한다 ' + outcome, async () => {
    Object.assign(win, { google: sdk })
    const normal = reply
    const deferred = pendingReply()
    const restorePath = '/api/auth/recover'
    reply = path => {
      if (path === googleLoginPath) return json({
        code: 'ACCOUNT_RECOVERY_REQUIRED', recoveryTicket: 'mock-recovery', scheduledFor: '2030-05-12T23:59',
      }, 409)
      if (path === restorePath) {
        if (outcome === 'offline') throw new TypeError('Failed to fetch')
        return deferred.promise
      }
      return normal(path)
    }
    await loginForm()
    await credential(0); await credential(0)
    assert.deepEqual(requests.map(r => r.path), loginPaths)
    assert.deepEqual(loggedIn, [])
    assert.equal(doc.querySelector('iframe,input'), null)
    assert.equal(doc.querySelector('time')?.textContent, '2030-05-12 23:59')
    await click('계정 복구하고 로그인')
    const attempts = requests.filter(r => r.path === restorePath)
    assert.equal(attempts.length, 1)
    assert.equal(attempts[0].headers['X-Requested-With'], 'fetch')
    assert.deepEqual(attempts[0].body, { recoveryTicket: 'mock-recovery' })
    if (outcome === 'offline') {
      assert.match(doc.querySelector('[role=alert]')?.textContent ?? '', /복구 결과를 확인하지 못했어요/)
    } else {
      assert.ok(button('탈퇴 신청 유지').disabled)
      if (outcome === 'account') setCurrentUserId(8)
      if (outcome === 'unmount') await act(async () => root.render(null))
      await act(async () => deferred.resolve(json(user)))
    }
    assert.deepEqual(loggedIn, outcome === 'success' ? [user] : [])
  })
}

test('StrictMode에서도 공식 버튼 하나만 준비하고 첫 클릭은 바로 Google로 전달된다', async () => {
  let clicks = 0
  Object.assign(win, { google: { accounts: { id: { ...sdk.accounts.id,
    renderButton(host: TestElement) {
      const callback = configs.at(-1)!.callback
      const official = doc.createElement('button')
      official.textContent = '모의 공식 Google 버튼'
      official.onclick = () => { clicks++; callback({ credential: 'mock-only' }) }
      host.appendChild(official)
    },
  } } } })
  await act(async () => {
    root.render(createElement(StrictMode, null, createElement(LoginForm, { notice: '', onLoggedIn: (u: unknown) => loggedIn.push(u), onGoSignup() {} })))
  })
  assert.equal(configs.length, 1)
  assert.equal(clicks, 0)
  assert.deepEqual(requests.filter(r => r.path !== configPath).map(r => r.path), [noncePath])
  await click('모의 공식 Google 버튼')
  assert.equal(clicks, 1)
  assert.deepEqual(requests.at(-1)?.body, { credential: 'mock-only', rememberMe: false, preparedNonce: configs[0].nonce })
  assert.deepEqual(loggedIn, [user])
})

test('5분 뒤 자동으로 새 버튼만 준비하고 만료된 콜백과 수동 새로고침 전 콜백을 무시한다', async t => {
  t.mock.timers.enable({ apis: ['Date', 'setTimeout'], now: Date.now() })
  Object.assign(win, { google: sdk })
  await loginForm()
  await act(async () => { t.mock.timers.tick(299_999) })
  assert.equal(configs.length, 1)
  await act(async () => { t.mock.timers.tick(1) })
  assert.equal(configs.length, 2)
  await credential(0)
  await click('버튼 새로 불러오기')
  await credential(1)
  assert.deepEqual(requests.map(r => r.path), [configPath, noncePath, noncePath, noncePath])
  assert.equal(doc.querySelectorAll('iframe').length, 1)
  await credential(2)
  assert.deepEqual(requests.at(-1)?.body, { credential: 'mock-only', rememberMe: false, preparedNonce: configs[2].nonce })
  assert.deepEqual(loggedIn, [user])
})

test('백그라운드에서는 nonce를 반복 요청하지 않고 화면 복귀 시 만료된 버튼만 교체한다', async t => {
  t.mock.timers.enable({ apis: ['Date', 'setTimeout'], now: Date.now() })
  Object.assign(win, { google: sdk })
  await loginForm()
  const hidden = t.mock.getter(doc, 'hidden', () => true)
  await act(async () => { t.mock.timers.tick(600_000) })
  assert.equal(configs.length, 1)
  hidden.mock.restore()
  await act(async () => { doc.dispatchEvent(new win.Event('visibilitychange')) })
  assert.equal(configs.length, 2)
  await credential(0)
  assert.deepEqual(requests.map(r => r.path), [configPath, noncePath, noncePath])
})

test('유효하지 않은 준비 응답은 수동 재시도로 복구하고 미완료 요청 중 화면이 닫히면 버튼을 그리지 않는다', async () => {
  Object.assign(win, { google: sdk })
  const normal = reply
  const pending = pendingReply()
  reply = path => path === noncePath ? json({ nonce: ' ' }) : normal(path)
  await loginForm()
  assert.ok(googleArea().querySelector('[role=alert]'))
  assert.equal(button('로그인').disabled, false)
  reply = path => path === noncePath ? pending.promise : normal(path)
  await click('다시 시도')
  assert.deepEqual(requests.map(r => r.path), [configPath, noncePath, noncePath])
  await act(async () => { root.render(null) })
  await act(async () => { pending.resolve(json({ nonce: 'late' })) })
  assert.equal(configs.length, 0)
})

test('SDK가 빈 버튼 영역만 남겨도 장애 안내와 재시도로 복구한다', async t => {
  t.mock.timers.enable({ apis: ['setTimeout'] })
  Object.assign(win, { google: { accounts: { id: { ...sdk.accounts.id, renderButton() {} } } } })
  await loginForm()
  await act(async () => { t.mock.timers.tick(10_000) })
  assert.match(googleArea().querySelector('[role=alert]')?.textContent ?? '', /표시되지/)
  Object.assign(win, { google: sdk })
  await click('다시 시도')
  assert.ok(googleArea().querySelector('iframe'))
  await credential(0)
  assert.equal(loggedIn.length, 0)
})

async function startConfirmation(confirm: () => Response | Promise<Response>) {
  Object.assign(win, { google: sdk })
  const normal = reply
  reply = path => path === googleLoginPath ? json(linkRequired, 409) : path === confirmPath ? confirm() : normal(path)
  await loginForm(); await credential(0)
  assert.deepEqual(requests.map(r => r.path), loginPaths)
  assert.deepEqual(loggedIn, [])
  assert.match(googleArea().querySelector('label')?.textContent ?? '', /기존 비밀번호/)
  assert.ok(googleArea().textContent.includes(user.email))
  assert.ok(!doc.body.textContent.includes(linkRequired.linkTicket))
  assert.equal(doc.querySelector('input[type=email], iframe'), null)
  assert.equal(doc.querySelectorAll('input[type=password]').length, 1)
  assert.equal(button('취소').disabled, false)
  assert.equal(hasButton(signupName), false)
}

test('Google 로그인 409가 연결 요청이 아니거나 티켓이 비어 있으면 비밀번호를 묻지 않는다', async () => {
  Object.assign(win, { google: sdk })
  const normal = reply
  const errors = [{ ...linkRequired, code: 'GOOGLE_LINK_CONFLICT' }, { ...linkRequired, linkTicket: '' }]
  reply = path => path === googleLoginPath ? json(errors.shift(), 409) : normal(path)
  await loginForm(); await credential(0)
  assert.equal(googleArea().querySelector('input[type=password]'), null)
  await click('다시 시도'); await credential(1)
  assert.equal(googleArea().querySelector('input[type=password]'), null)
  assert.ok(googleArea().querySelector('[role=alert]'))
  assert.deepEqual(requests.map(r => r.path), [...loginPaths, '/api/auth/google/nonce', googleLoginPath])
  assert.deepEqual(loggedIn, [])
})

test('기존 이메일 회원은 Google 인증 후 비밀번호만 입력하고, 연속 제출해도 한 번만 연결하고 로그인한다', async () => {
  const pending = pendingReply()
  await startConfirmation(() => pending.promise)
  await click(confirmName)
  assert.deepEqual(requests.map(r => r.path), loginPaths, '빈 비밀번호로는 연결하지 않는다')
  const remember = doc.querySelector('input[type=checkbox]')
  assert.ok(remember instanceof win.HTMLInputElement)
  await act(async () => { remember.click() })
  await changeInput('password', ' test-only ')
  const submit = button(confirmName)
  try {
    await act(async () => { submit.click(); submit.click() })
    assert.equal(button(confirmName).disabled, true)
    assert.equal(button('취소').disabled, true)
    assert.equal(button('로그인').disabled, true)
    assert.deepEqual(loggedIn, [])
  } finally {
    await act(async () => { pending.resolve(json(user)) })
  }
  assert.deepEqual(requests.map(r => r.path), [...loginPaths, confirmPath])
  const request = requests[3]
  assert.equal(request.method, 'POST')
  assert.deepEqual(request.body, { linkTicket: linkRequired.linkTicket, password: ' test-only ', rememberMe: true })
  assert.equal(request.headers['X-Requested-With'], 'fetch')
  assert.equal(request.headers['X-Planner-User'], undefined)
  assert.deepEqual(loggedIn, [user])
})

test('401 GOOGLE_PASSWORD_INVALID만 같은 티켓으로 다시 제출하고 Google 인증과 세션 조회를 반복하지 않는다', async () => {
  const message = '비밀번호가 올바르지 않아요.'
  let attempts = 0
  await startConfirmation(() => attempts++ === 0 ? json({ code: 'GOOGLE_PASSWORD_INVALID', message }, 401) : json(user))
  await changeInput('password', 'wrong'); await click(confirmName)
  assert.match(googleArea().querySelector('[role=alert]')?.textContent ?? '', /비밀번호/)
  const password = googleArea().querySelector('input[type=password]')
  assert.ok(password instanceof win.HTMLInputElement)
  assert.equal(password.disabled, false)
  assert.equal(password.value, '')
  assert.deepEqual(loggedIn, [])
  await changeInput('password', 'correct'); await click(confirmName)
  assert.deepEqual(requests.map(r => r.path), [...loginPaths, confirmPath, confirmPath])
  assert.deepEqual(requests.slice(3).map(r => r.body), [
    { linkTicket: linkRequired.linkTicket, password: 'wrong', rememberMe: false },
    { linkTicket: linkRequired.linkTicket, password: 'correct', rememberMe: false },
  ])
  assert.deepEqual(loggedIn, [user])
})

test('비밀번호가 없을 때 Google 연결을 취소하고 같은 이메일로 재설정을 시작한다', async () => {
  await startConfirmation(() => json(user))
  assert.match(googleArea().textContent, /카카오.*네이버.*비밀번호 찾기/)
  await changeInput('password', 'cancel-only')
  await click('비밀번호 찾기')
  const address = doc.querySelector('dialog input[type=email]')
  const password = doc.querySelector('input[type=password]')
  assert.ok(address instanceof win.HTMLInputElement && password instanceof win.HTMLInputElement)
  assert.equal(address.value, user.email)
  assert.equal(password.value, '')
  await credential(0)
  assert.deepEqual(requests.map(r => r.path), [...loginPaths, '/api/auth/password-reset/config'])
  assert.deepEqual(loggedIn, [])
  await click('닫기')
  assert.equal(button('로그인').disabled, false)
  assert.equal(configs.length, 2)
  await credential(1)
  assert.equal(button(confirmName).disabled, false)
  assert.equal(requests.some(r => r.path === confirmPath), false)
})

test('취소하면 연결 요청 없이 비밀번호를 버리고 새 Google 인증부터 시작한다', async () => {
  await startConfirmation(() => json(user))
  await changeInput('password', 'cancel-only'); await click('취소'); await credential(0)
  assert.equal(googleArea().querySelector('input[type=password]'), null)
  assert.equal(button('로그인').disabled, false)
  assert.deepEqual(requests.map(r => r.path), [...loginPaths, noncePath])
  assert.deepEqual(loggedIn, [])
  await credential(1)
  assert.notEqual(configs[1].nonce, configs[0].nonce)
  const password = googleArea().querySelector('input[type=password]')
  assert.ok(password instanceof win.HTMLInputElement)
  assert.equal(password.value, '')
  assert.deepEqual(requests.map(r => r.path), [...loginPaths, '/api/auth/google/nonce', googleLoginPath])
})

for (const [status, code] of [[409, 'GOOGLE_LINK_EXPIRED'], [401, 'GOOGLE_AUTH_FAILED'], [503, 'SERVER_ERROR']] as const) {
  test(`연결 실패(${status} ${code}) 시 티켓을 다시 보내지 않고 새 Google 인증으로 로그인한다`, async () => {
    const normal = reply
    await startConfirmation(() => json({ code, message: 'Google 인증을 다시 시작해 주세요.' }, status))
    await changeInput('password', 'test-only'); await click(confirmName)
    assert.ok(googleArea().querySelector('[role=alert]'))
    assert.equal(googleArea().querySelector('input[type=password]'), null)
    assert.deepEqual(loggedIn, [])
    reply = normal
    await click('다시 시도'); await credential(1)
    assert.notEqual(configs[1].nonce, configs[0].nonce)
    assert.deepEqual(requests.map(r => r.path), [...loginPaths, confirmPath, '/api/auth/google/nonce', googleLoginPath])
    assert.deepEqual(loggedIn, [user])
  })
}

async function startSignupChoice(signup: () => Response | Promise<Response> = () => json(newUser)) {
  Object.assign(win, { google: sdk })
  const normal = reply
  reply = path => path === googleLoginPath ? json(signupRequired, 409) : path === signupPath ? signup() : normal(path)
  await loginForm(); await credential(0)
  assert.deepEqual(requests.map(r => r.path), loginPaths)
  assert.deepEqual(loggedIn, [])
  assert.ok(googleArea().textContent.includes(signupRequired.email))
  assert.match(googleArea().textContent, /기존 일정.*팀/)
  assert.ok(!doc.body.textContent.includes(signupRequired.signupTicket))
  assert.equal(hasButton(confirmName), false)
  assert.equal(doc.querySelector('input[type=email], input[type=password], iframe'), null)
  const policies = button(signupName).previousElementSibling
  assert.equal(policies?.getAttribute('aria-label'), '약관 및 개인정보 안내')
  assert.deepEqual([...policies!.querySelectorAll('a')].map(a => a.getAttribute('href')), ['/terms.html', '/privacy.html'])
  for (const name of signupActions) {
    assert.equal(button(name).type, 'button')
    assert.equal(button(name).disabled, false)
  }
}

function existingInput(type: 'email' | 'password') {
  const inputs = doc.querySelectorAll(`input[type=${type}]`)
  assert.equal(inputs.length, 1)
  const input = inputs[0]
  assert.ok(input instanceof win.HTMLInputElement)
  const name = type === 'email' ? '기존 펜타스크 이메일' : '기존 펜타스크 비밀번호'
  assert.ok([...doc.querySelectorAll('label')].some(label => label.control === input && label.textContent.includes(name)), name)
  assert.equal(input.disabled, false)
  return input
}

async function startConnect(respond: () => Response | Promise<Response>) {
  await startSignupChoice()
  const normal = reply
  reply = path => path === connectPath ? respond() : normal(path)
  await click(connectName)
  assert.ok(googleArea().textContent.includes(signupRequired.email))
  assert.match(googleArea().textContent, /네이버나 Google 비밀번호가 아닌 기존 펜타스크 비밀번호/)
  assert.equal(existingInput('email').value, '')
  assert.equal(existingInput('password').value, '')
  assert.equal(hasButton(signupName), false)
  assert.equal(button(confirmName).type, 'submit')
  assert.deepEqual(requests.map(r => r.path), loginPaths)
}

test('다른 Google 주소에서 비밀번호를 찾으면 직접 적은 기존 펜타스크 이메일을 사용한다', async () => {
  await startConnect(() => json(user))
  await changeInput('email', user.email)
  await click('비밀번호 찾기')
  const address = doc.querySelector('dialog input[type=email]')
  assert.ok(address instanceof win.HTMLInputElement)
  assert.equal(address.value, user.email)
  assert.deepEqual(requests.map(r => r.path), [...loginPaths, '/api/auth/password-reset/config'])
  assert.deepEqual(loggedIn, [])
})

test('다른 Google 주소를 기존 네이버 아이디에 연결하면 새 가입 없이 기존 회원으로 한 번만 로그인한다', async () => {
  const pending = pendingReply()
  await startConnect(() => pending.promise)
  await changeInput('password', ' test-only '); await click(confirmName)
  assert.deepEqual(requests.map(r => r.path), loginPaths, '이메일이 비어 있으면 연결하지 않는다')
  await changeInput('email', 'invalid'); await click(confirmName)
  assert.deepEqual(requests.map(r => r.path), loginPaths, '이메일 형식이 잘못되면 연결하지 않는다')
  await changeInput('email', naverUser.email); await changeInput('password', ''); await click(confirmName)
  assert.deepEqual(requests.map(r => r.path), loginPaths, '비밀번호가 비어 있으면 연결하지 않는다')
  const remember = doc.querySelector('input[type=checkbox]')
  assert.ok(remember instanceof win.HTMLInputElement)
  await act(async () => { remember.click() })
  await changeInput('password', ' test-only ')
  const submit = button(confirmName)
  try {
    await act(async () => { submit.click(); submit.click() })
    await credential(0)
    assert.equal(submit.disabled, true)
    assert.equal(button('취소').disabled, true)
    assert.equal(remember.disabled, true)
    assert.deepEqual(loggedIn, [])
  } finally {
    await act(async () => { pending.resolve(json(naverUser)) })
  }
  assert.deepEqual(requests.map(r => r.path), [...loginPaths, connectPath])
  const request = requests[3]
  assert.equal(request.method, 'POST')
  assert.equal(request.headers['X-Planner-User'], undefined)
  assert.equal(request.headers['X-Requested-With'], 'fetch')
  assert.deepEqual(request.body, { signupTicket: signupRequired.signupTicket, email: naverUser.email, password: ' test-only ', rememberMe: true })
  assert.deepEqual(loggedIn, [naverUser])
})

test('신규 가입을 취소하고 기존 이메일로 로그인하면 일반 폼만 제출하고 이전 Google 콜백을 무시한다', async () => {
  await startSignupChoice()
  await click(emailName); await credential(0)
  assert.equal(hasButton(signupName), false)
  assert.equal(doc.activeElement?.getAttribute('type'), 'email')
  assert.equal(button('로그인').disabled, false)
  assert.deepEqual(requests.map(r => r.path), [...loginPaths, noncePath])
  assert.deepEqual(loggedIn, [])
  await changeInput('email', user.email); await changeInput('password', 'test-only')
  await click('로그인')
  const submitted = requests.slice(loginPaths.length + 1).filter(r => r.path !== configPath)
  assert.deepEqual(submitted.map(r => r.path), ['/api/auth/login'])
  assert.deepEqual(submitted[0].body, { email: user.email, password: 'test-only', rememberMe: false })
  assert.deepEqual(loggedIn, [user])
})

test('다른 Google 계정 선택은 가입 없이 새 nonce를 발급하고 새 버튼에서 선택한 회원만 로그인한다', async () => {
  const normal = reply
  await startSignupChoice()
  reply = normal
  await click(switchName); await credential(0)
  assert.equal(hasButton(signupName), false)
  assert.ok(doc.querySelector('iframe'))
  assert.notEqual(configs[1].nonce, configs[0].nonce)
  assert.deepEqual(requests.map(r => r.path), [...loginPaths, '/api/auth/google/nonce'])
  assert.deepEqual(requests[3].body, { purpose: 'login', prepare: true })
  assert.deepEqual(loggedIn, [])
  await credential(1)
  assert.deepEqual(requests.map(r => r.path), [...loginPaths, '/api/auth/google/nonce', googleLoginPath])
  assert.deepEqual(loggedIn, [user])
})

test('새 계정 만들기를 직접 눌러야 최신 로그인 유지 값으로 한 번만 가입하고 200 회원 응답으로 로그인한다', async () => {
  const pending = pendingReply()
  await startSignupChoice(() => pending.promise)
  const remember = doc.querySelector('input[type=checkbox]')
  assert.ok(remember instanceof win.HTMLInputElement)
  await act(async () => { remember.click() })
  await credential(0)
  assert.deepEqual(requests.map(r => r.path), loginPaths)
  const submit = button(signupName)
  try {
    await act(async () => { submit.click(); submit.click() })
    for (const name of signupActions) assert.equal(button(name).disabled, true)
    assert.deepEqual(loggedIn, [])
  } finally {
    await act(async () => { pending.resolve(json(newUser)) })
  }
  assert.deepEqual(requests.map(r => r.path), [...loginPaths, signupPath])
  const request = requests[3]
  assert.equal(request.method, 'POST')
  assert.deepEqual(request.body, { signupTicket: signupRequired.signupTicket, rememberMe: true })
  assert.equal(request.headers['X-Requested-With'], 'fetch')
  assert.equal(request.headers['X-Planner-User'], undefined)
  assert.deepEqual(loggedIn, [newUser])
})

for (const [reason, status, data] of [
  ['다른 상태', 400, signupRequired],
  ['다른 코드', 409, { ...signupRequired, code: 'GOOGLE_LINK_REQUIRED' }],
  ['연결 티켓만 포함', 409, { ...linkRequired, code: 'GOOGLE_SIGNUP_REQUIRED' }],
  ['빈 가입 티켓', 409, { ...signupRequired, signupTicket: '  ' }],
  ['잘못된 이메일', 409, { ...signupRequired, email: 'invalid' }],
] as const) {
  test(`Google 로그인 응답이 잘못되면 가입이나 연결을 제안하지 않는다: ${reason}`, async () => {
    Object.assign(win, { google: sdk })
    const normal = reply
    reply = path => path === googleLoginPath ? json(data, status) : normal(path)
    await loginForm(); await credential(0)
    assert.ok(googleArea().querySelector('[role=alert]'))
    assert.equal(hasButton(signupName), false)
    assert.equal(hasButton(connectName), false)
    assert.equal(hasButton(confirmName), false)
    assert.deepEqual(requests.map(r => r.path), loginPaths)
    assert.deepEqual(loggedIn, [])
  })
}

for (const [reason, status, data] of [
  ['티켓 만료', 409, { code: 'GOOGLE_SIGNUP_EXPIRED', message: 'Google 인증을 다시 시작해 주세요.' }],
  ['다른 요청에서 먼저 가입', 409, { code: 'GOOGLE_SIGNUP_CONFLICT', message: 'Google 로그인을 다시 시도해 주세요.' }],
  ['잘못된 회원 정보', 200, { ...newUser, id: '8' }],
  ['200이 아닌 성공 응답', 201, newUser],
] as const) {
  test(`Google 가입 실패 시 티켓을 재사용하지 않고 새 인증부터 시작한다: ${reason}`, async () => {
    const normal = reply
    await startSignupChoice(() => json(data, status))
    await click(signupName); await credential(0)
    assert.ok(googleArea().querySelector('[role=alert]'))
    assert.equal(hasButton(signupName), false)
    assert.deepEqual(requests.map(r => r.path), [...loginPaths, signupPath])
    assert.deepEqual(requests[3].body, { signupTicket: signupRequired.signupTicket, rememberMe: false })
    assert.deepEqual(loggedIn, [])
    reply = normal
    await click('다시 시도'); await credential(1)
    assert.notEqual(configs[1].nonce, configs[0].nonce)
    assert.deepEqual(requests.map(r => r.path), [...loginPaths, signupPath, '/api/auth/google/nonce', googleLoginPath])
    assert.deepEqual(loggedIn, [user])
  })
}

test('가입을 요청한 화면이 닫히면 뒤늦은 성공 응답으로 로그인하지 않는다', async () => {
  const pending = pendingReply()
  await startSignupChoice(() => pending.promise)
  await click(signupName)
  await act(async () => { root.render(null) })
  await act(async () => { pending.resolve(json(newUser)) })
  assert.deepEqual(requests.map(r => r.path), [...loginPaths, signupPath])
  assert.deepEqual(loggedIn, [])
})

async function startAccountChoice(choose: () => Response | Promise<Response>) {
  Object.assign(win, { google: sdk })
  const normal = reply
  reply = path => path === googleLoginPath ? json(choiceRequired, 409) : path === choosePath ? choose() : normal(path)
  await loginForm(); await credential(0)
  assert.deepEqual(requests.map(r => r.path), loginPaths)
  assert.deepEqual(loggedIn, [])
  assert.deepEqual([...googleArea().querySelectorAll('button')].map(buttonName), [alternateName, primaryName, '취소'])
  for (const [name, email] of [[alternateName, user.email], [primaryName, newUser.email]]) {
    const description = button(name).getAttribute('aria-describedby')
    assert.ok(description)
    assert.equal(doc.getElementById(description)?.textContent, email)
  }
  assert.equal(doc.querySelector('input[type=email], input[type=password], iframe'), null)
  assert.ok(!doc.body.innerHTML.includes(choiceRequired.choiceTicket))
}

for (const [account, name, expected, rememberMe] of [
  ['alternate', alternateName, user, false], ['primary', primaryName, newUser, true],
] as const) {
  test(`연동 계정 선택: ${name} 클릭 후에만 최신 로그인 유지 값으로 한 번 요청한다`, async () => {
    const pending = pendingReply()
    await startAccountChoice(() => pending.promise)
    const remember = doc.querySelector('input[type=checkbox]')
    assert.ok(remember instanceof win.HTMLInputElement)
    if (rememberMe) await act(async () => { remember.click() })
    try {
      await act(async () => { button(name).click(); button(alternateName).click(); button(primaryName).click(); button('취소').click() })
      await credential(0)
      for (const label of [alternateName, primaryName, '취소']) assert.equal(button(label).disabled, true)
      assert.equal(remember.disabled, true)
      assert.deepEqual(loggedIn, [])
    } finally {
      await act(async () => { pending.resolve(json(expected)) })
    }
    assert.deepEqual(requests.map(r => r.path), [...loginPaths, choosePath])
    assert.equal(requests[3].method, 'POST')
    assert.equal(requests[3].headers['X-Planner-User'], undefined)
    assert.deepEqual(requests[3].body, { choiceTicket: choiceRequired.choiceTicket, account, rememberMe })
    assert.deepEqual(loggedIn, [expected])
  })
}

test('계정 선택 취소 시 두 이메일을 지우고 이전 팝업을 무시하며 새 인증을 시작할 수 있다', async () => {
  await startAccountChoice(() => json(user))
  await click('취소'); await credential(0)
  assert.equal(button('로그인').disabled, false)
  assert.deepEqual(requests.map(r => r.path), [...loginPaths, noncePath])
  for (const email of [user.email, newUser.email]) assert.ok(!doc.body.textContent.includes(email))
  assert.notEqual(configs[1].nonce, configs[0].nonce)
  assert.deepEqual(loggedIn, [])
})

for (const [reason, status, data] of [
  ['다른 상태', 400, choiceRequired],
  ['빈 선택 티켓', 409, { ...choiceRequired, choiceTicket: ' ' }],
  ['잘못된 Google 이메일', 409, { ...choiceRequired, email: 'invalid' }],
  ['기존 이메일 누락', 409, { ...choiceRequired, alternateEmail: undefined }],
  ['잘못된 기존 이메일', 409, { ...choiceRequired, alternateEmail: 'invalid' }],
  ['같은 이메일', 409, { ...choiceRequired, alternateEmail: newUser.email.toUpperCase() }],
] as const) {
  test(`잘못된 선택 요청은 계정 정보나 티켓을 노출하지 않는다: ${reason}`, async () => {
    Object.assign(win, { google: sdk })
    const normal = reply
    reply = path => path === googleLoginPath ? json({ ...data, message: choiceRequired.choiceTicket }, status) : normal(path)
    await loginForm(); await credential(0)
    assert.ok(googleArea().querySelector('[role=alert]'))
    for (const name of [alternateName, primaryName, signupName, confirmName]) assert.equal(hasButton(name), false)
    for (const text of [user.email, newUser.email, choiceRequired.choiceTicket]) assert.ok(!doc.body.innerHTML.includes(text))
    assert.deepEqual(requests.map(r => r.path), loginPaths)
    assert.deepEqual(loggedIn, [])
  })
}

for (const [status, data] of [
  [409, { code: 'GOOGLE_CHOICE_EXPIRED', message: choiceRequired.choiceTicket }],
  [401, { code: 'GOOGLE_PASSWORD_INVALID', message: user.email }],
  [200, { ...user, id: '7' }], [201, user],
] as const) {
  test(`계정 선택 실패(${status}) 시 티켓을 버리고 새 Google 인증만 허용한다`, async () => {
    const normal = reply
    await startAccountChoice(() => json(data, status))
    await click(alternateName); await credential(0)
    assert.match(googleArea().querySelector('[role=alert]')?.textContent ?? '', /Google 인증을 다시 시작/)
    for (const text of [user.email, newUser.email, choiceRequired.choiceTicket]) assert.ok(!doc.body.innerHTML.includes(text))
    assert.equal(hasButton(alternateName), false)
    assert.deepEqual(loggedIn, [])
    reply = normal
    await click('다시 시도'); await credential(1)
    assert.notEqual(configs[1].nonce, configs[0].nonce)
    assert.deepEqual(requests.map(r => r.path), [...loginPaths, choosePath, '/api/auth/google/nonce', googleLoginPath])
    assert.deepEqual(loggedIn, [user])
  })
}

test('계정 선택 도중 화면이 닫히면 뒤늦은 응답을 무시한다', async () => {
  const pending = pendingReply()
  await startAccountChoice(() => pending.promise)
  await click(alternateName)
  await act(async () => { root.render(null) })
  await act(async () => { pending.resolve(json(user)) })
  assert.deepEqual(requests.map(r => r.path), [...loginPaths, choosePath])
  assert.deepEqual(loggedIn, [])
})

test('choose의 401은 기존 세션을 확인하거나 자동 재전송하지 않는다', async () => {
  setCurrentUserId(7)
  reply = () => json({}, 401)
  assert.equal((await googleChoose(choiceRequired.choiceTicket, 'alternate', true)).status, 401)
  assert.deepEqual(requests.map(r => r.path), [choosePath])
})

test('pair·unpair POST 401은 기존 세션을 확인하되 연동·해제를 재전송하지 않는다', async () => {
  setCurrentUserId(7)
  const normal = reply
  reply = path => path === '/api/auth/me' ? normal(path) : json({}, 401)
  for (const action of ['pair', 'unpair']) assert.equal((await api('POST', `/api/auth/google/${action}`, {})).status, 401)
  assert.deepEqual(requests.map(r => r.path), ['/api/auth/google/pair', '/api/auth/me', '/api/auth/google/unpair', '/api/auth/me'])
})

test('pair GET 401은 같은 세션이 확인되면 한 번 다시 조회한다', async () => {
  setCurrentUserId(7)
  const normal = reply
  const path = '/api/auth/google/pair'
  let reads = 0
  reply = url => url !== path ? normal(url) : ++reads === 1 ? json({}, 401) : json({ paired: true })
  assert.equal((await api('GET', path)).status, 200)
  assert.deepEqual(requests.map(r => r.path), [path, '/api/auth/me', path])
})

async function startDifferentEmail(respond: () => Response | Promise<Response>) {
  setCurrentUserId(naverUser.id); Object.assign(win, { google: sdk })
  const normal = reply
  reply = path => path === linkPath ? json(differentEmail, 409) : path === linkConfirmPath ? respond()
    : path === '/api/auth/me' ? json(naverUser) : normal(path)
  await linkPanel(naverUser.email)
  assert.match(doc.body.textContent, /이메일이 다르면 기존 펜타스크 비밀번호로 확인/)
  await click(linkName); await credential(0)
  assert.deepEqual(requests.map(r => r.path), linkPaths)
  assert.ok(doc.body.textContent.includes(differentEmail.email))
  assert.ok(!doc.body.innerHTML.includes(differentEmail.linkTicket))
  assert.equal(doc.querySelector('input[type=email], iframe'), null)
  assert.equal(existingInput('password').value, '')
  assert.equal(button(linkConfirmName).type, 'submit')
  assert.equal(hasButton(signupName), false)
}

test('설정에서는 선택한 다른 Google 주소를 확인하고 기존 네이버 회원의 비밀번호로 한 번만 연결한다', async () => {
  const pending = pendingReply()
  await startDifferentEmail(() => pending.promise)
  await click(linkConfirmName)
  assert.deepEqual(requests.map(r => r.path), linkPaths, '빈 비밀번호는 전송하지 않는다')
  await changeInput('password', ' test-only ')
  const submit = button(linkConfirmName)
  try {
    await act(async () => { submit.click(); submit.click() })
    await credential(0)
    assert.equal(submit.disabled, true)
    assert.equal(button('취소').disabled, true)
    assert.doesNotMatch(doc.body.textContent, /Google 계정이 연결되어 있어요/)
  } finally {
    await act(async () => { pending.resolve(new Response(null, { status: 204 })) })
  }
  assert.deepEqual(requests.map(r => r.path), [...linkPaths, linkConfirmPath])
  assert.deepEqual(requests.map(r => r.method), ['GET', 'GET', 'POST', 'POST', 'POST'])
  assert.deepEqual(requests.map(r => r.body), [null, null, { purpose: 'link' }, { credential: 'mock-only' },
    { linkTicket: differentEmail.linkTicket, password: ' test-only ' }])
  assert.ok(requests.every(r => r.headers['X-Planner-User'] === String(naverUser.id) && r.headers['X-Requested-With'] === 'fetch'))
  assert.match(doc.body.textContent, /Google 계정이 연결되어 있어요/)
  assert.equal(doc.querySelector('input, iframe'), null)
  assert.deepEqual(buttons().map(buttonName), [pairName])
})

for (const [reason, status, data] of [
  ['다른 상태', 400, differentEmail],
  ['로그인용 코드', 409, { ...differentEmail, code: 'GOOGLE_LINK_REQUIRED' }],
  ['빈 티켓', 409, { ...differentEmail, linkTicket: '  ' }],
  ['누락된 메시지', 409, { ...differentEmail, message: undefined }],
  ['잘못된 주소', 409, { ...differentEmail, email: 'invalid' }],
] as const) {
  test(`설정에서 잘못된 Google 연결 응답은 비밀번호를 묻지 않는다: ${reason}`, async () => {
    setCurrentUserId(7); Object.assign(win, { google: sdk })
    const normal = reply
    reply = path => path === linkPath ? json(data, status) : normal(path)
    await linkPanel(); await click(linkName); await credential(0)
    assert.ok(doc.querySelector('[role=alert]'))
    assert.equal(doc.querySelector('input[type=password]'), null)
    assert.equal(hasButton(linkConfirmName), false)
    assert.equal(hasButton(pairName), false)
    assert.ok(!doc.body.innerHTML.includes(differentEmail.linkTicket))
    assert.deepEqual(requests.map(r => r.path), linkPaths)
  })
}

for (const settings of [false, true]) {
  const flow = settings ? '설정에서 다른 주소 연결' : '로그인에서 네이버 아이디 연결'
  const initial = settings ? linkPaths : loginPaths
  const path = settings ? linkConfirmPath : connectPath
  const submit = settings ? linkConfirmName : confirmName
  const success = () => settings ? new Response(null, { status: 204 }) : json(naverUser)
  const body = (password: string) => settings ? { linkTicket: differentEmail.linkTicket, password }
    : { signupTicket: signupRequired.signupTicket, email: naverUser.email, password, rememberMe: false }
  async function begin(respond: () => Response | Promise<Response>) {
    if (settings) return startDifferentEmail(respond)
    await startConnect(respond)
    await changeInput('email', naverUser.email)
  }

  test(`${flow}: 401 GOOGLE_PASSWORD_INVALID는 비밀번호만 지우고 동일 티켓으로 수동 재시도한다`, async () => {
    let attempts = 0
    await begin(() => attempts++ === 0 ? json({ code: 'GOOGLE_PASSWORD_INVALID', message: '비밀번호를 다시 확인해 주세요.' }, 401) : success())
    await changeInput('password', 'wrong'); await click(submit)
    assert.match(doc.querySelector('[role=alert]')?.textContent ?? '', /비밀번호/)
    assert.equal(existingInput('password').value, '')
    if (!settings) assert.equal(existingInput('email').value, naverUser.email)
    assert.equal(attempts, 1)
    assert.deepEqual(loggedIn, [])
    await changeInput('password', 'correct'); await click(submit)
    const sessionCheck = settings ? ['/api/auth/me'] : []
    assert.deepEqual(requests.map(r => r.path), [...initial, path, ...sessionCheck, path])
    assert.deepEqual(requests.filter(r => r.path === path).map(r => r.body), [body('wrong'), body('correct')])
    if (settings) assert.match(doc.body.textContent, /Google 계정이 연결되어 있어요/)
    else assert.deepEqual(loggedIn, [naverUser])
  })

  test(`${flow}: 취소하면 인증 정보를 버리고 이전 콜백 없이 새 인증부터 시작한다`, async () => {
    await begin(success)
    await changeInput('password', 'discard'); await click('취소'); await credential(0)
    assert.equal(hasButton(submit), false)
    assert.equal(hasButton(pairName), false)
    assert.ok(!doc.body.textContent.includes(differentEmail.email))
    assert.deepEqual(requests.map(r => r.path), settings ? initial : [...initial, noncePath])
    assert.deepEqual(loggedIn, [])
    if (settings) await click(linkName)
    await credential(1)
    assert.notEqual(configs[1].nonce, configs[0].nonce)
    if (!settings) await click(connectName)
    assert.equal(existingInput('password').value, '')
    assert.deepEqual(requests.map(r => r.path), [...initial, '/api/auth/google/nonce', settings ? linkPath : googleLoginPath])
  })

  test(`${flow}: 확인 도중 로그인 계정이 바뀌면 이전 티켓과 비밀번호를 전송하지 않는다`, async () => {
    await begin(success)
    await changeInput('password', 'discard')
    setCurrentUserId(newUser.id)
    await click(submit)
    assert.deepEqual(requests.map(r => r.path), initial)
    assert.deepEqual(loggedIn, [])
  })

  for (const [status, code] of [
    [409, 'GOOGLE_LINK_EXPIRED'], [409, 'GOOGLE_LINK_CONFLICT'], [429, 'TOO_MANY_ATTEMPTS'],
    [401, 'GOOGLE_AUTH_FAILED'], [503, 'SERVER_ERROR'], [settings ? 200 : 201, 'UNEXPECTED_SUCCESS'],
  ] as const) {
    test(`${flow}: ${status} ${code}이면 티켓 재사용이나 가입 없이 새 Google 인증으로 재시도한다`, async () => {
      await begin(() => json(status < 300 ? naverUser : { code, message: '다시 인증해 주세요.' }, status))
      await changeInput('password', 'test-only'); await click(submit); await credential(0)
      assert.ok(doc.querySelector('[role=alert]'))
      // 다시 인증해도 소용없는 충돌만 서버가 알려 준 이유를 보여 준다.
      if (!settings) assert.equal(doc.querySelector('[role=alert]')!.textContent === '다시 인증해 주세요.', code === 'GOOGLE_LINK_CONFLICT')
      assert.equal(hasButton(submit), false)
      assert.equal(hasButton(signupName), false)
      assert.equal(hasButton(pairName), settings && code === 'GOOGLE_LINK_CONFLICT')
      assert.deepEqual(loggedIn, [])
      await click('다시 시도')
      assert.notEqual(configs[1].nonce, configs[0].nonce)
      const sessionCheck = settings && status === 401 ? ['/api/auth/me'] : []
      assert.deepEqual(requests.map(r => r.path), [...initial, path, ...sessionCheck, '/api/auth/google/nonce'])
    })
  }
}

test('설정에서 미연결이면 Google 연결만 제안하고 충돌 후 연동을 직접 열었다가 취소할 수 있다', async () => {
  setCurrentUserId(7)
  const normal = reply
  reply = path => path === linkPath ? json(linkConflict, 409)
    : path === pairPath ? json({ linked: false, role: null, otherEmail: null, pairId: null }) : normal(path)
  await linkPanel()
  assert.deepEqual(buttons().map(buttonName), [linkName])
  assert.ok(!doc.body.textContent.includes(pairGuide))
  assert.equal(doc.querySelector('script, iframe'), null)
  assert.deepEqual(requests.map(r => r.path), [configPath, '/api/auth/google/status'])

  Object.assign(win, { google: sdk })
  await click(linkName); await credential(0)
  assert.deepEqual(requests.map(r => r.path), linkPaths)
  assert.ok(!doc.body.textContent.includes(pairGuide))
  proof.saveSettingsProof('verified', 600000)
  await click(pairName)
  assert.ok(doc.querySelector('dialog[open] iframe'))
  assert.deepEqual(requests.filter(r => r.path === pairPath).map(r => r.method), ['GET'])
  assert.deepEqual(requests.filter(r => r.path.endsWith('/nonce')).map(r => r.body), [{ purpose: 'link' }, { purpose: 'pair' }])
  const beforeCancel = requests.length
  await click('취소'); await credential(1)
  assert.equal(doc.querySelector('dialog[open], input, iframe'), null)
  assert.equal(requests.length, beforeCancel)
  assert.equal(button('다시 시도').disabled, false)
})

test('설정에서 다른 회원에게 이미 연결된 Google 계정은 거부하고 새 nonce로 같은 이메일을 선택하면 204로 완료한다', async () => {
  setCurrentUserId(7); Object.assign(win, { google: sdk })
  const normal = reply
  let attempts = 0
  reply = path => path === linkPath && attempts++ === 0 ? json(linkConflict, 409) : normal(path)
  await linkPanel(); await click(linkName); await credential(0)
  assert.match(doc.querySelector('[role=alert]')?.textContent ?? '', /이미 연결/)
  assert.equal(doc.querySelector('input[type=password]'), null)
  assert.equal(button(pairName).disabled, false)
  await click('다시 시도')
  assert.equal(hasButton(pairName), false)
  await credential(1)
  assert.equal(button(pairName).disabled, false)
  assert.deepEqual(requests.map(r => r.path), [...linkPaths, '/api/auth/google/nonce', linkPath])
  assert.equal(doc.querySelector('input[type=password]'), null)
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

test('설정 재방문 시 Google 연결 상태만 확인하고 연동 버튼을 누른 뒤에만 두 아이디를 조회한다', async () => {
  setCurrentUserId(7)
  const normal = reply
  reply = path => path.endsWith('/status') ? json({ linked: true })
    : path === pairPath ? json({ linked: true, role: 'primary', otherEmail: naverUser.email, pairId: 82 }) : normal(path)
  await linkPanel()
  assert.deepEqual(requests.map(r => r.path.split('/').pop()), ['config', 'status'])
  assert.equal(requests[1].headers['X-Planner-Background'], '1')
  assert.equal(requests[1].headers['X-Planner-User'], '7')
  assert.ok(!doc.body.textContent.includes(pairGuide))
  assert.match(doc.body.textContent, /Google 계정이 연결되어 있어요/)
  assert.deepEqual(buttons().map(buttonName), [pairName])
  assert.equal(doc.querySelector('dialog[open], script, iframe'), null)
  assert.equal(configs.length, 0)
  proof.saveSettingsProof('verified', 600000)
  await click(pairName)
  const dialog = doc.querySelector('dialog[open]')
  assert.ok(dialog)
  assert.ok(dialog.textContent.includes(settingsEmail))
  assert.ok(dialog.textContent.includes(naverUser.email))
  await click('확인')
  assert.equal(doc.querySelector('dialog[open], script, iframe'), null)
  assert.deepEqual(requests.map(r => [r.method, r.path]), [['GET', configPath], ['GET', '/api/auth/google/status'], ['GET', pairPath]])
})

test('인증된 설정에서도 기능 미설정이면 상태 확인이나 SDK 요청 없이 숨긴다', async () => {
  setCurrentUserId(7)
  reply = () => json({ enabled: false, clientId: '' })
  await linkPanel()
  assert.deepEqual(requests.map(r => r.path.split('/').pop()), ['config'])
  assert.equal(doc.body.textContent, '')
})

test('Google Calendar requests consent on click and imports only after a verified grant and selection', async t => {
  const { GoogleImport } = await server.ssrLoadModule('/src/review/GoogleImport.tsx')
  setCurrentUserId(user.id)
  const scope = 'https://www.googleapis.com/auth/calendar.events.owned.readonly'
  type Options = {
    prompt: string; scope: string; include_granted_scopes: boolean
    callback(grant: object): void; error_callback(error: { type: string }): void
  }
  const prompts: Options[] = []
  const oauth2 = {
    initTokenClient(options: Options) { return { requestAccessToken() { prompts.push(options) } } },
    hasGrantedAllScopes(grant: { scope: string }, requested: string) { return grant.scope === requested },
  }
  Object.assign(win, { google: { accounts: { ...sdk.accounts, oauth2 } } })
  const local = globalThis.fetch
  let reads = 0, changes = 0
  t.mock.method(globalThis, 'fetch', (path: string, options: RequestInit) => {
    if (path.startsWith('/api/')) return local(path, options)
    reads++
    assert.match(path, /^https:\/\/www\.googleapis\.com\/calendar\/v3\/calendars\/primary\/events\?/)
    return json({ items: [{ id: 'sample', summary: 'Sample event', start: { date: '2028-01-01' }, end: { date: '2028-01-02' } }] })
  })
  const normal = reply
  reply = path => path === '/api/calendar/ical' ? json({ created: 1, skipped: 0 }) : normal(path)
  await act(async () => root.render(createElement(GoogleImport, { onChanged() { changes++ } })))
  assert.equal(prompts.length, 0)
  const connect = () => click(/Google/)
  await connect()
  assert.equal(prompts[0].prompt, 'select_account consent')
  assert.equal(prompts[0].scope, scope)
  assert.equal(prompts[0].include_granted_scopes, false)
  await act(async () => prompts[0].error_callback({ type: 'popup_failed_to_open' }))
  assert.match(doc.body.textContent, /팝업|pop-up|ポップアップ/i)
  await connect()
  await act(async () => prompts[1].callback({ error: 'access_denied' }))
  await connect()
  await act(async () => prompts[2].callback({ access_token: 'fixture', scope: 'email' }))
  assert.equal(reads, 0)
  await connect()
  await act(async () => prompts[3].callback({ access_token: 'fixture', scope }))
  assert.equal(reads, 1)
  assert.equal(requests.length, 0)
  await act(async () => (doc.querySelectorAll('input[type=checkbox]')[1] as TestElement).click())
  await click(/가져오기|Import|取り込む/)
  assert.equal(requests.at(-1)?.method, 'POST')
  assert.equal(requests.at(-1)?.path, '/api/calendar/ical')
  assert.equal(changes, 1)
  await connect()
  setCurrentUserId(9)
  await act(async () => prompts[4].callback({ access_token: 'fixture', scope }))
  assert.equal(reads, 1)
})
