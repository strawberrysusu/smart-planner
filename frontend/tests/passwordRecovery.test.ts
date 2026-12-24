import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { act, createElement } from 'react'
import { Window } from 'happy-dom'
import { createServer } from 'vite'

const win = new Window({ width: 390, settings: { disableJavaScriptFileLoading: true } })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const server = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: Recovery } = await server.ssrLoadModule('/src/PasswordRecovery.tsx')
const originalFetch = globalThis.fetch
const email = 'planner@example.test'
const secret = 'MockOnly-49x'
const originalNow = Date.now
const calls: unknown[] = []
const json = (message: string, status = 200) => Response.json({ message }, { status })
const enabled = () => Response.json({ enabled: true, message: '사용 가능' })
const sent = () => json('비밀번호를 재설정할 수 있는 계정에만 인증번호를 보내드립니다. 10분 안에 입력해 주세요.')
let root: ReturnType<typeof createRoot>
let opener: InstanceType<typeof win.HTMLButtonElement>
let responses: Response[]
const dialog = () => doc.querySelector('dialog')!
const input = (name: string) => doc.querySelector(`input[name="${name}"]`) as InstanceType<typeof win.HTMLInputElement>
const button = (text: string) => {
  const found = [...dialog().querySelectorAll('button')].find(b => (b.getAttribute('aria-label') || b.textContent) === text)
  assert.ok(found, text)
  return found
}
const click = (text: string) => act(async () => { button(text).click() })
const type = (name: string, value: string) => act(async () => {
  const node = input(name)
  Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(node, value)
  node.dispatchEvent(new win.Event('input', { bubbles: true }))
})
const key = (key: string, shiftKey = false) => act(async () => {
  doc.activeElement!.dispatchEvent(new win.KeyboardEvent('keydown', { key, shiftKey, bubbles: true, cancelable: true }))
})
const mount = (...queue: Response[]) => act(async () => {
  responses = queue
  root.render(createElement(Recovery, { initialEmail: ` ${email} `, onClose: () => root.render(null) }))
})
const fill = async () => {
  await type('code', '012345')
  await type('newPassword', secret)
  await type('repeat', secret)
}

beforeEach(() => {
  calls.length = 0
  globalThis.fetch = async (path, options) => {
    calls.push([options?.method, path, options?.body ? JSON.parse(String(options.body)) : null])
    return responses.shift() ?? json('unexpected', 500)
  }
  opener = doc.createElement('button')
  doc.body.append(opener)
  opener.focus()
  root = createRoot(doc.body.appendChild(doc.createElement('div')) as unknown as HTMLElement)
})
afterEach(async () => {
  await act(async () => root.unmount())
  doc.body.replaceChildren()
  Date.now = originalNow
  globalThis.fetch = originalFetch
})
after(async () => { await server.close(); await win.happyDOM.close() })

test('모달 열기, 양방향 Tab 순환, Escape와 초점 복귀', async () => {
  await mount(enabled())
  assert.ok(dialog().open)
  assert.ok(doc.activeElement === input('email'))
  button('인증번호 받기').focus()
  await key('Tab')
  assert.ok(doc.activeElement === button('닫기'))
  await key('Tab', true)
  assert.ok(doc.activeElement === button('인증번호 받기'))
  await key('Escape')
  assert.ok(!dialog())
  assert.ok(doc.activeElement === opener)
})

test('항목별 오류, 비밀번호 보기, 앞자리 0 보존, 완료 후 로그인으로 복귀', async () => {
  await mount(enabled(), sent(), json('비밀번호를 변경했습니다.'))
  assert.equal(input('email').value, email)
  await type('email', 'bad')
  await click('인증번호 받기')
  assert.equal(input('email').getAttribute('aria-invalid'), 'true')
  await type('email', email)
  await click('인증번호 받기')
  assert.match(dialog().textContent, /비밀번호를 재설정할 수 있는 계정에만 인증번호를 보내드립니다/)
  assert.ok(doc.activeElement === input('code'))
  await type('code', '12345a')
  await type('newPassword', '가'.repeat(25))
  await click('비밀번호 변경')
  assert.equal(dialog().querySelectorAll('[aria-invalid=true]').length, 3)
  assert.equal(calls.length, 2)
  await fill()
  await click('새 비밀번호 보기')
  assert.equal(input('newPassword').type, 'text')
  assert.equal(input('repeat').type, 'password')
  await click('새 비밀번호 숨기기')
  await click('비밀번호 변경')
  assert.deepEqual(calls, [
    ['GET', '/api/auth/password-reset/config', null],
    ['POST', '/api/auth/password-reset/request', { email }],
    ['POST', '/api/auth/password-reset/confirm', { email, code: '012345', newPassword: secret }],
  ])
  assert.match(dialog().textContent, /다시 로그인/)
  assert.equal(dialog().querySelectorAll('input').length, 0)
  await click('로그인으로 돌아가기')
  assert.ok(doc.activeElement === opener)
})

