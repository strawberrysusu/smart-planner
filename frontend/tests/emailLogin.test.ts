import assert from 'node:assert/strict'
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
const originalFetch = globalThis.fetch
const originalNow = Date.now
const email = 'planner@example.test'
const user = { id: 7, email, nickname: '플래너', situation: null, useType: null }
const calls: { method: string; path: string; body: unknown }[] = []
const logged: { user: unknown; method?: string }[] = []
let responses: Response[] = []
let root: ReturnType<typeof createRoot>

const enabled = () => Response.json({ enabled: true, message: '이메일로 인증번호를 받을 수 있습니다.' })
const sent = () => Response.json({ message: '가입된 이메일이라면 인증번호를 보내드립니다. 10분 안에 입력해 주세요.' })
const error = (message: string, status = 400) => Response.json({ message }, { status })

beforeEach(() => {
  calls.length = 0
  logged.length = 0
  responses = []
  globalThis.fetch = (async (path, options) => {
    if (path === '/api/auth/google/config') return Response.json({ enabled: false })
    if (path === '/api/auth/mail-outbox') return Response.json({ enabled: false, messages: [] })
    calls.push({
      method: options?.method ?? 'GET',
      path: String(path),
      body: options?.body ? JSON.parse(String(options.body)) : null,
    })
    return responses.shift() ?? error('unexpected', 500)
  }) as typeof fetch
  root = createRoot(doc.body.appendChild(doc.createElement('div')) as unknown as Element)
})
afterEach(async () => {
  await act(async () => root.unmount())
  doc.body.replaceChildren()
  Date.now = originalNow
  globalThis.fetch = originalFetch
})
after(async () => { await vite.close(); await win.happyDOM.close() })

const mount = (...queue: Response[]) => act(async () => {
  responses = queue
  root.render(createElement(LoginForm, {
    notice: '',
    onLoggedIn: (loggedUser: unknown, method?: string) => logged.push({ user: loggedUser, method }),
    onGoSignup: assert.fail,
  }))
})
const input = (name: string) => {
  const node = doc.querySelector(`input[name="${name}"]`)
  assert.ok(node instanceof win.HTMLInputElement, name)
  return node as InstanceType<typeof win.HTMLInputElement>
}
const type = (name: string, value: string) => act(async () => {
  const node = input(name)
  Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(node, value)
  node.dispatchEvent(new win.Event('input', { bubbles: true }))
})
const button = (text: string) => {
  const found = [...doc.querySelectorAll('button')].find(node => (node.textContent ?? '').trim() === text)
  assert.ok(found, text)
  return found as InstanceType<typeof win.HTMLButtonElement>
}
const clickButton = (text: string) => act(async () => { button(text).click() })
const click = (selector: string) => act(async () => {
  const node = doc.querySelector(selector)
  assert.ok(node instanceof win.HTMLElement, selector)
  ;(node as InstanceType<typeof win.HTMLElement>).click()
})

test('이메일 인증번호로 로그인: 이메일 확인, 재전송 안내, 6자리 코드 검증과 로그인 유지', async () => {
  await mount(enabled(), sent(), error('인증번호가 올바르지 않거나 만료되었습니다. 5회 실패하면 다시 요청해 주세요.'), Response.json(user))
  await clickButton('이메일 인증번호로 로그인')
  assert.ok(input('email'))
  assert.ok(doc.activeElement === input('email'))
  assert.equal(doc.querySelector('input[name="password"]'), null)
  assert.deepEqual(calls, [{ method: 'GET', path: '/api/auth/email-login/config', body: null }])

  await type('email', 'bad')
  await clickButton('인증번호 받기')
  assert.equal(input('email').getAttribute('aria-invalid'), 'true')
  assert.equal(calls.length, 1)

  await type('email', ` ${email} `)
  await clickButton('인증번호 받기')
  assert.deepEqual(calls.at(-1), { method: 'POST', path: '/api/auth/email-login/request', body: { email } })
  assert.ok(input('code'))
  assert.ok(doc.activeElement === input('code'))
  assert.match(doc.body.textContent ?? '', /스팸함/)

  await type('code', '12345')
  await clickButton('로그인')
  assert.equal(input('code').getAttribute('aria-invalid'), 'true')
  assert.equal(calls.length, 2)

  await type('code', '111111')
  await clickButton('로그인')
  assert.match(doc.getElementById('auth-code-error')?.textContent ?? '', /인증번호가 올바르지/)
  assert.equal(calls.length, 3)

  await click('input[type=checkbox]')
  await type('code', '012345')
  await clickButton('로그인')
  assert.deepEqual(calls.at(-1), {
    method: 'POST',
    path: '/api/auth/email-login/verify',
    body: { email, code: '012345', rememberMe: true },
  })
  assert.deepEqual(logged, [{ user, method: 'email' }])
})

