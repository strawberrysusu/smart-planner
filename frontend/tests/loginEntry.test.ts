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
