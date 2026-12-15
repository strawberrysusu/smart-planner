// 운영 계정 없이 시연 API만 모의해 화면, 요청 내용, 브라우저 뒤로 가기를 확인해요.
import assert from 'node:assert/strict'
import { after, afterEach, test } from 'node:test'
import { Window, type HTMLElement, type HTMLInputElement } from 'happy-dom'
import { act, createElement, StrictMode } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/demo' })
const doc = win.document
const originalFetch = globalThis.fetch
Object.assign(globalThis, {
  window: win, document: doc, localStorage: win.localStorage, React: await import('react'), IS_REACT_ACT_ENVIRONMENT: true,
})
const { createRoot } = await import('react-dom/client')
const vite = await createServer({
  configFile: false, optimizeDeps: { noDiscovery: true }, server: { middlewareMode: true, hmr: false, ws: false, watch: null },
})
const { default: DemoPage } = await vite.ssrLoadModule('/src/demo/DemoPage.tsx')
const { updatePreference } = await vite.ssrLoadModule('/src/settingsPreferences.ts')
let root: ReturnType<typeof createRoot>

const sample = {
  currentUserId: 1, limit: 12, titleOptions: ['팀 회의', '발표 연습', '자료 조사', '코드 리뷰'],
  users: [{ id: 1, nickname: '하늘' }, { id: 2, nickname: '여름' }], teams: [{ id: 1, name: '플래너 연구팀' }],
  teamMembers: [{ teamId: 1, userId: 1 }, { teamId: 1, userId: 2 }],
  schedules: [
    { id: 1, userId: 1, title: '팀 회의', date: '2027-01-01', time: '10:00' },
    { id: 2, userId: 2, title: '발표 연습', date: '2027-01-02', time: '14:00' },
  ],
}
const input = { title: '코드 리뷰', date: '2027-01-03', time: '17:10' }
const saved = { ...sample, schedules: [...sample.schedules, { id: 3, userId: 1, ...input }] }
const calls: { url: string; method?: string; headers: Headers; body: unknown }[] = []
async function show(respond: () => Response | Promise<Response>, path = '/demo') {
  globalThis.fetch = async (url, init) => {
    calls.push({ url: String(url), method: init?.method, headers: new Headers(init?.headers), body: init?.body })
    return respond()
  }
  win.history.replaceState(null, '', path)
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  await act(async () => root.render(createElement(StrictMode, {}, createElement(DemoPage))))
}

afterEach(async () => {
  await act(async () => root.unmount())
  await updatePreference('language', 'ko')
  globalThis.fetch = originalFetch
  calls.length = 0
  doc.body.replaceChildren()
  win.localStorage.clear()
})
after(async () => { await vite.close(); await win.happyDOM.close() })

function find(selector: string) {
  const node = doc.querySelector<HTMLElement>(selector)
  assert.ok(node, selector)
  return node
}
const click = (selector: string) => act(async () => {
  const element = find(selector)
  element.click()
  if (element.tagName === 'A') await win.happyDOM.waitUntilComplete()
})
const reload = '.demo-toolbar button:first-of-type'
const reset = '.demo-toolbar button:last-of-type'
const submit = 'button[type="submit"]'