test('재전송은 60초 뒤 가능하고 10분이 지나면 코드 제출을 막는다', async () => {
  let now = originalNow()
  Date.now = () => now
  await mount(enabled(), sent(), sent())
  await clickButton('이메일 인증번호로 로그인')
  await type('email', email)
  await clickButton('인증번호 받기')
  assert.ok(button('60초 후 다시 요청').disabled)
  await type('code', '012345')

  now += 60_000
  await act(async () => { await new Promise(resolve => setTimeout(resolve, 1050)) })
  assert.ok(!button('인증번호 다시 받기').disabled)
  await clickButton('인증번호 다시 받기')
  assert.equal(input('code').value, '')
  assert.equal(calls.length, 3)

  now += 600_000
  await act(async () => { await new Promise(resolve => setTimeout(resolve, 1050)) })
  assert.match(doc.body.textContent ?? '', /만료/)
  assert.ok(button('로그인').disabled)
  assert.equal(calls.length, 3)
})

test('이메일 변경과 입력 화면으로 돌아가기, 비밀번호 로그인으로 복귀', async () => {
  await mount(enabled(), sent())
  await clickButton('이메일 인증번호로 로그인')
  await type('email', email)
  await clickButton('인증번호 받기')
  await type('code', '012345')
  await clickButton('이메일 변경')
  assert.equal(input('email').value, email)
  assert.ok(button('인증번호 입력으로 돌아가기'))

  await type('email', 'another@example.test')
  assert.equal([...doc.querySelectorAll('button')].some(node => node.textContent?.trim() === '인증번호 입력으로 돌아가기'), false)
  await type('email', email)
  await clickButton('인증번호 입력으로 돌아가기')
  assert.equal(input('code').value, '')
  assert.equal(calls.length, 2)

  await clickButton('비밀번호로 로그인')
  assert.ok(input('password'))
})

test('메일 미설정 안내와 다시 확인 후 요청 중 503이면 이메일 로그인 화면을 닫는다', async () => {
  await mount(Response.json({ enabled: false, message: '메일 발송이 설정되지 않아 이메일 로그인을 사용할 수 없습니다.' }))
  await clickButton('이메일 인증번호로 로그인')
  assert.match(doc.body.textContent ?? '', /메일 발송이 설정되지 않아/)
  assert.equal(doc.querySelector('form'), null)
  await clickButton('비밀번호로 로그인')
  assert.ok(input('password'))
})

test('설정 조회 실패는 다시 확인하고, 요청 중 503이면 대체 안내를 보여 준다', async () => {
  await mount(error('일시 오류', 500), enabled(), error('메일 미설정', 503))
  await clickButton('이메일 인증번호로 로그인')
  assert.match(doc.body.textContent ?? '', /일시 오류/)
  await clickButton('다시 확인하기')
  assert.ok(input('email'))
  await type('email', email)
  await clickButton('인증번호 받기')
  assert.match(doc.body.textContent ?? '', /메일 미설정/)
  assert.equal(doc.querySelector('form'), null)
  assert.deepEqual(calls.map(call => [call.method, call.path]), [
    ['GET', '/api/auth/email-login/config'],
    ['GET', '/api/auth/email-login/config'],
    ['POST', '/api/auth/email-login/request'],
  ])
})
