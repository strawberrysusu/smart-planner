import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { act, createElement } from 'react'
import { Window } from 'happy-dom'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/', settings: { disableJavaScriptFileLoading: true } })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, localStorage: win.localStorage, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: SettingsPage } = await vite.ssrLoadModule('/src/SettingsPage.tsx')
const { setCurrentUserId } = await vite.ssrLoadModule('/src/api.ts')
const proof = await vite.ssrLoadModule('/src/settingsProof.ts')
const originalFetch = globalThis.fetch
const user = { id: 7, nickname: '테스트', email: 'planner@example.test', situation: null, useType: null }
const logouts: string[] = []
let root: ReturnType<typeof createRoot>
let socialLogins: { providers: string[]; passwordRequired: boolean } | undefined
let verification: unknown
let stillSignedIn: boolean
let sessionQueries: number
let methods: { emailAllowed: boolean; mailAvailable: boolean; googleClientId?: string }

beforeEach(() => {
  logouts.length = 0
  verification = null
  socialLogins = undefined
  methods = { emailAllowed: true, mailAvailable: true }
  stillSignedIn = true
  sessionQueries = 0
  setCurrentUserId(user.id)
  proof.saveSettingsProof('mock-initial', 600_000)
  root = createRoot(doc.body.appendChild(doc.createElement('div')) as unknown as HTMLElement)
  globalThis.fetch = async (path, init) => {
    if (path === '/api/settings') return Response.json({ user, situations: [], emailNotify: false, mailAvailable: true, socialLogins })
    if (path === '/api/auth/google/config') return Response.json({ enabled: false })
    if (path === '/api/settings/password' && init?.method === 'PUT') {
      return new Response(null, { status: 204, headers: { 'X-Planner-Session-Ended': String(!stillSignedIn) } })
    }
    if (path === '/api/auth/me') {
      sessionQueries++
      return new Response(null, { status: 503 })
    }
    if (path === '/api/reauth' && init?.method === 'GET') return Response.json(methods)
    if (path === '/api/reauth/email' && init?.method === 'POST') return new Response(null, { status: 204 })
    if (path === '/api/reauth' && init?.method === 'POST') {
      verification = JSON.parse(String(init.body))
      if ('password' in (verification as object)) socialLogins = { providers: ['naver'], passwordRequired: false }
      return Response.json({ token: 'mock-settings-proof', ttlMs: 600_000 })
    }
    return new Response(null, { status: 404 })
  }
})

afterEach(async () => {
  await act(async () => root.unmount())
  setCurrentUserId(null)
  doc.body.replaceChildren()
  globalThis.fetch = originalFetch
})
after(async () => { await vite.close(); await win.happyDOM.close() })

async function mount() {
  await act(async () => root.render(createElement(SettingsPage, {
    initialView: 'account', onMeChange() {}, onBack() {}, vocaUrl: '', onLogout: (scope: string) => logouts.push(scope),
  })))
  assert.ok(doc.querySelector('.settings-account .settings'))
}
const click = (name: string) => act(async () => {
  const button = [...doc.querySelectorAll('button')].find(node => node.textContent.trim() === name)
  assert.ok(button, name)
  button.click()
})
const decide = (choice: 'confirm' | 'cancel') => act(async () => {
  const button = doc.querySelector('[role=alertdialog] button[data-action=' + choice + ']')
  assert.ok(button instanceof win.HTMLButtonElement)
  button.click()
})

for (const response of [undefined, { providers: [], passwordRequired: false }]) {
  test('기존 응답 또는 연결 없는 계정에는 간편 로그인 패널을 숨긴다 ' + (response ? '빈 목록' : '기존 응답'), async () => {
    socialLogins = response
    await mount()
    assert.doesNotMatch(doc.body.textContent, /연결된 간편 로그인/)
  })
}

test('선택한 제공자와 현재 이메일을 확인한 뒤에만 해당 연결 해제를 요청한다', async () => {
  socialLogins = { providers: ['naver', 'kakao'], passwordRequired: false }
  await mount()
  await click('네이버 로그인 연결 해제')
  const text = doc.querySelector('[role=alertdialog]')?.textContent ?? ''
  assert.ok(text.includes(user.email))
  assert.match(text, /네이버.*모든 기기에서 로그아웃.*자료.*유지.*동의 철회/)
  assert.doesNotMatch(text, /카카오/)
  await decide('cancel')
  assert.deepEqual(logouts, [])
  await click('카카오 로그인 연결 해제')
  await decide('confirm')
  assert.deepEqual(logouts, ['unlink-kakao'])
})

