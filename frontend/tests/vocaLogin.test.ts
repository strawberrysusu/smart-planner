import { after, test } from 'node:test'
import assert from 'node:assert/strict'
import { Window } from 'happy-dom'
import { createServer } from 'vite'

const win = new Window({ url: 'https://calendar.example.org/' })
const original = globalThis.fetch
const next: string[] = []
const location = { hash: '', replace: (url: string) => next.push(url) }
Object.assign(globalThis, { window: win, document: win.document, localStorage: win.localStorage,
  sessionStorage: win.sessionStorage, location, history: { replaceState() { location.hash = '' } } })
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null },
  define: { 'import.meta.env.VITE_VOCA_SSO': JSON.stringify('true'),
    'import.meta.env.VITE_VOCA_URL': JSON.stringify('https://vocab.example.org/') } })
const { setCurrentUserId } = await vite.ssrLoadModule('/src/api.ts')
const { vocaOrigin, vocaLink, isVocaReturn, prepareVocaLogin, continueVocaLogin } = await vite.ssrLoadModule('/src/vocaLogin.ts')
after(async () => { globalThis.fetch = original; await vite.close(); await win.happyDOM.close() })

test('고정된 HTTPS 주소와 로컬 개발 서버 외에는 단어장 연결 주소로 쓰지 않는다', () => {
  assert.equal(vocaOrigin('https://vocab.example.org/'), 'https://vocab.example.org')
  assert.equal(vocaOrigin('http://127.0.0.1:8181'), 'http://127.0.0.1:8181')
  for (const bad of [undefined, 'file:///a', 'http://example.org', 'https://a@b.example.org', 'https://example.org/?to=abc', 'https://example.org/a']) {
    assert.equal(vocaOrigin(bad), '')
  }
})

test('연동이 꺼진 배포에서는 기존 단어장 링크만 사용하고 로그인 상태를 만들지 않는다', async () => {
  const off = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null },
    define: { 'import.meta.env.VITE_VOCA_SSO': JSON.stringify('false'),
      'import.meta.env.VITE_VOCA_URL': JSON.stringify('https://vocab.example.org/') } })
  try {
    const login = await off.ssrLoadModule('/src/vocaLogin.ts')
    assert.equal(login.vocaLink, 'https://vocab.example.org/')
    location.hash = '#voca-start'
    assert.equal(login.isVocaReturn(), false)
    login.prepareVocaLogin()
    assert.equal(win.localStorage.getItem('pentask.voca.launch'), null)
  } finally {
    location.hash = ''
    await off.close()
  }
})

async function launch() {
  setCurrentUserId(17)
  assert.equal(vocaLink, '/#voca-start')
  location.hash = '#voca-start'
  assert.ok(isVocaReturn())
  prepareVocaLogin()
  await continueVocaLogin()
  const url = new URL(next.pop()!)
  assert.equal(url.origin, 'https://vocab.example.org')
  return url.hash.slice(7)
}

test('클릭한 회원으로만 요청하고 돌아온 상태값은 한 번만 처리한다', async () => {
  const nonce = await launch()
  const hash = `#voca-authorize=${nonce}.${'a'.repeat(43)}`
  location.hash = hash
  let sent = 0
  globalThis.fetch = async (url, init) => {
    assert.equal(url, '/api/auth/voca/authorize')
    assert.equal(new Headers(init?.headers).get('X-Planner-User'), '17')
    sent++
    return Response.json({ code: 'b'.repeat(43) })
  }
  await continueVocaLogin()
  assert.equal(new URL(next.pop()!).pathname, '/app/planner')
  location.hash = hash
  await assert.rejects(continueVocaLogin())
  assert.equal(sent, 1)
})

test('상태값 불일치와 계정 전환은 단어장 로그인을 시작하지 않는다', async () => {
  await launch()
  location.hash = `#voca-authorize=other.${'c'.repeat(43)}`
  await assert.rejects(continueVocaLogin())
  const nonce = await launch()
  location.hash = `#voca-authorize=${nonce}.${'a'.repeat(43)}`
  globalThis.fetch = async () => Response.json({ code: 'ACCOUNT_CHANGED' }, { status: 409 })
  await assert.rejects(continueVocaLogin())
  assert.equal(next.length, 0)
})
