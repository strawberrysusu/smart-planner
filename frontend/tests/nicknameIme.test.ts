import assert from 'node:assert/strict'
import { after, test, type TestContext } from 'node:test'
import { Window, type HTMLButtonElement, type HTMLInputElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/', settings: { disableJavaScriptFileLoading: true } })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const proof = await vite.ssrLoadModule('/src/settingsProof.ts')
const { default: SignupForm } = await vite.ssrLoadModule('/src/SignupForm.tsx')
const { default: SettingsPage } = await vite.ssrLoadModule('/src/SettingsPage.tsx')
after(async () => {
  await vite.close()
  await win.happyDOM.close()
})

const user = { id: 7, email: 'user@example.test', nickname: '회원', situation: null, useType: null }
const password = 'sample-test-only'
const settings = {
  user, emailNotify: false, mailAvailable: false, situations: [], useTypes: [],
  labels: [], otherLabel: { id: -1, name: '기타', color: 'gray', dayCount: 0, spoonReward: 2, spoonMin: 1, spoonMax: 5 }, labelLimit: 10, labelNameMax: 10, teamName: null,
}
type Screen = '회원가입' | '설정'
const request = (screen: Screen, nickname: string) => screen === '회원가입'
  ? ['POST', '/api/auth/signup', { email: user.email, password, nickname }]
  : ['PUT', '/api/settings/nickname', { nickname }]

const setValue = Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!
const input = (box: HTMLInputElement, value: string, isComposing = false) => act(async () => {
  setValue.call(box, value)
  box.dispatchEvent(new win.InputEvent('input', {
    bubbles: true, isComposing, inputType: isComposing ? 'insertCompositionText' : 'insertText',
  }))
})
const start = (box: HTMLInputElement) => act(async () => {
  box.dispatchEvent(new win.CompositionEvent('compositionstart', { bubbles: true }))
})
const end = (box: HTMLInputElement, data: string, value = data) => act(async () => {
  setValue.call(box, value)
  const event = new win.CompositionEvent('compositionend', { bubbles: true })
  box.dispatchEvent(Object.assign(event, { data }))
})
const submit = (box: HTMLInputElement) => act(async () => {
  const event = new win.Event('submit', { bubbles: true, cancelable: true })
  box.form!.dispatchEvent(event)
  assert.ok(event.defaultPrevented)
})

async function mount(t: TestContext, screen: Screen, firstSave?: Promise<Response>) {
  const writes: unknown[] = []
  const changes: unknown[] = []
  t.mock.method(globalThis, 'fetch', async (path: string, init: RequestInit) => {
    if (path === '/api/reauth') {
      if (init.method === 'GET') return Response.json({ emailAllowed: false, mailAvailable: false })
      assert.deepEqual(JSON.parse(String(init.body)), { password })
      return Response.json({ token: 'verified', ttlMs: 600000 })
    }
    if (init.method === 'GET' && path === '/api/settings') return Response.json(settings)
    if (init.method === 'GET' && path === '/api/auth/google/config') return Response.json({ enabled: false })
    const body = JSON.parse(String(init.body))
    writes.push([init.method, path, body])
    if (firstSave && writes.length === 1) return firstSave
    return Response.json({ ...user, nickname: body.nickname })
  })
  const host = doc.createElement('div')
  doc.body.appendChild(host)
  const root = createRoot(host)
  t.after(async () => {
    await act(async () => root.unmount())
    proof.clearSettingsProof()
    host.remove()
  })
  if (screen === '회원가입') {
    await act(async () => root.render(createElement(SignupForm, { onSignedUp() {}, onGoLogin() {} })))
    await input(host.querySelector<HTMLInputElement>('input[type=email]')!, user.email)
    for (const field of host.querySelectorAll<HTMLInputElement>('input[type=password]')) await input(field, password)
  } else {
    await act(async () => root.render(createElement(SettingsPage, {
      onMeChange: (id: number, fields: unknown) => changes.push([id, fields]), onBack() {}, onLogout() {}, vocaUrl: '',
    })))
    const account = [...host.querySelectorAll<HTMLButtonElement>('.settings-menu button')]
      .find(button => button.textContent.includes('계정 및 달력 설정'))
    assert.ok(account)
    await act(async () => { account.click() })
    const current = doc.querySelector<HTMLInputElement>('dialog input[type=password]')!
    await input(current, password)
    await submit(current)
  }
  const label = [...host.querySelectorAll('label')].find(el => el.textContent.includes('닉네임'))
  const box = label?.querySelector<HTMLInputElement>('input[type=text]')
  assert.ok(box)
  box.focus()
  return { box, writes, changes }
}

for (const screen of ['회원가입', '설정'] as const) {
  test(`${screen}: 한글 조합 중 직접 submit은 막고 조합 종료 시 확정한 닉네임만 보낸다`, async t => {
    const { box, writes } = await mount(t, screen)
    await input(box, '봄')
    await start(box)
    await submit(box)
    assert.deepEqual(writes, [])
    await input(box, '봄ㄴ', true)
    await input(box, '봄나', true)
    await submit(box)
    assert.deepEqual(writes, [])
    await end(box, '날', '봄날')
    assert.equal(box.value, '봄날')
    assert.deepEqual(writes, [])
    await submit(box)
    assert.deepEqual(writes, [request(screen, '봄날')])
  })

  test(`${screen}: 20자 가운데 두 글자를 일본어로 교체할 때 후보는 유지하고 확정 후에만 제한한다`, async t => {
    const { box, writes } = await mount(t, screen)
    const left = '123456789'
    const right = 'abcdefghi'
    await input(box, left + '이름' + right)
    box.setSelectionRange(left.length, left.length + 2)
    await start(box)
    for (const candidate of ['とうきょうえき', '東京駅']) {
      const value = left + candidate + right
      await input(box, value, true)
      assert.equal(box.value, value)
    }
    await submit(box)
    assert.deepEqual(writes, [])
    await end(box, '東京駅', left + '東京駅' + right)
    const expected = left + '東京' + right
    assert.equal(box.value, expected)
    await submit(box)
    assert.deepEqual(writes, [request(screen, expected)])
  })
}

test('설정: 이전 저장 응답은 회원 정보에 반영하되 그사이 쓰던 닉네임은 보존한다', async t => {
  let reply!: (response: Response) => void
  const pending = new Promise<Response>(resolve => { reply = resolve })
  const { box, writes, changes } = await mount(t, '설정', pending)
  await input(box, ' 라떼 ')
  await submit(box)
  try {
    assert.deepEqual(writes, [request('설정', ' 라떼 ')])
    assert.equal(box.disabled, false)
    assert.equal(box.readOnly, false)
    box.select()
    await start(box)
    await input(box, '모ㅋ', true)
  } finally {
    await act(async () => reply(Response.json({ ...user, nickname: '라떼' })))
  }
  assert.deepEqual(changes, [[user.id, { nickname: '라떼' }]])
  assert.equal(box.value, '모ㅋ')
  await end(box, '카', '모카')
  await submit(box)
  assert.deepEqual(writes, [request('설정', ' 라떼 '), request('설정', '모카')])
})

test('설정: 조합 중 플래그가 떨어져도 일본어 후보와 커서를 자르지 않고 확정 Enter는 저장하지 않는다', async t => {
  const { box, writes } = await mount(t, '설정')
  const prefix = '가'.repeat(19)
  await input(box, prefix)
  await start(box)
  await input(box, prefix + 'はな', false)
  assert.equal(box.value, prefix + 'はな')
  await act(async () => { box.dispatchEvent(new win.KeyboardEvent('keydown', { key: 'Enter', bubbles: true })) })
  await end(box, '花', prefix + '花')
  await submit(box)
  assert.deepEqual(writes, [])
  await act(async () => { box.dispatchEvent(new win.KeyboardEvent('keyup', { key: 'Enter', bubbles: true })) })
  await submit(box)
  assert.deepEqual(writes, [request('설정', prefix + '花')])
})

test('회원가입: 시작 이벤트 없이 조합 중인 입력도 저장하지 않고 확정된 영문은 그대로 둔다', async t => {
  const { box, writes } = await mount(t, '회원가입')
  await input(box, 'sa', true)
  await submit(box)
  assert.deepEqual(writes, [])
  await input(box, 'Sakura', false)
  await submit(box)
  assert.deepEqual(writes, [request('회원가입', 'Sakura')])
})

test('설정: 변환 종료보다 먼저 포커스가 옮겨져도 로마자 중간값을 제출하지 않는다', async t => {
  const { box, writes } = await mount(t, '설정')
  await start(box)
  await input(box, 'nihon', true)
  await act(async () => { box.blur() })
  await submit(box)
  assert.deepEqual(writes, [])
  await end(box, '日本')
  await submit(box)
  assert.deepEqual(writes, [request('설정', '日本')])
})