test('소셜 회원은 Google 버튼 없이 가입 이메일로 본인 확인을 하고 계정 설정을 열 수 있다', async () => {
  proof.clearSettingsProof()
  socialLogins = { providers: ['kakao'], passwordRequired: true }
  await act(async () => root.render(createElement(SettingsPage, {
    initialView: 'account', onMeChange() {}, onBack() {}, vocaUrl: '', onLogout() {},
  })))
  assert.ok(!doc.querySelector('.reauth-google, .settings-account'))
  assert.match(doc.body.textContent, /가입할 때 인증한 이메일/)
  assert.doesNotMatch(doc.body.textContent, /비밀번호 찾기/)
  await click('이메일 인증번호로 확인하기')
  await click('인증번호 받기')
  assert.match(doc.body.textContent, /5분 안에 입력/)
  const input = doc.querySelector('input[autocomplete=one-time-code]')
  assert.ok(input instanceof win.HTMLInputElement)
  await act(async () => {
    Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(input, '123456')
    input.dispatchEvent(new win.Event('input', { bubbles: true }))
  })
  await click('확인')
  assert.deepEqual(verification, { code: '123456' })
  assert.ok(doc.querySelector('.settings-account .account-deletion'))
  assert.match(doc.body.textContent, /닉네임 저장/)
})

test('마지막 연결은 비밀번호로 재확인하고 갱신된 설정을 받은 뒤에만 해제할 수 있다', async () => {
  socialLogins = { providers: ['naver'], passwordRequired: true }
  await mount()
  assert.match(doc.body.textContent, /네이버.*비밀번호 찾기/)
  assert.doesNotMatch(doc.body.textContent, /네이버 로그인 연결 해제/)
  await click('펜타스크 비밀번호로 다시 확인')
  assert.equal(proof.hasSettingsProof(), false)
  // 이메일 번호로는 이 단계를 통과할 수 없으므로 권하지 않는다.
  const dialog = doc.querySelector('.settings-reauth')?.textContent ?? ''
  assert.match(dialog, /만든 적이 없다면 로그아웃 후 비밀번호 찾기/)
  assert.doesNotMatch(dialog, /이메일/)
  const input = doc.querySelector('.settings-reauth input[type=password]')
  assert.ok(input instanceof win.HTMLInputElement)
  await act(async () => {
    Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(input, 'mock-login')
    input.dispatchEvent(new win.Event('input', { bubbles: true }))
  })
  await click('확인')
  assert.deepEqual(verification, { password: 'mock-login' })
  assert.deepEqual(logouts, [])
  await click('네이버 로그인 연결 해제')
  await decide('confirm')
  assert.deepEqual(logouts, ['unlink-naver'])
})

test('비밀번호로만 본인 확인할 수 있으면 비밀번호를 만드는 방법을 알려 준다', async () => {
  proof.clearSettingsProof()
  methods = { emailAllowed: false, mailAvailable: true, googleClientId: '' }
  await act(async () => root.render(createElement(SettingsPage, {
    initialView: 'account', onMeChange() {}, onBack() {}, vocaUrl: '', onLogout() {},
  })))
  const dialog = doc.querySelector('.settings-reauth')?.textContent ?? ''
  assert.match(dialog, /만든 적이 없다면 로그아웃 후 비밀번호 찾기/)
  assert.doesNotMatch(dialog, /이메일/)
})

for (const signedIn of [true, false]) {
  test('비밀번호를 바꾼 뒤 이 기기의 로그인이 ' + (signedIn ? '남아 있으면 바꿨다고 안내한다' : '끝났으면 새 비밀번호로 로그인하도록 안내한다'), async () => {
    await mount()
    stillSignedIn = signedIn
    const inputs = [...doc.querySelectorAll('.settings input[type=password]')]
    assert.equal(inputs.length, 3)
    await act(async () => inputs.forEach((input, index) => {
      Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(input, index ? 'mock-new-password' : 'mock-login')
      input.dispatchEvent(new win.Event('input', { bubbles: true }))
    }))
    await click('비밀번호 바꾸기')
    assert.equal(sessionQueries, 0)
    assert.deepEqual(logouts, signedIn ? [] : ['password'])
    if (signedIn) assert.match(doc.body.textContent, /비밀번호를 바꿨어요\. 다음 로그인부터/)
  })
}

for (const action of ['계정 전환', '인증 만료', '화면 닫기']) {
  test('연결 해제 확인 중 ' + action + ' 시 요청하지 않는다', async () => {
    socialLogins = { providers: ['naver'], passwordRequired: false }
    await mount()
    await click('네이버 로그인 연결 해제')
    if (action === '계정 전환') {
      setCurrentUserId(8)
      proof.saveSettingsProof('mock-other', 600_000)
      await decide('confirm')
    } else if (action === '인증 만료') {
      await act(async () => proof.expireSettingsProof())
    } else {
      await act(async () => root.render(null))
    }
    assert.equal(doc.querySelector('[role=alertdialog]'), null)
    assert.deepEqual(logouts, [])
  })
}