test('저장된 행을 예시와 구분하고, 다시 읽고, 동의한 경우에만 초기화한다', async () => {
  const answers = [sample, saved, saved, sample]
  await show(() => Response.json(answers.shift(), { status: calls.length === 2 ? 201 : 200 }))
  assert.equal(calls.length, 1)
  assert.equal(find('.demo-brand').getAttribute('href'), '/calendar')
  assert.ok(find('a[href="https://github.com/strawberrysusu/smart-planner"]'))
  assert.equal(doc.querySelectorAll('tbody tr').length, 2)
  assert.equal(doc.querySelectorAll('.demo-stored').length, 0)
  assert.ok(find(reset).hasAttribute('disabled'))
  assert.deepEqual(Array.from(doc.querySelectorAll('option'), o => o.textContent), sample.titleOptions)
  for (const [name, value] of Object.entries(input)) {
    const control = find('[name="' + name + '"]') as HTMLInputElement
    control.value = value
  }
  await click(submit)
  assert.deepEqual(JSON.parse(String(calls[1].body)), input)
  assert.equal(calls[1].headers.get('Content-Type'), 'application/json')
  assert.match(find('tbody tr:first-child').textContent, /DB 저장.*코드 리뷰.*2027-01-03.*17:10/)
  assert.match(find('[role="status"]').textContent, /#3/)
  await click(reload)
  assert.equal(doc.querySelectorAll('.demo-stored').length, 1)
  assert.equal(doc.querySelectorAll('tbody tr').length, 3)
  let prompt = ''
  Object.assign(win, { confirm: (message: string) => { prompt = message; return false } })
  await click(reset)
  assert.match(prompt, /시연 세션/)
  assert.equal(calls.length, 3)
  Object.assign(win, { confirm: () => true })
  await click(reset)
  assert.equal(doc.querySelectorAll('tbody tr').length, 2)
  assert.deepEqual(calls.map(c => c.method + ' ' + c.url), [
    'GET /api/demo', 'POST /api/demo/schedules', 'GET /api/demo', 'DELETE /api/demo',
  ])
  assert.equal(calls[3].body, undefined)
  for (const call of calls) {
    assert.equal(call.headers.get('Accept'), 'application/json')
    assert.equal(call.headers.get('X-Requested-With'), 'fetch')
  }
})

test('링크로 열면 해당 표와 열이 보이고 관계도와 표 이동은 주소로 복원된다', async () => {
  await show(() => Response.json({ ...sample, internal: 'private_field' }), '/demo#users/columns')
  assert.match(find('table').textContent, /nickname/)
  assert.doesNotMatch(find('table').textContent, /하늘/)
  assert.match(find('.demo-tables a[aria-current][href="#users/columns"]').textContent, /회원/)
  await click('a[href="#erd"]')
  assert.equal(win.location.hash, '#erd')
  assert.equal(doc.querySelectorAll('figure a').length, 4)
  assert.match(find('figure a[href="#schedules"]').textContent, /시연 DB/)
  assert.match(find('figure a[href="#users"]').textContent, /예시/)
  await click('figure a[href="#teamMembers"]')
  assert.match(find('table').textContent, /team_id.*user_id/)
  assert.equal(doc.querySelector('form'), null)
  await act(async () => {
    win.history.back()
    await win.happyDOM.waitUntilComplete()
  })
  assert.equal(win.location.hash, '#erd')
  assert.ok(find('figure'))
  await click('figure a[href="#users"]')
  assert.match(find('table').textContent, /하늘/)
  assert.doesNotMatch(doc.body.textContent, /private_field/)
  assert.equal(calls.length, 1)
})

test('프로젝트의 MySQL 명세와 시연용 열을 구분하고 해당 Java 엔티티로 연결한다', async () => {
  await show(() => Response.json(sample), '/demo#schedules/columns')
  const base = 'https://github.com/strawberrysusu/smart-planner/blob/main/src/main/java/com/planner/'
  for (const [hash, file, columns] of [
    ['schedules', 'calendar/Schedule.java', /user_idBIGINTINDEX → users.id.*titleVARCHAR\(50\)/],
    ['teams', 'team/Team.java', /nameVARCHAR\(20\)/],
    ['teamMembers', 'team/TeamMember.java', /team_idBIGINTINDEX → teams.id.*user_idBIGINTUNIQUE → users.id/],
    ['users', 'user/User.java', /nicknameVARCHAR\(255\).*created_atDATETIME\(6\)/],
  ] as const) {
    await click('.demo-tables a[href="#' + hash + '/columns"]')
    assert.match(find('h2').textContent, /프로젝트 DB/)
    assert.match(find('table').textContent, columns)
    assert.equal(find('section a').getAttribute('href'), base + file)
    assert.match(find('details summary').textContent, /시연 화면/)
    assert.match(find('details table').textContent, /INT/)
    assert.doesNotMatch(doc.body.textContent, /하늘|여름|password|invite_code/)
  }
  assert.deepEqual(calls.map(c => c.url), ['/api/demo'])
})

test('저장 중 같은 요청을 막고 만료되면 새로고침으로 복구한다', async () => {
  let finish!: (response: Response) => void
  const pending = new Promise<Response>(resolve => { finish = resolve })
  await show(() => calls.length === 2 ? pending : Response.json(sample))
  await click(submit)
  assert.ok(find('fieldset').hasAttribute('disabled'))
  assert.match(find('[role="status"]').textContent, /저장하는 중/)
  await click(submit)
  assert.equal(calls.length, 2)
  await act(async () => finish(Response.json({}, { status: 410 })))
  assert.match(find('[role="alert"]').textContent, /만료/)
  assert.equal(doc.querySelector('form'), null)
  await click(reload)
  assert.equal(doc.querySelector('[role="alert"]'), null)
  assert.ok(find('form'))
  assert.deepEqual(calls.map(c => c.method), ['GET', 'POST', 'GET'])
})

test('실패한 조회를 재시도하고, 저장 결과를 알 수 없을 때 중복 저장을 막는다', async () => {
  await show(() => calls.length === 2 ? Response.json(sample) : new Response('offline', { status: 503 }), '/demo#constructor')
  assert.match(find('[role="alert"]').textContent, /불러오지 못했어요/)
  await click(reload)
  await click(submit)
  assert.match(find('[role="alert"]').textContent, /새로고침/)
  assert.equal(doc.querySelector('form'), null)
  assert.deepEqual(calls.map(c => c.method), ['GET', 'GET', 'POST'])
})

test('서버가 정한 개수에 도달하면 추가만 막고 초기화는 허용한다', async () => {
  await updatePreference('language', 'en')
  await show(() => Response.json({ ...saved, limit: 3 }))
  assert.match(find('h1').textContent, /Project demo/)
  assert.ok(find('fieldset').hasAttribute('disabled'))
  assert.match(find('form').textContent, /limit/)
  assert.equal(find(reset).hasAttribute('disabled'), false)
  await click(submit)
  assert.equal(calls.length, 1)
})

test('서버가 저장 성공 상태로 예시 행만 돌려주면 저장 완료로 표시하지 않는다', async () => {
  await updatePreference('language', 'ja')
  await show(() => Response.json(sample, { status: calls.length === 2 ? 201 : 200 }))
  await click(submit)
  assert.match(find('[role="alert"]').textContent, /再読み込み/)
  assert.doesNotMatch(doc.body.textContent, /DBに保存しました/)
  assert.equal(doc.querySelector('form'), null)
  await click(reload)
  assert.equal(doc.querySelectorAll('tbody tr').length, 2)
})
