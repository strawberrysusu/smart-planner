import assert from 'node:assert/strict'
import { after, afterEach, test } from 'node:test'
import { Window, type HTMLInputElement as TestInput } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/calendar', settings: { disableJavaScriptFileLoading: true } })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { GoogleImport } = await vite.ssrLoadModule('/src/review/GoogleImport.tsx')
const { setCurrentUserId } = await vite.ssrLoadModule('/src/api.ts')
const originalFetch = globalThis.fetch
const scope = 'https://www.googleapis.com/auth/calendar.events.owned.readonly'
let root: ReturnType<typeof createRoot>

afterEach(async () => {
  await act(async () => root.unmount())
  setCurrentUserId(null)
  globalThis.fetch = originalFetch
  doc.body.replaceChildren()
})
after(async () => { await vite.close(); await win.happyDOM.close() })

function button(text: string) {
  const el = [...doc.querySelectorAll('button')].find(b => b.textContent.includes(text))
  assert.ok(el, text)
  return el
}
function checkbox(text: string) {
  const el = [...doc.querySelectorAll('label')].find(l => l.textContent.includes(text))?.querySelector<TestInput>('input[type=checkbox]')
  assert.ok(el, text)
  return el
}
const click = (el: { click(): void }) => act(async () => el.click())
const save = (count: number) => click(button(`선택한 일정 ${count}건 가져오기`))
const changeMonth = (index: number, value: string) => act(async () => {
  const el = doc.querySelectorAll<TestInput>('input[type=month]')[index]
  assert.ok(el)
  Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(el, value)
  el.dispatchEvent(new win.Event('input', { bubbles: true }))
})

async function preview(count: number, reply?: (n: number) => Response | Promise<Response> | undefined, description = '메모') {
  const items = Array.from({ length: count }, (_, i) => {
    const day = '2099-01-' + String(1 + Math.floor(i / 20)).padStart(2, '0')
    return {
      id: 'id' + i, iCalUID: 'uid' + i, summary: '일정' + i, description, location: '회의실',
      start: { dateTime: day + 'T10:00:00+09:00' }, end: { dateTime: day + 'T11:00:00+09:00' },
      attendees: [{ email: 'guest@example.test' }], hangoutLink: 'https://meet.google.com/example',
      reminders: { useDefault: false, overrides: [{ method: 'popup', minutes: 10 }] },
    }
  })
  const grant = crypto.randomUUID()
  const posts: RequestInit[] = []
  const changes: number[] = []
  const reads: URLSearchParams[] = []
  let requestedClientId = ''
  let requestedScope = ''
  let consent: { access_token?: string; error?: string } = { access_token: grant }
  const oauth2 = {
    initTokenClient(config: { client_id: string; scope: string; callback: (value: typeof consent) => void }) {
      requestedClientId = config.client_id
      requestedScope = config.scope
      return { requestAccessToken: () => config.callback(consent) }
    },
    hasGrantedAllScopes: () => true,
  }
  Object.assign(win, { google: { accounts: { id: { initialize() {}, renderButton() {} }, oauth2 } } })
  globalThis.fetch = async (path, init) => {
    if (String(path).startsWith('https://www.googleapis.com/calendar/v3/calendars/primary/events?')) {
      reads.push(new URL(String(path)).searchParams)
      return Response.json({ items })
    }
    if (path !== '/api/calendar/ical' || init?.method !== 'POST') throw Error('예상하지 못한 요청')
    posts.push(init)
    return reply?.(posts.length) ?? Response.json({ created: JSON.parse(String(init.body)).length, skipped: 0, trashed: 0 })
  }
  setCurrentUserId(7)
  root = createRoot(doc.body.appendChild(doc.createElement('div')) as unknown as Element)
  await act(async () => root.render(createElement(GoogleImport, { onChanged: () => changes.push(posts.length) })))
  await changeMonth(0, '2098-12')
  await changeMonth(1, '2099-01')
  await click(button('Google 캘린더 연결 및 미리보기'))
  assert.equal(requestedClientId, '499148431913-pn0mjkm5balbe8ddea2s5e8jgbtdv0lj.apps.googleusercontent.com')
  assert.equal(requestedScope, scope)
  assert.equal(reads[0].get('timeMin'), '2098-12-01T00:00:00+09:00')
  assert.equal(reads[0].get('timeMax'), '2099-02-01T00:00:00+09:00')
  assert.equal(posts.length, 0)
  assert.equal(checkbox('전체 선택').checked, false)
  await click(checkbox('전체 선택'))
  return {
    posts, changes, grant, reads, batches: () => posts.map(p => JSON.parse(String(p.body))),
    denyNextRequest() { consent = { error: 'access_denied' } },
  }
}