test('메일 미설정 시 요청 없이 대체 경로만 안내', async () => {
  await mount(Response.json({ enabled: false, message: '메일 미설정' }))
  for (const word of ['메일 미설정', '저장된 비밀번호', '설정', 'Google']) assert.ok(dialog().textContent.includes(word))
  assert.ok(!dialog().querySelector('form'))
  assert.equal(calls.length, 1)
})

test('설정 재조회 후 요청 중 503이면 도움말로 전환', async () => {
  await mount(json('일시 오류', 500), enabled(), json('메일 미설정', 503))
  await click('다시 확인하기')
  await click('인증번호 받기')
  assert.match(dialog().textContent, /메일 미설정/)
  assert.ok(!dialog().querySelector('form'))
})

test('429 요청 제한은 재시도 대기 표시', async () => {
  await mount(enabled(), json('요청이 너무 많습니다.', 429))
  await click('인증번호 받기')
  assert.ok(button('60초 후 다시 요청').disabled)
  assert.match(dialog().textContent, /요청이 너무 많습니다/)
})

test('비밀번호 오류와 인증 실패 횟수 구분, 5회 실패 후 새 번호 필요', async () => {
  await mount(enabled(), sent(), json('비밀번호가 너무 쉽습니다.', 400), ...Array.from({length: 5}, () => json('인증번호 오류', 400)))
  await click('인증번호 받기')
  await fill()
  await click('비밀번호 변경')
  assert.ok(doc.activeElement === input('newPassword'))
  for (let i = 0; i < 5; i++) {
    assert.ok(!button('비밀번호 변경').disabled)
    await click('비밀번호 변경')
    assert.ok(doc.activeElement === input('code'))
  }
  assert.ok(button('비밀번호 변경').disabled)
  assert.match(dialog().textContent, /새 인증번호/)
})

test('재요청은 60초 이후, 재발급 시 번호 초기화, 10분 경과 후 제출 차단', async () => {
  const start = originalNow()
  Date.now = () => start
  await mount(enabled(), sent(), sent())
  await click('인증번호 받기')
  await fill()
  assert.ok(button('60초 후 다시 요청').disabled)
  Date.now = () => start + 60_000
  await act(async () => { await new Promise(resolve => setTimeout(resolve, 1050)) })
  await click('인증번호 다시 받기')
  assert.equal(input('code').value, '')
  await type('code', '123456')
  Date.now = () => start + 660_000
  await click('비밀번호 변경')
  assert.match(dialog().textContent, /만료/)
  assert.ok(button('비밀번호 변경').disabled)
  assert.equal(calls.length, 3)
})

test('이메일 변경 후 같은 유효 요청만 다시 열고 비밀 입력과 추가 발송은 남기지 않는다', async () => {
  let now = originalNow()
  Date.now = () => now
  const resume = '인증번호 입력으로 돌아가기'
  await mount(enabled(), sent())
  await click('인증번호 받기'); await fill(); await click('이메일 변경')
  await type('email','another@example.test')
  assert.ok(!dialog().textContent.includes(resume))
  await type('email',email)
  await click(resume)
  assert.ok(doc.activeElement === input('code'))
  for (const name of ['code','newPassword','repeat']) assert.equal(input(name).value,'')
  await click('이메일 변경'); now += 601000
  await click(resume)
  assert.ok(input('email')); assert.ok(!input('code')); assert.equal(calls.length,2)
})
