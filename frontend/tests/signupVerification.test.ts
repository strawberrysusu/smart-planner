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
const { default: SignupForm } = await vite.ssrLoadModule('/src/SignupForm.tsx')
const originalFetch = globalThis.fetch
const originalNow = Date.now
const email = 'new-planner@example.test'
const password = 'sample-test-only'
const user = { id: 9, email, nickname: '새플래너', situation: null, useType: null }
const calls: { method: string; path: string; body: unknown }[] = []
let responses: Response[] = []
let outbox: { kind: string; to: string; code: string }[] = []
let outboxEnabled = false
let signedUp = 0
let root: ReturnType<typeof createRoot>

const requested = () => Response.json({ message: '인증번호를 보내드렸어요. 10분 안에 입력해 주세요.' })
const invalidCode = () => Response.json(
  { message: '인증번호가 올바르지 않거나 만료되었습니다. 5회 실패하면 다시 요청해 주세요.' }, { status: 400 })

beforeEach(() => {
  calls.length = 0
  responses = []
  outbox = []
  outboxEnabled = false
  signedUp = 0
  globalThis.fetch = (async (path, options) => {
    if (path === '/api/auth/mail-outbox') {
      return outboxEnabled
        ? Response.json({ enabled: true, messages: outbox })
        : Response.json({ enabled: false, messages: [] }, { status: 404 })
    }
    calls.push({
      method: options?.method ?? 'GET',
      path: String(path),
      body: options?.body ? JSON.parse(String(options.body)) : null,
    })
    return responses.shift() ?? Response.json({ message: 'unexpected' }, { status: 500 })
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
  root.render(createElement(SignupForm, {
    onSignedUp: () => { signedUp++ },
    onGoLogin: assert.fail,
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
const fill = async () => {
  await type('email', ` ${email} `)
  await type('password', password)
  await type('passwordConfirm', password)
  await type('nickname', '새플래너')
}

test('가입은 인증번호를 보낸 뒤 확인까지 마쳐야 완료되고, 로컬 발송함 코드를 채울 수 있다', async () => {
  outboxEnabled = true
  outbox = [{ kind: 'signup', to: email, code: '246810' }]
  await mount(requested(), invalidCode(), Response.json(user, { status: 201 }))
  await fill()
  await clickButton('가입하기')
  assert.deepEqual(calls, [{
    method: 'POST',
    path: '/api/auth/signup',
    body: { email, password, nickname: '새플래너' },
  }])
  assert.equal(signedUp, 0)
  assert.ok(input('code'))
  assert.ok(doc.activeElement === input('code'))
  assert.match(doc.body.textContent ?? '', /인증번호를 보냈|인증번호를 보내드렸어요/)
  await act(async () => { await new Promise(resolve => setTimeout(resolve, 0)) })
  assert.match(doc.querySelector('.local-outbox')?.textContent ?? '', /246810/)

  await clickButton('이 코드 사용')
  assert.equal(input('code').value, '246810')

  await type('code', '12345')
  await clickButton('가입하기')
  assert.equal(input('code').getAttribute('aria-invalid'), 'true')
  assert.equal(calls.length, 1)

  await type('code', '111111')
  await clickButton('가입하기')
  assert.match(doc.getElementById('auth-code-error')?.textContent ?? '', /인증번호가 올바르지/)
  assert.equal(calls.length, 2)
  assert.equal(signedUp, 0)

  await clickButton('이 코드 사용')
  await clickButton('가입하기')
  assert.deepEqual(calls.at(-1), {
    method: 'POST',
    path: '/api/auth/signup/verify',
    body: { email, code: '246810' },
  })
  assert.equal(signedUp, 1)
})

test('재전송은 60초 뒤 가능하고 코드를 비우며, 10분이 지나면 제출을 막는다', async () => {
  let now = originalNow()
  Date.now = () => now
  await mount(requested(), requested(), requested())
  await fill()
  await clickButton('가입하기')
  assert.ok(button('60초 후 다시 요청').disabled)
  await type('code', '012345')
  await act(async () => { await new Promise(resolve => setTimeout(resolve, 0)) })
  assert.equal(doc.querySelector('.local-outbox'), null)

  now += 60_000
  await act(async () => { await new Promise(resolve => setTimeout(resolve, 1050)) })
  assert.ok(!button('인증번호 다시 받기').disabled)
  await clickButton('인증번호 다시 받기')
  assert.equal(input('code').value, '')
  assert.equal(calls.length, 2)

  now += 600_000
  await act(async () => { await new Promise(resolve => setTimeout(resolve, 1050)) })
  assert.match(doc.body.textContent ?? '', /만료/)
  assert.ok(button('가입하기').disabled)
  await clickButton('인증번호 다시 받기')
  assert.equal(calls.length, 3)
  assert.equal(input('code').value, '')
})

test('5번 틀리면 입력을 막고 새 인증번호를 요청하게 한다', async () => {
  await mount(requested(), invalidCode(), invalidCode(), invalidCode(), invalidCode(), invalidCode())
  await fill()
  await clickButton('가입하기')
  for (const wrong of ['111111', '222222', '333333', '444444', '555555']) {
    await type('code', wrong)
    await clickButton('가입하기')
  }
  assert.match(doc.body.textContent ?? '', /5회 시도했어요/)
  assert.ok(button('가입하기').disabled)
  assert.equal(calls.length, 6)
})

test('인증번호 확인 중 중복 이메일은 가입 화면으로 돌려보내 이메일 칸에 알린다', async () => {
  await mount(requested(), Response.json({ message: '이미 가입된 이메일입니다.' }, { status: 409 }))
  await fill()
  await clickButton('가입하기')
  await type('code', '123456')
  await clickButton('가입하기')
  assert.ok(input('email'))
  assert.equal(input('email').getAttribute('aria-invalid'), 'true')
  assert.match(doc.getElementById('auth-email-error')?.textContent ?? '', /이미 가입된/)
  assert.equal(signedUp, 0)
})

test('이메일 변경으로 돌아가면 입력값을 유지하고, 인증번호 요청 검증 실패는 해당 칸에 표시한다', async () => {
  await mount(Response.json({ message: '비밀번호가 너무 쉽습니다.' }, { status: 400 }), requested())
  await fill()
  await clickButton('가입하기')
  assert.equal(input('password').getAttribute('aria-invalid'), 'true')
  assert.match(doc.body.textContent ?? '', /비밀번호가 너무 쉽습니다/)

  await type('password', 'another-plan-88')
  await type('passwordConfirm', 'another-plan-88')
  await clickButton('가입하기')
  assert.ok(input('code'))
  await clickButton('이메일 변경')
  assert.equal(input('email').value, email)
  assert.equal(input('password').value, 'another-plan-88')
  assert.equal(input('passwordConfirm').value, 'another-plan-88')
  assert.equal(input('nickname').value, '새플래너')
})
