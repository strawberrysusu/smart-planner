import assert from 'node:assert/strict'
import { after, test } from 'node:test'
import { Window } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'
import { LOGIN_INTRO } from '../src/loginCopy.ts'

const win = new Window({ url: 'http://localhost/', settings: { disableJavaScriptFileLoading: true } })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: Login } = await vite.ssrLoadModule('/src/LoginForm.tsx')
const { default: Signup } = await vite.ssrLoadModule('/src/SignupForm.tsx')
const root = createRoot(doc.body.appendChild(doc.createElement('div')))
const original = globalThis.fetch
const calls: string[] = []
globalThis.fetch = async url => { calls.push(String(url)); return Response.json({enabled:false}) }
after(async () => { globalThis.fetch = original; await act(async () => root.unmount()); await vite.close(); await win.happyDOM.close() })
const login = () => act(async () => root.render(createElement(Login, {notice:'', onLoggedIn:assert.fail, onGoSignup:assert.fail})))

test('소개는 로고 바로 다음 한 번만 나오고 자바 학습은 가입 전환 아래 새 탭으로 분리한다', async () => {
  await login()
  assert.equal(doc.querySelector('h1 + p')?.textContent, LOGIN_INTRO)
  assert.equal(doc.body.textContent.split(LOGIN_INTRO).length, 2)
  const link = doc.querySelector('a[href="/java-practice.html"]')!
  assert.equal(link.getAttribute('target'), '_blank')
  assert.ok(doc.querySelector('.auth-switch')!.compareDocumentPosition(link) & win.Node.DOCUMENT_POSITION_FOLLOWING)
  assert.ok(doc.querySelector('.auth-recover'))
})

test('제공자 설정이 없으면 내부 설정 조회만 하고 인증용 버튼·외부 SDK·외부 요청을 만들지 않는다', async () => {
  await login()
  assert.equal(doc.querySelector('script[src],iframe,.google-auth'), null)
  assert.doesNotMatch(doc.body.textContent, /Google로 로그인|카카오로|네이버로|Apple로/)
  assert.deepEqual([...new Set(calls)].sort(), ['/api/auth/google/config', '/api/auth/social/config'])
  assert.equal(doc.querySelector('button.social-login'), null)
})

test('회원가입 제출 이전과 로그인 양쪽에서 안내 문서를 열 수 있다', async () => {
  await login()
  assert.equal(doc.querySelectorAll('.auth-policies a').length, 2)
  await act(async () => root.render(createElement(Signup, {onSignedUp:assert.fail, onGoLogin:assert.fail})))
  assert.equal(doc.querySelectorAll('form .auth-policies a').length, 2)
  assert.ok(doc.querySelector('form .auth-policies + button[type=submit]'))
})

test('로그인 전에 언어를 바꾸면 입력을 유지하고 다음 방문에도 같은 언어를 쓴다', async () => {
  await act(async () => root.render(createElement(Login, { notice: '로그아웃했습니다.', onLoggedIn: assert.fail, onGoSignup: assert.fail })))
  const select = doc.querySelector('.login-language select')
  assert.ok(select instanceof win.HTMLSelectElement)
  assert.deepEqual([...select.options].map(option => option.textContent), ['한국어', '日本語', 'English'])
  const email = doc.querySelector('input[type=email]')
  assert.ok(email instanceof win.HTMLInputElement)
  await act(async () => {
    Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(email, 'example@example.test')
    email.dispatchEvent(new win.Event('input', { bubbles: true }))
  })
  const { loadLanguage } = await vite.ssrLoadModule('/src/languagePacks.ts')
  await loadLanguage('ja')
  await act(async () => {
    select.value = 'ja'
    select.dispatchEvent(new win.Event('change', { bubbles: true }))
  })
  assert.equal(select.getAttribute('aria-label'), '言語')
  assert.equal(doc.querySelector('.notice')?.textContent, 'ログアウトしました。')
  assert.equal(email.placeholder, 'メールアドレス')
  assert.equal(email.value, 'example@example.test')
  assert.equal(doc.querySelector('button[type=submit]')!.textContent, 'ログイン')
  const restored = await vite.ssrLoadModule('/src/settingsPreferences.ts?login-language')
  assert.equal(restored.selectedLanguage(), 'ja')
})

test('일본어 브라우저는 일본어로 시작하되 저장된 언어를 우선하고 다른 설정은 바꾸지 않는다', async t => {
  const key = 'smart-planner:settings:v1'
  t.after(() => {
    Reflect.deleteProperty(win.navigator, 'language')
    win.localStorage.clear()
  })
  for (const [index, [locale, saved, expected]] of [
    ['ja-JP', undefined, 'ja'], ['ja', undefined, 'ja'], ['JA-jp', 'invalid', 'ja'],
    ['ja-JP', 'ko', 'ko'], ['ja-JP', 'en', 'en'], ['en-US', undefined, 'ko'],
  ].entries()) {
    Object.defineProperty(win.navigator, 'language', { configurable: true, value: locale })
    win.localStorage.setItem(key, JSON.stringify({ language: saved, weekNumbers: true }))
    const prefs = await vite.ssrLoadModule('/src/settingsPreferences.ts?browser-' + index)
    assert.equal(prefs.getSettingsPreferences().language, expected)
    assert.equal(prefs.getSettingsPreferences().weekNumbers, true)
    assert.equal(prefs.getSettingsPreferences().timeZone, 'Asia/Seoul')
    assert.equal(prefs.selectedLanguage(), saved === 'invalid' ? undefined : saved)
  }
})
