import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { Window, type HTMLElement, type HTMLInputElement, type HTMLSelectElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/calendar' })
win.happyDOM.setInnerWidth(1440)
const doc = win.document
const originalFetch = globalThis.fetch
Object.assign(globalThis, {
  window: win, document: doc, localStorage: win.localStorage, React: await import('react'), IS_REACT_ACT_ENVIRONMENT: true,
})
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, ws: false, watch: null } })
const { default: PlannerApp } = await vite.ssrLoadModule('/src/PlannerApp.tsx')
const { updatePreference } = await vite.ssrLoadModule('/src/settingsPreferences.ts')
type Row = { id: number; date: string; endDate?: string | null; title: string } & Record<string, unknown>
let root: ReturnType<typeof createRoot>
let rows: Row[]
let writes: Row[]

const row = (id: number, date: string, title: string): Row => ({
  id, date, endDate: date, startTime: '10:00', endTime: '11:00', title, privateToMe: false, revision: 0,
})

beforeEach(async () => {
  win.history.replaceState(null, '', '/calendar?month=2026-12&selected=2026-12-15')
  rows = [row(1, '2026-11-30', '지난달 회의'), row(2, '2026-12-10', '이달 회의'), row(3, '2027-01-02', '다음달 회의'), row(4, '2027-01-20', '먼 회의')]
  writes = []
  globalThis.fetch = async (input, init) => {
    const url = new URL(String(input), win.location.href)
    if (url.pathname === '/api/teams/me') return Response.json({ team: null })
    if (url.pathname === '/api/calendar') {
      const month = url.searchParams.get('month')!
      return Response.json({
        month, labels: [{ id: 4, name: '수업', color: 'blue' }], schedules: rows.filter(item => item.date.startsWith(month)),
        dayLabels: month === '2027-01' ? [{ date: '2027-01-02', labelId: 4 }] : [],
      })
    }
    if (url.pathname === '/api/schedules/range' && init?.method === 'POST') {
      const saved = { ...JSON.parse(String(init.body)), id: 9, revision: 0 }
      writes.push(saved)
      rows.push(saved)
      return Response.json(saved, { status: 201 })
    }
    return new Response(null, { status: 404 })
  }
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  await act(async () => root.render(createElement(PlannerApp, {
    me: { id: 2, nickname: '회원', email: 'test@example.org', situation: 'STUDENT', useType: 'SOLO' }, onLogout() {}, onMeChange() {},
  })))
})
afterEach(async () => {
  await act(async () => { updatePreference('timeZone', 'Asia/Seoul'); root.unmount() })
  doc.body.replaceChildren()
  win.localStorage.clear()
})
after(async () => { globalThis.fetch = originalFetch; await vite.close(); await win.happyDOM.close() })

const cell = (date: string) => doc.querySelector<HTMLElement>(`main .month-cell[data-restore-date="${date}"]`)!
const click = async (element: HTMLElement | null | undefined, name: string) => {
  assert.ok(element, name)
  await act(async () => element.click())
}
async function fill(selector: string, value: string) {
  let input: HTMLInputElement | null = null
  for (let i = 0; i < 100 && !(input = doc.querySelector<HTMLInputElement>(selector)); i++) {
    await act(async () => { await new Promise(resolve => setTimeout(resolve, 20)) })
  }
  assert.ok(input, selector)
  await act(async () => {
    Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(input, value)
    input.dispatchEvent(new win.Event('input', { bubbles: true }))
  })
}
const submit = () => act(async () => {
  doc.querySelector('[role=dialog] form')!.dispatchEvent(new win.Event('submit', { bubbles: true, cancelable: true }))
})

test('월간 격자의 앞뒤 달 칸에도 일정이 보이고 이번 달 검색에는 섞이지 않는다', async () => {
  assert.match(cell('2026-11-30').textContent, /지난달 회의/)
  assert.match(cell('2027-01-02').textContent, /다음달 회의/)
  assert.doesNotMatch(doc.querySelector('main')!.textContent, /먼 회의/)
  await click(doc.querySelector<HTMLElement>('header button[aria-label="일정 및 할 일 검색"]'), '검색')
  await fill('input[aria-label="검색어"]', '회의')
  await act(async () => {
    const period = doc.querySelector<HTMLSelectElement>('select[aria-label="검색 기간"]')!
    period.value = 'month'
    period.dispatchEvent(new win.Event('change', { bubbles: true }))
  })
  const results = doc.querySelector('input[aria-label="검색어"]')!.closest('[role=dialog]')!.textContent
  assert.match(results, /이달 회의/)
  assert.doesNotMatch(results, /지난달 회의|다음달 회의/)
})

