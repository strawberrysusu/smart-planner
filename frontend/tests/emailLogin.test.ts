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
    if (path === '/api/auth/social/config' && options?.method === 'GET') return Response.json({ naver: false, kakao: false })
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

const recovery = () => Response.json({
  code: 'ACCOUNT_RECOVERY_REQUIRED', recoveryTicket: 'mock-recovery', scheduledFor: '2030-01-02T09:15:24.812345',
}, { status: 409 })

async function pendingPassword(...more: Response[]) {
  await mount(recovery(), ...more)
  await type('email', email)
  await type('password', 'test-only')
  await clickButton('로그인')
}

test('비밀번호를 맞혀도 복구 전에는 로그인하지 않고, 탈퇴 유지 시 비밀번호와 확인값을 버린다', async () => {
  await pendingPassword(Response.json(user))
  assert.deepEqual(logged, [])
  assert.equal(doc.activeElement?.textContent, '탈퇴 신청을 취소할까요?')
  assert.equal(doc.querySelector('time')?.textContent, '2030-01-02 09:15:24')
  assert.match(doc.body.textContent, /영구 삭제.*한국 시간.*팀에는 다시 가입/)
  assert.doesNotMatch(doc.body.innerHTML, /mock-recovery|test-only/)
  assert.equal(doc.querySelector('input'), null)
  await clickButton('탈퇴 신청 유지')
  assert.equal(input('password').value, '')
  assert.equal(input('email').value, email)
  assert.deepEqual(calls.map(c => c.path), ['/api/auth/login'])
  assert.deepEqual(logged, [])
  await type('password', 'test-only')
  await clickButton('로그인')
  assert.deepEqual(logged, [{ user, method: 'email' }])
})

for (const sentReset of [false, true]) {
  test('비밀번호 찾기에서 탈퇴 유예 안내를 보고 이메일 인증으로 이동한다 ' + (sentReset ? '요청 후' : '요청 전'), async () => {
    const resetResponse = Response.json({ message: '비밀번호를 재설정할 수 있는 계정에만 인증번호를 보내드립니다. 10분 안에 입력해 주세요.' })
    await mount(enabled(), ...(sentReset ? [resetResponse] : []), enabled(), sent(), recovery())
    await clickButton('비밀번호 찾기')
    const address = doc.querySelector('dialog input[name="email"]')
    assert.ok(address instanceof win.HTMLInputElement)
    await act(async () => {
      Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(address, email)
      address.dispatchEvent(new win.Event('input', { bubbles: true }))
    })
    if (sentReset) await clickButton('인증번호 받기')
    assert.match(doc.querySelector('dialog')?.textContent ?? '', /탈퇴 신청 중에는.*15일/)
    await click('dialog .recovery-login')
    assert.equal(doc.querySelector('dialog'), null)
    assert.equal(input('email').value, email)
    assert.equal(doc.querySelector('input[type="password"]'), null)
    await clickButton('인증번호 받기')
    await type('code', '012345')
    await clickButton('로그인')
    assert.equal(doc.activeElement?.textContent, '탈퇴 신청을 취소할까요?')
    assert.deepEqual(calls.map(c => c.path), [
      '/api/auth/password-reset/config', ...(sentReset ? ['/api/auth/password-reset/request'] : []),
      '/api/auth/email-login/config', '/api/auth/email-login/request', '/api/auth/email-login/verify',
    ])
    assert.deepEqual(logged, [])
  })
}

test('이메일 코드 확인 후 복구를 선택하면 확인값만 한 번 전송하고 로그인한다', async () => {
  await mount(enabled(), sent(), recovery(), Response.json(user))
  await clickButton('이메일 인증번호로 로그인')
  await type('email', email)
  await clickButton('인증번호 받기')
  await type('code', '012345')
  await clickButton('로그인')
  assert.deepEqual(logged, [])
  assert.equal(doc.querySelector('input[name=code]'), null)
  const restore = button('계정 복구하고 로그인')
  await act(async () => { restore.click(); restore.click() })
  assert.deepEqual(calls.slice(3), [{ method: 'POST', path: '/api/auth/recover', body: { recoveryTicket: 'mock-recovery' } }])
  assert.deepEqual(logged, [{ user, method: 'email' }])
})

for (const [code, expected] of [
  ['ACCOUNT_RECOVERY_EXPIRED', /만료/],
  ['ACCOUNT_RECOVERY_CLOSED', /기한이 지났어요/],
  ['SERVER_ERROR', /복구 결과를 확인하지 못했어요/],
] as const) {
  test('복구 요청 실패 시 확인값을 재사용하지 않고 로그인으로 돌아간다 ' + code, async () => {
    await pendingPassword(Response.json({ code }, { status: code === 'SERVER_ERROR' ? 500 : 409 }))
    await clickButton('계정 복구하고 로그인')
    assert.match(doc.querySelector('[role=alert]')?.textContent ?? '', expected)
    assert.equal(input('password').value, '')
    assert.deepEqual(calls.map(c => c.path), ['/api/auth/login', '/api/auth/recover'])
    assert.deepEqual(logged, [])
  })
}

test('브라우저에서 페이지를 벗어나면 복구 화면을 유지하지 않는다', async () => {
  await pendingPassword()
  await act(async () => { win.dispatchEvent(new win.Event('pagehide')) })
  assert.equal(input('password').value, '')
  assert.deepEqual(calls.map(c => c.path), ['/api/auth/login'])
  assert.deepEqual(logged, [])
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