test('기간을 바꾸면 이전 선택을 지우고 12개월을 넘는 범위는 요청하지 않는다', async () => {
  const { reads, posts } = await preview(1)
  assert.ok(button('선택한 일정 1건 가져오기'))
  await changeMonth(1, '2099-02')
  assert.doesNotMatch(doc.body.textContent, /일정0|선택한 일정 \d+건/)
  await changeMonth(1, '2099-12')
  assert.equal(button('Google 캘린더 연결 및 미리보기').disabled, true)
  assert.equal(reads.length, 1)
  assert.equal(posts.length, 0)
})

test('다시 연결할 때 권한을 거부하면 이전 미리보기를 지우고 조회나 저장을 하지 않는다', async () => {
  const { denyNextRequest, reads, posts } = await preview(1)
  denyNextRequest()
  await click(button('Google 캘린더 연결 및 미리보기'))
  assert.match(doc.body.textContent, /읽기 권한/)
  assert.doesNotMatch(doc.body.textContent, /일정0|선택한 일정 \d+건/)
  assert.equal(reads.length, 1)
  assert.equal(posts.length, 0)
})

test('전체 선택은 100건을 넘겨도 한 번에 저장하고 참석자와 Google 인증값은 전송하지 않는다', async () => {
  const { posts, changes, grant, batches } = await preview(101)
  await save(101)
  assert.deepEqual(batches().map(rows => rows.length), [100, 1])
  assert.equal(new Set(batches().flat().map(row => row.uid)).size, 101)
  assert.ok(changes.length > 0)
  for (const post of posts) {
    assert.equal(new Headers(post.headers).get('X-Planner-User'), '7')
    assert.ok(!JSON.stringify(post).includes(grant))
    assert.doesNotMatch(String(post.body), /guest@example|attendees/)
  }
  const row = batches()[0][0]
  assert.equal(row.memo, '메모')
  assert.equal(row.address, '회의실')
  assert.equal(row.meetingUrl, 'https://meet.google.com/example')
  assert.equal(row.remindMinutes ?? null, null)
})

test('500건 전체를 선택하면 100건씩 5회에 나눠 중복 없이 가져온다', async () => {
  const { batches } = await preview(500)
  await save(500)
  assert.deepEqual(batches().map(rows => rows.length), [100, 100, 100, 100, 100])
  assert.equal(new Set(batches().flat().map(row => row.uid)).size, 500)
  assert.match(doc.body.textContent, /새 일정 500건 저장/)
})

test('긴 메모로 요청이 5회를 넘으면 제한 시간이 지난 뒤 해당 묶음부터 이어서 저장한다', async t => {
  const { batches } = await preview(240, n => n === 6 ? new Response(null, { status: 429 }) : undefined, '가'.repeat(1800))
  const pause = new AbortController()
  const timeout = AbortSignal.timeout.bind(AbortSignal)
  t.mock.method(AbortSignal, 'timeout', (ms: number) => ms === 61000 ? pause.signal : timeout(ms))
  await save(240)
  assert.equal(batches().length, 6)
  assert.match(doc.body.textContent, /1분 뒤에/)
  await act(async () => pause.abort())
  assert.deepEqual(batches()[6], batches()[5])
  assert.equal(batches().filter((_, i) => i !== 5).flat().length, 240)
  assert.match(doc.body.textContent, /새 일정 240건 저장/)
})

test('한글 메모가 길면 256 KiB 이내로 나누고 직접 선택한 경우에만 알림을 보낸다', async () => {
  const { posts, batches } = await preview(60, undefined, '가'.repeat(1800))
  await click(checkbox('알림'))
  await save(60)
  assert.ok(posts.length >= 2)
  assert.ok(posts.every(post => Buffer.byteLength(String(post.body)) <= 256 * 1024))
  assert.equal(batches().flat().length, 60)
  assert.ok(batches().flat().every(row => row.remindMinutes === 10 && row.memo.length === 1800))
})

test('두 번째 저장이 실패하면 완료한 일정을 갱신하고 남은 일정만 재시도한다', async () => {
  const { changes, batches } = await preview(101, n => n === 2 ? new Response(null, { status: 503 }) : undefined)
  await save(101)
  assert.deepEqual(batches().map(rows => rows.length), [100, 1])
  assert.ok(changes.length > 0)
  await save(1)
  assert.deepEqual(batches().map(rows => rows.length), [100, 1, 1])
  assert.deepEqual(batches()[2], batches()[1])
})

for (const action of ['계정 변경', '창 닫기']) {
  test(`첫 묶음 응답 전 ${action} 후에는 다음 묶음을 보내지 않는다`, async () => {
    let finish!: (response: Response) => void
    const pending = new Promise<Response>(resolve => { finish = resolve })
    const { posts } = await preview(101, () => pending)
    await save(101)
    assert.equal(posts.length, 1)
    if (action === '계정 변경') setCurrentUserId(8)
    else await act(async () => root.render(null))
    await act(async () => finish(Response.json({ created: 100, skipped: 0, trashed: 0 })))
    assert.equal(posts.length, 1)
  })
}