test('왼쪽에서 꺼 둔 라벨의 일정을 추가하면 라벨을 다시 켜 바로 보인다', async () => {
  const filter = () => [...doc.querySelectorAll<HTMLElement>('aside [role=checkbox], aside button[aria-pressed], aside input[type=checkbox]')]
    .find(element => /라벨 없음/.test(element.getAttribute('aria-label') ?? element.closest('label')?.textContent ?? element.textContent))
  await click(filter(), '라벨 없음 필터')
  assert.doesNotMatch(cell('2026-12-10').textContent, /이달 회의/)
  await click(cell('2026-12-15'), '15일')
  await fill('#event-title', '새 약속')
  await submit()
  assert.equal(writes.length, 1)
  assert.match(cell('2026-12-15').textContent, /새 약속/)
  assert.match(cell('2026-12-10').textContent, /이달 회의/)
})

test('다른 시간대에서 월간 칸을 눌러 만든 일정과 종일 일정은 모두 누른 칸에 놓인다', async () => {
  await act(async () => updatePreference('timeZone', 'America/Los_Angeles'))
  await click(cell('2026-12-15'), '15일')
  await fill('#event-title', '현지 약속')
  await submit()
  assert.deepEqual([writes[0].date, writes[0].startTime], ['2026-12-16', '03:00'])
  assert.match(cell('2026-12-15').textContent, /현지 약속/)

  await click(cell('2026-12-17'), '17일')
  await fill('#event-title', '현지 휴가')
  const allDay = doc.querySelector<HTMLElement>('[role=dialog] [role=switch][aria-label="하루 종일"]')
  await click(allDay, '하루 종일')
  await click(allDay, '하루 종일')
  await click(allDay, '하루 종일')
  await submit()
  assert.deepEqual([writes[1].date, writes[1].endDate, writes[1].allDay], ['2026-12-17', '2026-12-17', true])
})

test('저장한 뒤 다시 받는 동안에도 앞뒤 달 칸의 일정은 그대로 보인다', async () => {
  const answer = globalThis.fetch
  let release = () => {}
  const gate = new Promise<void>(resolve => { release = resolve })
  globalThis.fetch = async (input, init) => {
    if (/month=(2026-11|2027-01)/.test(String(input))) await gate
    return answer(input, init)
  }
  await click(cell('2026-12-15'), '15일')
  await fill('#event-title', '새 약속')
  await submit()
  assert.match(cell('2026-12-15').textContent, /새 약속/)
  assert.match(cell('2026-11-30').textContent, /지난달 회의/)
  assert.match(cell('2027-01-02').textContent, /다음달 회의/)
  await act(async () => release())
})

test('다른 시간대에서 여러 날짜 등록을 근무 라벨로 바꾸면 누른 칸의 날짜를 고른다', async () => {
  await act(async () => updatePreference('timeZone', 'America/New_York'))
  await click(cell('2026-12-15'), '15일')
  await fill('#event-title', '근무')
  await click(doc.querySelector<HTMLElement>('.batch-toggle input'), '여러 날짜에 등록')
  const chosen = () => [...doc.querySelectorAll('.batch-grid button[aria-pressed=true]')].map(button => button.getAttribute('aria-label')).join()
  const kind = (text: string) => [...doc.querySelectorAll<HTMLElement>('.batch-picker button')].find(button => button.textContent === text)
  assert.match(chosen(), /12월 16일/)
  await click(kind('근무 라벨'), '근무 라벨')
  assert.match(chosen(), /12월 15일/)
  await click(kind('일정'), '일정')
  assert.match(chosen(), /12월 16일/)
})

test('뉴욕 여름처럼 누른 칸이 서울 밤 11시여도 종일 일정은 하루로 저장한다', async () => {
  await act(async () => updatePreference('timeZone', 'America/New_York'))
  await act(async () => { win.history.pushState(null, '', '/calendar?month=2027-07&selected=2027-07-15'); win.dispatchEvent(new win.PopStateEvent('popstate')) })
  await click(cell('2027-07-15'), '15일')
  await fill('#event-title', '현지 휴가')
  await click(doc.querySelector<HTMLElement>('[role=dialog] [role=switch][aria-label="하루 종일"]'), '하루 종일')
  await submit()
  assert.deepEqual([writes[0].date, writes[0].endDate, writes[0].allDay], ['2027-07-15', '2027-07-15', true])
})
