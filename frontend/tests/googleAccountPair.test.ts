import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { Window, type HTMLElement as TestElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/', settings: { disableJavaScriptFileLoading: true } })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const proof = await vite.ssrLoadModule('/src/settingsProof.ts')
const { ScheduleAccountHelp, GooglePairButton } = await vite.ssrLoadModule('/src/ui/components/ScheduleAccountHelp.tsx')
const { setCurrentUserId } = await vite.ssrLoadModule('/src/api.ts')
const realFetch = globalThis.fetch
const current = { id: 7, email: 'google@example.test', nickname: '현재', situation: null, useType: null }
const alternate = { ...current, id: 13, email: 'planner@example.test', nickname: '기존' }
const unlinked = { linked: false, role: null, otherEmail: null, pairId: null }
const pairPath = '/api/auth/google/pair'
const unpairPath = '/api/auth/google/unpair'
const noncePath = '/api/auth/google/nonce'
const helpTitle = '기존 일정이 안 보이나요?'
const pairTitle = '다른 아이디와 연동하기'
const requests: { method: string; path: string; body: unknown }[] = []
const posts = (path: string) => requests.filter(r => r.method === 'POST' && r.path === path).map(r => r.body)
const unexpected: string[] = []
const configs: { nonce: string; callback: (response: { credential?: string }) => void }[] = []
let root: ReturnType<typeof createRoot>
let status: () => Response
let pair: () => Response | Promise<Response>
let unpair: () => Response
let logoutCount: number
let userForRequest: typeof current

Object.assign(win, { google: { accounts: { id: {
  initialize(config: typeof configs[number]) { configs.push(config) },
  renderButton(host: TestElement) { host.appendChild(doc.createElement('iframe')) },
} } } })

beforeEach(() => {
  requests.length = unexpected.length = configs.length = logoutCount = 0
  doc.body.replaceChildren()
  root = createRoot(doc.body.appendChild(doc.createElement('div')) as unknown as Element)
  status = () => Response.json(unlinked)
  pair = () => Response.json(alternate)
  unpair = () => new Response(null, { status: 204 })
  globalThis.fetch = async (url, init) => {
    const path = String(url)
    const method = init?.method ?? 'GET'
    requests.push({ method, path, body: typeof init?.body === 'string' ? JSON.parse(init.body) : null })
    switch (`${method} ${path}`) {
      case 'GET /api/calendar/account-summary': return Response.json({ activeCount: 0, googleLinked: userForRequest.id === current.id })
      case 'GET /api/auth/google/config': return Response.json({ enabled: true, clientId: 'test-client' })
      case 'GET /api/auth/me': return Response.json(userForRequest)
      case `GET ${pairPath}`: return status()
      case `POST ${noncePath}`: return Response.json({ nonce: `mock-${posts(noncePath).length}` })
      case `POST ${pairPath}`: return pair()
      case `POST ${unpairPath}`: return unpair()
      default:
        unexpected.push(`${method} ${path}`)
        return new Response(null, { status: 404 })
    }
  }
})

afterEach(async () => {
  await act(async () => root.unmount())
  proof.clearSettingsProof()
  globalThis.fetch = realFetch
  assert.deepEqual(unexpected, [])
  assert.equal(logoutCount, 0)
})
after(async () => { await vite.close(); await win.happyDOM.close() })

function button(name: string) {
  const matches = [...doc.querySelectorAll('button')].filter(b => {
    const label = (b.getAttribute('aria-label') ?? b.textContent).trim()
    return label === name
  })
  assert.equal(matches.length, 1, name)
  return matches[0]
}
const click = (name: string) => act(async () => { button(name).click() })
const input = (type: 'email' | 'password', value: string) => act(async () => {
  const field = doc.querySelector(`input[type=${type}]`)
  assert.ok(field instanceof win.HTMLInputElement)
  Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(field, value)
  field.dispatchEvent(new win.Event('input', { bubbles: true }))
})

async function openHelp(user = current) {
  userForRequest = user
  setCurrentUserId(user.id)
  proof.saveSettingsProof('verified', 600000)
  await act(async () => root.render(createElement(ScheduleAccountHelp, {
    email: user.email,
    onLogout: () => { logoutCount++ },
  })))
  assert.ok(!doc.querySelector('dialog[open]'))
  assert.deepEqual(requests, [])
  await click(helpTitle)
  const dialog = doc.querySelector('dialog[open]')
  assert.ok(dialog)
  assert.ok(dialog.textContent.includes(user.email))
  return dialog
}

test('계정 도움말을 열고 닫기만 하면 인증, 연동, 로그아웃을 시작하지 않는다', async () => {
  const dialog = await openHelp()
  assert.equal(dialog.querySelector('h2')?.textContent, helpTitle)
  assert.ok(dialog.textContent.includes('일정 0건'))
  assert.ok(dialog.textContent.includes('Google 연결됨'))
  assert.ok(!dialog.querySelector('input[type=password], iframe'))
  await click('도움말 닫기')
  assert.ok(!doc.querySelector('dialog[open]'))
  assert.ok(doc.activeElement === button(helpTitle))
  assert.deepEqual(requests.filter(r => r.method !== 'GET'), [])
})

async function openPair(user = current) {
  const dialog = await openHelp(user)
  assert.deepEqual(requests.map(r => r.path), ['/api/calendar/account-summary'])
  await click(pairTitle)
  assert.equal(dialog.querySelector('h2')?.textContent, pairTitle)
  assert.equal(requests.filter(r => r.path === pairPath && r.method === 'GET').length, 1)
  return dialog
}

async function startGoogle() {
  const dialog = await openPair()
  assert.ok(!dialog.querySelector('input[type=password]'))
  assert.doesNotMatch(dialog.textContent, /연동 해제/)
  assert.match(dialog.textContent, /일정과 팀은 합치지/)
  assert.deepEqual(posts(noncePath), [{ purpose: 'pair' }])
  assert.deepEqual(configs.map(c => c.nonce), ['mock-1'], dialog.textContent)
  assert.ok(doc.activeElement === dialog.querySelector('h2'))
  assert.ok(dialog.querySelector('iframe'))
  return dialog
}

const accept = () => act(async () => { configs[0].callback({ credential: 'test-only' }) })

async function renderSettingsPair(disabled?: boolean) {
  userForRequest = current
  setCurrentUserId(current.id)
  proof.saveSettingsProof('verified', 600000)
  await act(async () => root.render(createElement(GooglePairButton, { email: current.email, disabled })))
  assert.ok(!doc.querySelector('dialog[open]'))
  assert.deepEqual(requests, [])
  return button(pairTitle)
}

async function openSettingsPair() {
  const trigger = await renderSettingsPair()
  await act(async () => trigger.click())
  const dialog = doc.querySelector('dialog[open]')
  assert.ok(dialog)
  assert.equal(dialog.querySelector('h2')?.textContent, pairTitle)
  assert.ok(!dialog.textContent.includes(helpTitle))
  assert.equal(requests.filter(r => r.method === 'GET' && r.path === pairPath).length, 1)
  return dialog
}

function assertSettingsClosed() {
  assert.ok(!doc.querySelector('dialog[open]'))
  assert.ok(doc.activeElement === button(pairTitle))
  assert.ok(!requests.some(r => r.path === '/api/calendar/account-summary'))
  assert.deepEqual(posts(pairPath), [])
  assert.deepEqual(posts(unpairPath), [])
}

test('설정에서 연동 버튼이 비활성화되어 있으면 창을 열거나 상태를 조회하지 않는다', async () => {
  const trigger = await renderSettingsPair(true)
  assert.equal(trigger.disabled, true)
  await act(async () => trigger.click())
  assert.ok(!doc.querySelector('dialog[open]'))
  assert.deepEqual(requests, [])
})

test('설정에서 미연동 계정은 요약 없이 Google 확인을 열고 취소하면 버튼으로 초점이 돌아온다', async () => {
  const dialog = await openSettingsPair()
  assert.ok(doc.activeElement === dialog.querySelector('h2'))
  assert.ok(dialog.querySelector('iframe'))
  assert.ok(!dialog.querySelector('input[type=password]'))
  assert.deepEqual(posts(noncePath), [{ purpose: 'pair' }])
  await click('취소')
  assertSettingsClosed()
  await accept()
  assertSettingsClosed()
})

test('설정에서 연동된 두 이메일을 바로 표시하고 해제 취소 시 도움말로 가지 않고 닫는다', async () => {
  status = () => Response.json({ linked: true, role: 'primary', otherEmail: alternate.email, pairId: 82 })
  const dialog = await openSettingsPair()
  assert.ok(dialog.textContent.includes(current.email))
  assert.ok(dialog.textContent.includes(alternate.email))
  assert.ok(!dialog.querySelector('iframe, input'))
  await click('연동 해제')
  assert.equal(button('연동 해제 확인').disabled, false)
  await click('취소')
  assertSettingsClosed()
  assert.deepEqual(posts(noncePath), [])
})

test('설정에서 연동 상태 조회 실패 시 오류에 초점을 두고 인증 없이 확인으로 닫는다', async () => {
  status = () => new Response(null, { status: 503 })
  const dialog = await openSettingsPair()
  const alert = dialog.querySelector('[role=alert]')
  assert.ok(alert && doc.activeElement === alert)
  assert.match(alert.textContent, /연동 상태/)
  assert.ok(!dialog.querySelector('iframe, input'))
  assert.deepEqual(posts(noncePath), [])
  await click('확인')
  assertSettingsClosed()
})

async function fillForm() {
  const dialog = await startGoogle()
  await accept()
  assert.match(dialog.textContent, /기존 펜타스크 이메일/)
  assert.match(dialog.textContent, /기존 펜타스크 비밀번호/)
  await input('email', alternate.email)
  await input('password', 'mock-password')
  assert.deepEqual(posts(pairPath), [])
  return dialog
}

test('Google 연결과 다른 아이디 연동은 별개이며 취소한 Google 팝업의 늦은 응답은 무시한다', async () => {
  const dialog = await startGoogle()
  await click('취소')
  await accept()
  assert.equal(dialog.querySelector('h2')?.textContent, helpTitle)
  assert.ok(!dialog.querySelector('input[type=password], iframe'))
  assert.deepEqual(posts(pairPath), [])
})

test('Google 재인증에 실패하면 기존 계정 비밀번호를 받거나 연동하지 않는다', async () => {
  const dialog = await startGoogle()
  await act(async () => { configs[0].callback({}) })
  assert.ok(dialog.querySelector('[role=alert]'))
  assert.ok(!dialog.querySelector('input[type=password]'))
  assert.deepEqual(posts(pairPath), [])
})

test('기존 아이디 입력 후 취소하면 전송하지 않고 다음 연동에서 다시 본인 확인을 요구한다', async () => {
  const dialog = await fillForm()
  const previous = dialog.querySelector('input[type=password]')
  assert.ok(previous instanceof win.HTMLInputElement)
  assert.equal(previous.value, 'mock-password')
  await click('취소')
  assert.equal(previous.value, '')
  await click(pairTitle)
  assert.ok(!dialog.querySelector('input[type=password]'))
  assert.ok(dialog.querySelector('iframe'))
  assert.deepEqual(posts(pairPath), [])
  assert.deepEqual(configs.map(c => c.nonce), ['mock-1', 'mock-2'])
  await act(async () => { configs[1].callback({ credential: 'second' }) })
  const password = dialog.querySelector('input[type=password]')
  assert.ok(password instanceof win.HTMLInputElement)
  assert.equal(password.value, '')
})

test('기존 계정 재인증 실패 시 일회용 Google 인증을 자동 재전송하지 않는다', async () => {
  pair = () => Response.json({ message: '기존 계정 정보를 다시 확인해 주세요.' }, { status: 401 })
  const dialog = await fillForm()
  await click('연동하고 기존 일정 열기')
  assert.deepEqual(posts(pairPath), [{ credential: 'test-only', email: alternate.email, password: 'mock-password', rememberMe: false }])
  assert.match(dialog.querySelector('[role=alert]')?.textContent ?? '', /계정 확인에 실패/)
  assert.ok(!dialog.querySelector('input[type=password]'))
  await click('Google 계정 다시 확인')
  assert.deepEqual(configs.map(c => c.nonce), ['mock-1', 'mock-2'])
  assert.equal(posts(pairPath).length, 1)
})

for (const role of ['primary', 'alternate'] as const) {
  test(`${role}에서 상대 이메일을 표시하고 연동 해제는 재확인 전까지 전송하지 않는다`, async () => {
    const [user, other] = role === 'primary' ? [current, alternate] : [alternate, current]
    status = () => Response.json({ linked: true, role, otherEmail: other.email, pairId: 82 })
    const dialog = await openPair(user)
    assert.ok(dialog.textContent.includes(other.email))
    assert.ok(!dialog.querySelector('input, iframe'))
    await click('연동 해제')
    assert.equal(button('연동 해제 확인').disabled, false)
    assert.equal(dialog.textContent.includes('현재 탭도 로그아웃'), role === 'alternate')
    assert.ok(dialog.textContent.includes('기존 이메일 계정(' + alternate.email + ')'))
    assert.deepEqual(posts(unpairPath), [])
    await click('취소')
    assert.equal(dialog.querySelector('h2')?.textContent, helpTitle)
    assert.deepEqual(posts(unpairPath), [])
    assert.deepEqual(posts(noncePath), [])
  })
}

test('연동 해제 확인은 현재 연동 번호로 한 번만 전송하며 204 이후 상대 이메일을 지운다', async () => {
  status = () => Response.json({ linked: true, role: 'primary', otherEmail: alternate.email, pairId: 82 })
  const dialog = await openPair()
  await click('연동 해제')
  status = () => Response.json(unlinked)
  await click('연동 해제 확인')
  assert.deepEqual(posts(unpairPath), [{ pairId: 82 }])
  assert.match(dialog.querySelector('[role=status]')?.textContent ?? '', /연동을 해제했어요/)
  assert.ok(!dialog.textContent.includes(alternate.email))
  assert.deepEqual(posts(pairPath), [])
})

test('상태 응답에 연동 번호가 빠지면 미연동으로 간주하거나 해제를 허용하지 않는다', async () => {
  status = () => Response.json({ linked: true, role: 'primary', otherEmail: alternate.email, pairId: null })
  const dialog = await openPair()
  const alert = dialog.querySelector('[role=alert]')
  assert.ok(alert && doc.activeElement === alert)
  assert.match(alert.textContent, /연동 상태/)
  assert.doesNotMatch(dialog.textContent, /연동 해제/)
  assert.ok(!dialog.querySelector('iframe, input'))
  assert.deepEqual(posts(noncePath), [])
})

test('연동이 이미 변경된 경우 해제 성공이라고 표시하지 않고 기존 번호를 재전송하지 않는다', async () => {
  status = () => Response.json({ linked: true, role: 'primary', otherEmail: alternate.email, pairId: 17 })
  unpair = () => Response.json({ message: '연동 상태가 바뀌었어요.' }, { status: 409 })
  const dialog = await openPair()
  await click('연동 해제')
  await click('연동 해제 확인')
  assert.deepEqual(posts(unpairPath), [{ pairId: 17 }])
  assert.match(dialog.querySelector('[role=alert]')?.textContent ?? '', /연동 상태가 바뀌었어요/)
  assert.doesNotMatch(dialog.textContent, /연동을 해제했어요|연동 해제 확인/)
})

test('연동 요청 중에는 중복 전송과 취소를 막고 기존 계정 응답을 받은 뒤에만 전환한다', async t => {
  const reload = t.mock.method(win.location, 'reload', () => {})
  let finish!: (response: Response) => void
  const pending = new Promise<Response>(resolve => { finish = resolve })
  pair = () => pending
  const dialog = await fillForm()
  const remember = dialog.querySelector('input[type=checkbox]')
  assert.ok(remember instanceof win.HTMLInputElement)
  assert.equal(remember.checked, false)
  await act(async () => remember.click())
  await click('연동하고 기존 일정 열기')
  assert.equal(button('취소').disabled, true)
  assert.equal(button('도움말 닫기').disabled, true)
  assert.equal(button('연동 중...').disabled, true)
  await click('연동 중...')
  assert.deepEqual(posts(pairPath), [{ credential: 'test-only', email: alternate.email, password: 'mock-password', rememberMe: true }])
  assert.equal(reload.mock.callCount(), 0)
  await act(async () => finish(Response.json(alternate)))
  assert.equal(reload.mock.callCount(), 1)
})

test('다른 탭에서 로그인 계정이 바뀐 뒤에는 이전 계정의 폼을 제출할 수 없다', async () => {
  await fillForm()
  setCurrentUserId(99)
  await click('연동하고 기존 일정 열기')
  assert.deepEqual(posts(pairPath), [])
})

test('연동 응답이 200이어도 회원 정보가 없으면 전환하지 않고 상태 재확인을 안내한다', async t => {
  const reload = t.mock.method(win.location, 'reload', () => {})
  pair = () => Response.json({})
  const dialog = await fillForm()
  await click('연동하고 기존 일정 열기')
  assert.equal(posts(pairPath).length, 1)
  assert.equal(reload.mock.callCount(), 0)
  assert.match(dialog.querySelector('[role=alert]')?.textContent ?? '', /연동 상태를 확인/)
  assert.ok(!dialog.querySelector('input[type=password]'))
})
